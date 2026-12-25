package com.parenthelper.poc;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import org.json.*;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One-time enrollment, saved family members, and explicit per-session review. */
public final class FamilyActivity extends Activity {
    private final int INK=Color.rgb(28,49,44), MUTED=Color.rgb(86,112,102),
        GREEN=Color.rgb(12,113,77), BG=Color.rgb(241,246,243), WHITE=Color.WHITE, RED=Color.rgb(175,48,51);
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout root,body;
    private TextView status;
    private boolean active,busy,destroyed,configured,languagePending,languageDialogOpen;
    private JSONObject state;
    private JSONArray incoming=new JSONArray();
    private String outgoing="",notice="",pushError="";
    private boolean pushRepaired;
    private EditText pairInput;
    private String typedCode="";
    private boolean showManualPairing;
    private final Runnable poll=new Runnable(){@Override public void run(){
        if(!active||destroyed)return;
        if(!busy&&!languageDialogOpen&&!FamilyApi.credential(FamilyActivity.this).isEmpty())refresh(false);
        ui.postDelayed(this,outgoing.isEmpty()?8000:2500);
    }};
    private String t(String value,Object... args){return Language.text(this,value,args);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String value,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;
    }
    private void add(LinearLayout target,View child,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);target.addView(child,p);
    }
    private LinearLayout card(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(16),dp(16),dp(16),dp(16));
        l.setBackground(bg(WHITE,24));return l;
    }
    private Button button(String label,boolean green,Runnable action){
        Button b=new Button(this);b.setText(label);b.setTextSize(18);b.setAllCaps(false);b.setMinHeight(dp(60));
        b.setTextColor(green?WHITE:INK);b.setBackground(bg(green?GREEN:Color.rgb(224,235,229),16));
        b.setOnClickListener(v->{if(!busy)action.run();});return b;
    }
    private Button decision(String symbol,String label,boolean yes,Runnable action){
        Button b=button(symbol+"  "+label,yes,action);
        b.setTextSize(24);b.setMinHeight(dp(84));b.setTextColor(WHITE);
        b.setBackground(bg(yes?GREEN:RED,20));return b;
    }
    private TextView centered(String value,int size,int color,boolean bold){
        TextView v=text(value,size,color,bold);v.setGravity(Gravity.CENTER);return v;
    }
    private void identity(LinearLayout target,String name){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
        String first=name.trim().isEmpty()?"?":new String(Character.toChars(name.trim().codePointAt(0)));
        TextView avatar=centered(first.toUpperCase(java.util.Locale.ROOT),26,GREEN,true);
        avatar.setBackground(bg(Color.rgb(218,239,226),30));
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(dp(58),dp(58));a.setMarginEnd(dp(13));row.addView(avatar,a);
        LinearLayout labels=new LinearLayout(this);labels.setOrientation(LinearLayout.VERTICAL);
        add(labels,text(name,22,INK,true),0);
        add(labels,text(t("Paired • help requests only"),13,MUTED,false),2);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));add(target,row,0);
    }
    private void scanPairing(){
        if(busy)return;
        try{
            new IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                .setPrompt(t("Scan the QR code on your family member's phone."))
                .setBeepEnabled(false).setBarcodeImageEnabled(false).setOrientationLocked(false).initiateScan();
        }catch(RuntimeException e){showManualPairing=true;render();}
    }
    private void claimPairing(String code){
        if(!PairingQr.valid(code)){notice=t("Invalid pairing QR or code.");status.setText(notice);return;}
        if(busy){notice=t("Please wait…");status.setText(notice);return;}
        try{
            task(t("Please wait…"),()->FamilyApi.call(this,"/claim",FamilyApi.obj("code",code)),r->{
                typedCode="";if(pairInput!=null)pairInput.setText("");
                showManualPairing=false;
                notice=r.optBoolean("pairing_notification_sent")?t("Pairing request sent. Ask your family member to tap the green check."):
                    t("Ask your family member to open ParentHelper and tap the green check.");
                refresh(true);
            });
        }catch(Exception e){error(e);}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        IntentResult scan=IntentIntegrator.parseActivityResult(request,result,data);
        if(scan==null){super.onActivityResult(request,result,data);return;}
        if(scan.getContents()!=null)claimPairing(PairingQr.parse(scan.getContents()));
    }
    private EditText entry(String hint){
        EditText e=new EditText(this);e.setHint(hint);e.setTextSize(18);e.setSingleLine(true);e.setSaveEnabled(false);
        return e;
    }
    static boolean configured(Context c){
        try{return FirebaseApp.getApps(c).size()>0||FirebaseApp.initializeApp(c)!=null;}catch(Exception e){return false;}
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(!Language.selected(this)){
            languagePending=true;startActivity(new Intent(this,LanguageActivity.class));finish();return;
        }
        if(MainActivity.current!=null&&MainActivity.current.active()){
            Toast.makeText(this,t("End the current help session first."),Toast.LENGTH_LONG).show();
            finish();return;
        }
        configured=configured(this);FamilyPushService.channel(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(24),dp(20),dp(28));scroll.addView(root);
        setContentView(scroll);
        if(Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});
        add(root,BrandHeader.create(this,INK,MUTED),0);
        add(root,button(t("Language • భాష"),false,()->{
            if(!outgoing.isEmpty()){
                Toast.makeText(this,t("Finish the pending request before changing language."),Toast.LENGTH_LONG).show();return;
            }
            languageDialogOpen=true;
            AlertDialog selector=Language.choose(this,this::recreate);
            selector.setOnDismissListener(d->languageDialogOpen=false);
        }),4);
        status=text("",16,MUTED,false);add(root,status,16);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);add(root,body,4);
        render();
        if(configured&&!FamilyApi.credential(this).isEmpty())enablePush(false);
        if(configured&&!FamilyApi.credential(this).isEmpty())refresh(true);
    }
    private interface Work{JSONObject run() throws Exception;}
    private interface Result{void accept(JSONObject result) throws Exception;}
    private void task(String loading,Work work,Result done){
        if(busy||destroyed)return;
        busy=true;
        if(!loading.isEmpty())status.setText(loading);
        worker.submit(()->{
            try{
                JSONObject result=work.run();
                ui.post(()->{
                    if(destroyed)return;busy=false;
                    try{done.accept(result);}catch(Exception e){error(e);}
                });
            }catch(Exception e){ui.post(()->{if(!destroyed){busy=false;error(e);}});}
        });
    }
    private void error(Exception e){
        String msg=e instanceof java.io.IOException?Language.error(this,e.getMessage()):t("Could not complete the request. Try again.");
        status.setText(msg);notice=msg;
    }
    /** ask: the person pressed the button, so every outcome must be visible. */
    private void enablePush(boolean ask){
        if(!configured||!FamilyApi.role(this).equals("parent"))return;
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            // After an earlier refusal Android shows nothing and answers "denied" at once; see onRequestPermissionsResult.
            if(ask)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},9);
            return;
        }
        if(!notificationsOn()){if(ask)offerSettings();return;}
        // The server's answer wins over what this phone remembers.
        boolean missing=state!=null&&!state.optBoolean("notifications_registered");
        if(ask)say(t("Turning on notifications…"));
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(result->{
            if(destroyed)return;
            if(!result.isSuccessful()){pushFailed(result.getException());return;}
            String token=result.getResult();
            worker.submit(()->{
                try{
                    boolean sent=FamilyApi.updatePush(getApplicationContext(),token,ask||missing);
                    if(sent)ui.post(()->{if(!destroyed){say(t("Notifications ready"));refresh(true);}});
                }catch(Exception e){ui.post(()->{if(!destroyed)pushFailed(e);});}
            });
        });
    }
    private void say(String message){notice=message;status.setText(message);}
    /** Keeps a short technical reason on screen: it is the only clue when a phone cannot register. */
    private void pushFailed(Exception e){
        String why=e==null?"":String.valueOf(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
        if(why.length()>140)why=why.substring(0,140);
        String message=t("Could not enable notifications. Try again.")+(why.isEmpty()?"":"\n("+why+")");
        say(message);
        pushError=message;
        if(state!=null&&!busy)render();
    }
    private boolean notificationsOn(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        return manager.areNotificationsEnabled()&&
            manager.getNotificationChannel(FamilyPushService.CHANNEL).getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    private void offerSettings(){
        new AlertDialog.Builder(this).setTitle(t("Notifications are off"))
            .setMessage(t("On the next screen, turn on notifications for ParentHelper. Then come back here."))
            .setNegativeButton(t("Cancel"),null)
            .setPositiveButton(t("Open settings"),(d,w)->{
                boolean app=getSystemService(NotificationManager.class).areNotificationsEnabled();
                Intent i=new Intent(app?android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS:android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName())
                    .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,FamilyPushService.CHANNEL);
                try{startActivity(i);}
                catch(RuntimeException e){
                    startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package",getPackageName(),null)));
                }
            }).show();
    }
    @Override public void onRequestPermissionsResult(int request,String[] perms,int[] results){
        super.onRequestPermissionsResult(request,perms,results);
        if(request!=9||results.length==0)return;
        if(results[0]==PackageManager.PERMISSION_GRANTED)enablePush(true);else offerSettings();
    }
    private void refresh(boolean show){
        if(!configured||FamilyApi.credential(this).isEmpty()||busy||languageDialogOpen)return;
        if(pairInput!=null)typedCode=pairInput.getText().toString();
        String rid=outgoing;
        task(show?t("Loading family devices…"):"",()->{
            JSONObject result=FamilyApi.call(this,"/state",null);
            if(result.optString("role").equals("parent")){
                result.put("incoming",FamilyApi.call(this,"/requests",null).getJSONArray("requests"));
            }else if(!rid.isEmpty()){
                try{result.put("outgoing",FamilyApi.call(this,"/requests/"+rid,null));}
                catch(java.io.IOException e){result.put("outgoing",FamilyApi.obj("status","expired"));}
            }
            return result;
        },result->{
            String previous=state==null?"":state.toString();
            JSONObject request=result.optJSONObject("outgoing");
            if(request!=null){
                String phase=request.optString("status");
                if(phase.equals("accepted")&&request.has("key")){openSession(false,request,request.optString("parent_name"),MainActivity.Agreed.NOTHING);return;}
                if(phase.equals("declined")||phase.equals("expired")||phase.equals("ended")){
                    outgoing="";notice=t("Help request "+phase+". You can send another request.");
                }else notice=t("Waiting for your family member to allow help…");
            }
            state=result;incoming=result.optJSONArray("incoming");if(incoming==null)incoming=new JSONArray();
            if(show||!previous.equals(result.toString()))render();
            else status.setText(t(notice));
            // Signed up on this phone but unknown to the server: register again, once per visit.
            if(!pushRepaired&&result.optString("role").equals("parent")&&!result.optBoolean("notifications_registered")){
                pushRepaired=true;enablePush(false);
            }
        });
    }
    private void operation(String path,JSONObject payload,String message){
        task(t("Please wait…"),()->FamilyApi.call(this,path,payload),r->{notice=message;refresh(true);});
    }
    private void legacy(){
        Intent i=new Intent(this,MainActivity.class).putExtra("legacy",true);
        startActivity(i);finish();
    }
    private void render(){
        if(destroyed)return;
        if(pairInput!=null)typedCode=pairInput.getText().toString();
        pairInput=null;body.removeAllViews();status.setText(t(notice));
        if(!configured){
            LinearLayout c=card();add(c,text(t("Family notifications aren't configured"),22,INK,true),0);
            add(c,text(t("The Firebase project must be connected before this build can receive family requests."),16,MUTED,false),8);
            add(c,button(t("Use one-time help instead"),false,this::legacy),12);add(body,c,8);return;
        }
        if(FamilyApi.credential(this).isEmpty()){
            LinearLayout c=card();add(c,text(t("Set up this phone once"),23,INK,true),0);
            EditText name=entry(t("Name, e.g. Father or Mahesh"));add(c,name,10);
            add(c,button(t("This phone needs help"),true,()->register(name,"parent")),10);
            add(c,button(t("I help my family"),false,()->register(name,"helper")),8);
            add(body,c,8);return;
        }
        boolean parent=FamilyApi.role(this).equals("parent");
        if(state==null){
            add(body,button(t("Refresh"),true,()->refresh(true)),8);return;
        }
        if(parent){
            // Push notifications never enable media. A fresh, authenticated
            // review is displayed on this screen before "Allow help".
            for(int i=0;i<incoming.length();i++){
                JSONObject r=incoming.optJSONObject(i);if(r==null)continue;
                String id=r.optString("id");if(!id.matches("[0-9a-f]{48}"))continue;
                LinearLayout c=card();
                add(c,centered("♡",54,GREEN,true),0);
                add(c,centered(r.optString("helper_name"),30,INK,true),2);
                add(c,centered(t("Wants to help you"),21,INK,true),2);
                // One question covers the session, the screen and touch. Android's own prompt still follows.
                boolean canTap=RemoteControlService.ready();String helper=r.optString("helper_name");
                add(c,centered(t(canTap?"If you allow, they will see your screen and can tap, scroll and type for up to 60 minutes. Press the red ✕ at any time to stop.":
                    "If you allow, they will see your screen for up to 60 minutes, but cannot touch it. You can stop at any time."),16,MUTED,false),14);
                add(c,decision("✓",t("Allow"),true,()->allow(id,helper,canTap?MainActivity.Agreed.TAP:MainActivity.Agreed.LOOK)),22);
                add(c,decision("✕",t("Decline"),false,()->operation("/requests/"+id+"/decline",new JSONObject(),t("Request declined."))),12);
                if(canTap)add(c,button(t("Only let them look"),false,()->allow(id,helper,MainActivity.Agreed.LOOK)),12);
                add(body,c,10);
                return;
            }
            JSONObject pendingInvite=state.optJSONObject("invite");
            if(pendingInvite!=null&&!pendingInvite.optString("candidate").isEmpty()){
                String code=pendingInvite.optString("code"),candidate=pendingInvite.optString("candidate");
                LinearLayout c=card();add(c,centered("♡",54,GREEN,true),0);
                add(c,centered(candidate,30,INK,true),2);add(c,centered(t("Wants to be your helper"),21,INK,true),2);
                add(c,centered(t("Confirm only the person you gave this code to. This allows them to request help, never to share your screen or photos without permission."),16,MUTED,false),12);
                add(c,decision("✓",t("Confirm"),true,()->{
                    try{operation("/confirm",FamilyApi.obj("code",code),t("Family member paired."));}catch(Exception e){error(e);}
                }),20);
                add(c,decision("✕",t("Decline"),false,()->{
                    try{operation("/pairing/decline",FamilyApi.obj("code",code),t("Request declined."));}catch(Exception e){error(e);}
                }),12);
                add(body,c,10);return;
            }
            LinearLayout home=card();add(home,centered("✓",46,GREEN,true),0);
            add(home,centered(t("Hello, %s",state.optString("name")),26,INK,true),0);
            add(home,centered(t("Waiting for family help requests"),17,MUTED,false),6);
            add(body,home,8);
            LinearLayout links=card();add(links,text(t("Your trusted helpers"),19,INK,true),0);
            renderLinks(links,true);
            JSONObject invite=state.optJSONObject("invite");
            if(invite!=null){
                String code=invite.optString("code");
                add(links,centered(t("Show this QR to your helper"),19,INK,true),16);
                if(PairingQr.valid(code)){
                    ImageView qr=new ImageView(this);qr.setImageBitmap(PairingQr.image(code));qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    qr.setContentDescription(t("Show this QR to your helper"));
                    int qrSize=Math.min(dp(238),Math.max(dp(120),getResources().getDisplayMetrics().widthPixels-dp(86)));
                    LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(qrSize,qrSize);q.gravity=Gravity.CENTER;q.topMargin=dp(8);links.addView(qr,q);
                    TextView codeView=centered(code,16,MUTED,false);codeView.setTextIsSelectable(true);add(links,codeView,4);
                    add(links,centered(t("Expires in five minutes."),14,MUTED,false),6);
                }
            }
            add(links,button(invite==null?t("＋  Pair a family helper"):t("Replace pairing code"),true,()->operation("/invite",new JSONObject(),t("Pair your helper once."))),12);
            add(body,links,10);
            LinearLayout notifications=card();
            boolean enabled=notificationsOn();
            add(notifications,text(enabled&&state.optBoolean("notifications_registered")?t("Notifications ready"):t("Enable help notifications"),18,INK,true),0);
            if(!enabled||!state.optBoolean("notifications_registered")){
                if(enabled&&!pushError.isEmpty())add(notifications,text(pushError,15,RED,false),6);
                add(notifications,button(t("Enable notifications"),true,()->{pushError="";enablePush(true);}),8);
            }
            add(body,notifications,10);
            LinearLayout tap=card();boolean tapOn=RemoteControlService.enabled(this);
            add(tap,text(tapOn?"✓  "+t("Tap help is ready"):t("Set up tap help"),18,INK,true),0);
            if(!tapOn){
                add(tap,text(t("Do this once, together, so your helper can tap for you."),16,MUTED,false),6);
                add(tap,button(t("Set up tap help"),true,()->ControlSetup.open(this)),10);
            }
            add(body,tap,10);
        }else{
            add(body,text(t("My family devices"),24,INK,true),6);
            if(!outgoing.isEmpty()){
                LinearLayout pending=card();add(pending,text(t("Waiting for approval"),23,INK,true),0);
                add(pending,text(t("Your family member can approve from their help notification."),16,MUTED,false),6);
                String rid=outgoing;
                add(pending,button(t("Cancel request"),false,()->task(t("Cancelling…"),()->FamilyApi.call(this,"/requests/"+rid+"/decline",new JSONObject()),r->{outgoing="";notice=t("Request cancelled.");refresh(true);})),10);
                add(body,pending,8);
            }
            JSONArray linked=state.optJSONArray("links");
            if(linked==null||linked.length()==0){LinearLayout empty=card();add(empty,centered("♡",42,GREEN,true),0);add(empty,centered(t("No paired devices yet."),18,MUTED,false),6);add(body,empty,8);}
            else for(int i=0;i<linked.length();i++){
                JSONObject l=linked.optJSONObject(i);if(l==null)continue;
                LinearLayout device=card();renderLink(device,false,l);add(body,device,10);
            }
            LinearLayout pairing=card();add(pairing,text(t("Add family device"),22,INK,true),0);
            add(pairing,text(t("Pair once by scanning their QR code."),16,MUTED,false),8);
            add(pairing,button(t("＋  Scan pairing QR"),true,this::scanPairing),12);
            add(pairing,button(t("Enter code instead"),false,()->{showManualPairing=!showManualPairing;render();}),6);
            if(showManualPairing){
                pairInput=entry(t("One-time pairing code"));pairInput.setText(typedCode);add(pairing,pairInput,10);
                add(pairing,button(t("Pair device"),false,()->claimPairing(PairingQr.manual(pairInput.getText().toString()))),6);
            }
            add(body,pairing,10);
        }
        add(body,button(t("Refresh"),false,()->refresh(true)),10);
        add(body,text(t("Paired devices can send help requests only. No unattended access or automatic sharing."),14,MUTED,false),12);
    }
    private void renderLinks(LinearLayout target,boolean parent){
        JSONArray links=state.optJSONArray("links");
        if(links==null||links.length()==0){add(target,text(t("No paired devices yet."),16,MUTED,false),8);return;}
        for(int i=0;i<links.length();i++){
            JSONObject l=links.optJSONObject(i);if(l==null)continue;
            renderLink(target,parent,l);
        }
    }
    private void renderLink(LinearLayout target,boolean parent,JSONObject l){
        String id=l.optString("id"),name=l.optString("name");
        identity(target,name);
        if(!parent&&outgoing.isEmpty())add(target,button(t("Request help session"),true,()->task(t("Sending a request to %s…",name),()->FamilyApi.call(this,"/request",FamilyApi.obj("link",id)),r->{
            outgoing=r.getString("id");notice=t("Request sent. Waiting for %s.",name);render();
        })),12);
        add(target,button(t("Remove %s",name),false,()->new AlertDialog.Builder(this).setTitle(t("Remove %s?",name))
            .setMessage(t("This prevents future help requests until you pair again."))
            .setNegativeButton(t("Cancel"),null).setPositiveButton(t("Remove"),(d,w)->{
                try{operation("/revoke",FamilyApi.obj("link",id),t("Pairing removed."));}catch(Exception e){error(e);}
            }).show()),6);
    }
    private void register(EditText field,String role){
        String name=field.getText().toString().trim();
        if(name.isEmpty()||name.length()>32){field.setError(t("Enter a name (1–32 characters)."));return;}
        task(t("Setting up this phone…"),()->{FamilyApi.register(this,name,role);return new JSONObject();},r->{
            notice=t("Phone set up. Pair your family once.");enablePush(true);refresh(true);
        });
    }
    private void allow(String id,String helper,MainActivity.Agreed agreed){
        task(t("Opening your help session…"),()->FamilyApi.call(this,"/requests/"+id+"/allow",new JSONObject()),x->openSession(true,x,helper,agreed));
    }
    private void openSession(boolean parent,JSONObject result,String other,MainActivity.Agreed agreed) throws Exception{
        String code=result.getString("code"),key=result.getString("key");
        if(!code.matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}")||!key.matches("[A-Za-z0-9_-]{43}"))throw new java.io.IOException("Invalid session response.");
        if(!active){notice=t("Return to ParentHelper to start a new request.");status.setText(t(notice));return;}
        MainActivity.handoff=new MainActivity.FamilyJoin(parent,code,key,other,agreed);
        startActivity(new Intent(this,MainActivity.class));finish();
    }
    @Override protected void onResume(){super.onResume();if(languagePending)return;
        // Coming back from Android settings: show the new tap help status.
        if(!active&&state!=null&&!busy)render();
        active=true;ui.removeCallbacks(poll);ui.post(poll);enablePush(false);}
    @Override protected void onPause(){active=false;ui.removeCallbacks(poll);super.onPause();}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);refresh(true);}
    @Override protected void onDestroy(){destroyed=true;active=false;ui.removeCallbacks(poll);worker.shutdownNow();super.onDestroy();}
}
