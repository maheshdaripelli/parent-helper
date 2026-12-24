package com.parenthelper.poc;

import org.json.JSONObject;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import okio.ByteString;

/** One explicitly approved, bounded session. No remote device commands. */
final class SessionClient {
    static final String HTTPS = "https://parent-helper-relay.onrender.com";
    static final String WSS = "wss://parent-helper-relay.onrender.com";
    static final int MAX_IMAGE = 2_000_000, SCREEN = 1, PHOTO = 2;
    interface Events {
        void state(String message);
        void image(int type, byte[] jpeg);
        void ended(String message);
    }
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
                    .header("X-Room",issued).header("Authorization","Bearer "+key).build();
                WebSocket ws=client.newWebSocket(web,new WebSocketListener() {
                    @Override public void onMessage(WebSocket w,String message) {
                        if(closed) return;
                        switch(message) {
                            case "waiting": waiting=true; events.state(familySession?"Waiting for your trusted helper to connect.":"Give the help code to the person you trust."); break;
                            case "awaiting_approval": events.state("Waiting for your parent to approve."); break;
                            case "join_request": candidate=true; events.state("Someone entered your help code. Approve only the person you gave it to."); break;
                            case "approved": approved=true; candidate=false; waiting=false; events.state("Help session approved. Ends automatically after 20 minutes."); break;
                            case "screen_on": if(!parent && approved) {screen=true;events.state("Live screen view is on.");} else terminate("Unexpected relay message."); break;
                            case "screen_off": if(!parent && approved) {screen=false;events.state("Screen sharing stopped.");} break;
                            case "ended": terminate("Help session ended."); break;
                            default: terminate("Unexpected relay message.");
                        }
                    }
                    @Override public void onMessage(WebSocket w,ByteString bytes) {
                        if(closed || parent || !approved || bytes.size()<5 || bytes.size()>MAX_IMAGE+1) return;
                        int kind=bytes.getByte(0)&255;
                        if((kind==SCREEN && screen) || kind==PHOTO) events.image(kind,bytes.substring(1).toByteArray());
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
        if(parent && screen) { screen=false; if(approved && !closed && !sendText("screen_off")) stop(); }
    }
    boolean sendImage(int kind,byte[] jpeg) {
        WebSocket ws=socket;
        if(!parent || !approved || closed || ws==null || jpeg==null || jpeg.length>MAX_IMAGE || jpeg.length<4) return false;
        if(kind==SCREEN && !screen) return false;
        if(kind!=SCREEN && kind!=PHOTO) return false;
        // Skip stale screen frames instead of accumulating a recording.
        if(kind==SCREEN && ws.queueSize()>200_000) return true;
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
        closed=true;approved=false;candidate=false;waiting=false;screen=false;
        WebSocket ws=socket; if(ws!=null) ws.close(1000,null);
        client.dispatcher().cancelAll();
        client.connectionPool().evictAll();
        events.ended(message);
    }
}
