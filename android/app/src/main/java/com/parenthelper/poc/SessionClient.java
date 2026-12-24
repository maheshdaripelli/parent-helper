package com.parenthelper.poc;

import org.json.JSONObject;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import okio.ByteString;

/** One explicitly approved, bounded session. Touches pass only while the parent's phone allows them. */
final class SessionClient {
    static final String HTTPS = "https://parent-helper-relay.onrender.com";
    static final String WSS = "wss://parent-helper-relay.onrender.com";
    static final int MAX_IMAGE = 2_000_000, SCREEN = 1, PHOTO = 2;
    interface Events {
        void state(String message);
        void image(int type, byte[] jpeg);
        void ended(String message);
    }
    /** Parent side only: what arrives from the helper while the screen is shared. */
    interface Peer {
        void input(RemoteInput input);
        void frameSeen();
    }
    volatile Peer peer;
    /** Both apps and the relay understand touch control. It still starts switched off. */
    volatile boolean controlSupported,control;
    volatile ScreenPolicy.Guard guard=ScreenPolicy.Guard.OPEN;
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    final boolean parent;
    private final Events events;
    private final OkHttpClient client = new OkHttpClient.Builder()
        .connectTimeout(30,TimeUnit.SECONDS).readTimeout(0,TimeUnit.SECONDS)
        .pingInterval(10,TimeUnit.SECONDS).followRedirects(false)
        .followSslRedirects(false).retryOnConnectionFailure(false).build();
    private volatile WebSocket socket;
    private volatile boolean closed;
    volatile boolean approved, waiting, candidate, screen;
    volatile String code = "";
    volatile boolean renewable,renewPending;
    private volatile long expiresAt;
    private volatile long durationSeconds=1200;
    long remainingSeconds(){return Math.max(0,(expiresAt-android.os.SystemClock.elapsedRealtime()+999)/1000);}
    boolean canRenew(){long left=remainingSeconds();return parent&&approved&&renewable&&!closed&&!renewPending&&left>0&&left<=Math.min(600,durationSeconds/2);}
    private void startClock(long seconds,boolean modern){
        renewable=modern;durationSeconds=seconds;expiresAt=android.os.SystemClock.elapsedRealtime()+seconds*1000L;renewPending=false;
    }
    boolean renew(){
        if(!canRenew())return false;
        renewPending=true;
        if(!sendText("renew")){renewPending=false;return false;}
        return true;
    }

    SessionClient(boolean parent, Events events) { this.parent=parent; this.events=events; }
    boolean active() { return !closed; }

    void connect(String suppliedCode) {
        new Thread(() -> {
            try {
                JSONObject payload = parent ? new JSONObject() : new JSONObject().put("code", suppliedCode);
                Request req = new Request.Builder()
                    .url(HTTPS + (parent ? "/rooms" : "/rooms/join"))
                    .post(RequestBody.create(payload.toString(),JSON)).build();
                JSONObject answer;
                try (Response res=client.newBuilder().callTimeout(60,TimeUnit.SECONDS).build().newCall(req).execute()) {
                    if (res.code()==404) throw new java.io.IOException("Check the one-time help code, or create a fresh session.");
                    if (!res.isSuccessful() || res.body()==null) throw new java.io.IOException("Relay unavailable. Try again.");
                    answer=new JSONObject(res.body().string());
                }
                open(answer.getString("code"),answer.getString("key"));
            } catch(Exception e) {
                if(!closed) terminate(e instanceof java.io.IOException && e.getMessage()!=null && e.getMessage().startsWith("Check the")?e.getMessage():"Could not connect. Check your internet connection and try again.");
            }
        },"ParentHelperConnect").start();
    }
    private boolean familySession;
    void connectIssued(String issued,String key) {
        familySession=true;
        try { open(issued,key); } catch(Exception e) { terminate("Could not open the approved family session."); }
    }
    private void open(String issued,String key) throws java.io.IOException {
                if (!issued.matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}") || !key.matches("[A-Za-z0-9_-]{43}"))
                    throw new java.io.IOException("Invalid relay response.");
                if(closed) return;
                code=issued;
                Request web=new Request.Builder().url(WSS + "/ws/" + (parent?"parent":"helper"))
                    .header("X-ParentHelper-Session","3").header("X-Room",issued).header("Authorization","Bearer "+key).build();
                WebSocket ws=client.newWebSocket(web,new WebSocketListener() {
                    @Override public void onMessage(WebSocket w,String message) {
                        if(closed) return;
                        if(message.startsWith("approved:")||message.startsWith("renewed:")){
                            boolean renewal=message.startsWith("renewed:");
                            try{
                                long seconds=Long.parseLong(message.substring(message.indexOf(':')+1));
                                if(seconds!=3600||renewal&&(!approved||!renewable))throw new IllegalArgumentException();
                                approved=true;candidate=false;waiting=false;startClock(seconds,true);
                                events.state(renewal?"Help session renewed for 60 minutes.":"Help session approved for up to 60 minutes.");
                            }catch(RuntimeException bad){terminate("Unexpected relay message.");}
                            return;
                        }
                        if(RemoteInput.looksLikeInput(message)){
                            RemoteInput input=RemoteInput.parse(message);
                            if(!parent||input==null){terminate("Unexpected relay message.");return;}
                            Peer p=peer;
                            if(approved&&screen&&control&&p!=null)p.input(input);
                            return;
                        }
                        if(message.startsWith("guard:")){
                            ScreenPolicy.Guard next=ScreenPolicy.Guard.parse(message.substring(6));
                            if(parent||next==null){terminate("Unexpected relay message.");return;}
                            guard=next;return;
                        }
                        switch(message) {
                            case "control_supported": if(approved)controlSupported=true;else terminate("Unexpected relay message."); break;
                            case "ack": {Peer p=peer;if(parent&&p!=null)p.frameSeen();break;}
                            case "control_on": if(!parent&&approved&&screen){control=true;events.state("You can now tap and scroll on their phone.");}else terminate("Unexpected relay message."); break;
                            case "control_off": if(!parent){control=false;events.state("Tap help is off. You can only look.");}else terminate("Unexpected relay message."); break;
                            case "waiting": waiting=true; events.state(familySession?"Waiting for your trusted helper to connect.":"Give the help code to the person you trust."); break;
                            case "awaiting_approval": events.state("Waiting for your parent to approve."); break;
                            case "join_request": candidate=true; events.state("Someone entered your help code. Approve only the person you gave it to."); break;
                            case "approved": approved=true; candidate=false; waiting=false;startClock(1200,false);events.state("Help session approved. Ends automatically after 20 minutes."); break;
                            case "renew_unavailable": if(parent&&approved&&renewable){renewPending=false;events.state("Renewal is only available near the end of the session.");}else terminate("Unexpected relay message.");break;
                            case "screen_on": if(!parent && approved) {screen=true;guard=ScreenPolicy.Guard.OPEN;events.state("Live screen view is on.");} else terminate("Unexpected relay message."); break;
                            case "screen_off": if(!parent && approved) {screen=false;control=false;events.state("Screen sharing stopped.");} break;
                            case "ended": terminate("Help session ended."); break;
                            default: terminate("Unexpected relay message.");
                        }
                    }
                    @Override public void onMessage(WebSocket w,ByteString bytes) {
                        if(closed || parent || !approved || bytes.size()<5 || bytes.size()>MAX_IMAGE+1) return;
                        int kind=bytes.getByte(0)&255;
                        if((kind==SCREEN && screen) || kind==PHOTO) events.image(kind,bytes.substring(1).toByteArray());
                        // Tells the parent's phone this picture was handled, so pictures never pile up.
                        if(kind==SCREEN && screen && controlSupported) sendText("ack");
                    }
                    @Override public void onFailure(WebSocket w,Throwable t,Response res) {
                        if(res!=null) res.close();
                        terminate("Connection unavailable or lost. Start a fresh session.");
                    }
                    @Override public void onClosing(WebSocket w,int status,String reason) { w.close(1000,null);terminate("Help session ended."); }
                    @Override public void onClosed(WebSocket w,int status,String reason) { terminate("Help session ended."); }
                });
                socket=ws;
                if(closed) ws.cancel();
    }
    boolean approve() {
        if(!parent || closed || !candidate) return false;
        return sendText("approve");
    }
    private boolean sendText(String value) {
        WebSocket ws=socket;
        return !closed && ws!=null && ws.send(value);
    }
    boolean startScreen() {
        if(!parent || !approved || closed || screen) return false;
        if(!sendText("screen_on")) return false;
        screen=true; return true;
    }
    void stopScreen() {
        peer=null;control=false;
        if(parent && screen) { screen=false; if(approved && !closed && !sendText("screen_off")) stop(); }
    }
    /** Parent only, after the local consent screen and with sharing already running. */
    boolean startControl() {
        if(!parent || !approved || closed || !screen || !controlSupported) return false;
        control=true;
        if(sendText("control_on")) return true;
        control=false;return false;
    }
    void sendGuard(ScreenPolicy.Guard value) {
        if(parent && approved && screen && controlSupported) sendText("guard:"+value.wire);
    }
    void sendInput(RemoteInput input) {
        if(!parent && approved && screen && control) sendText(input.wire());
    }
    /** True when screen pictures should wait for the network to catch up. */
    boolean congested() { WebSocket ws=socket; return ws!=null && ws.queueSize()>200_000; }
    boolean sendImage(int kind,byte[] jpeg) {
        WebSocket ws=socket;
        if(!parent || !approved || closed || ws==null || jpeg==null || jpeg.length>MAX_IMAGE || jpeg.length<4) return false;
        if(kind==SCREEN && !screen) return false;
        if(kind!=SCREEN && kind!=PHOTO) return false;
        if(kind==PHOTO && ws.queueSize()>4_000_000) return false;
        byte[] packet=new byte[jpeg.length+1];packet[0]=(byte)kind;
        System.arraycopy(jpeg,0,packet,1,jpeg.length);
        return ws.send(ByteString.of(packet));
    }
    void stop() {
        sendText("stop");
        terminate("Help session ended.");
    }
    private synchronized void terminate(String message) {
        if(closed) return;
        closed=true;approved=false;peer=null;control=false;controlSupported=false;candidate=false;waiting=false;screen=false;renewable=false;renewPending=false;expiresAt=0;
        WebSocket ws=socket; if(ws!=null) ws.close(1000,null);
        client.dispatcher().cancelAll();
        client.connectionPool().evictAll();
        events.ended(message);
    }
}
