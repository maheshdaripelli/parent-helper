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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One-time enrollment, saved family members, and explicit per-session review. */
public final class FamilyActivity extends Activity {
    private final int INK=Color.rgb(28,49,44), MUTED=Color.rgb(86,112,102),
        GREEN=Color.rgb(21,137,74), BG=Color.rgb(240,245,243), WHITE=Color.WHITE;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout root,body;
    private TextView status;
    private boolean active,busy,destroyed,configured;
    private JSONObject state;
    private JSONArray incoming=new JSONArray();
    private String outgoing="",notice="";
    private EditText pairInput;
    private String typedCode="";
    private final Runnable poll=new Runnable(){@Override public void run(){
        if(!active||destroyed)return;
        if(!busy&&!FamilyApi.credential(FamilyActivity.this).isEmpty())refresh(false);
        ui.postDelayed(this,outgoing.isEmpty()?8000:2500);
    }};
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
        l.setBackground(bg(WHITE,18));return l;
    }
    private Button button(String label,boolean green,Runnable action){
        Button b=new Button(this);b.setText(label);b.setTextSize(18);b.setAllCaps(false);b.setMinHeight(dp(60));
        b.setTextColor(green?WHITE:INK);b.setBackgroundTintList(ColorStateList.valueOf(green?GREEN:Color.rgb(224,235,229)));
        b.setOnClickListener(v->{if(!busy)action.run();});return b;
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
        if(MainActivity.current!=null&&MainActivity.current.active()){
            Toast.makeText(this,"End the current help session first.",Toast.LENGTH_LONG).show();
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
        add(root,text("ParentHelper",32,INK,true),0);
        add(root,text("Help your family, wherever you are.",16,MUTED,false),4);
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
        String msg=e instanceof java.io.IOException?e.getMessage():"Could not complete the request. Try again.";
        status.setText(msg);notice=msg;
    }
    private void enablePush(boolean ask){
        if(!configured||!FamilyApi.role(this).equals("parent"))return;
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            if(ask)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},9);
            return;
        }
        if(!getSystemService(NotificationManager.class).areNotificationsEnabled())return;
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(t->{
            if(destroyed)return;
            if(!t.isSuccessful()){status.setText("Could not enable notifications. Try again.");return;}
            String token=t.getResult();
            worker.submit(()->{try{FamilyApi.updatePush(getApplicationContext(),token);}
                catch(Exception e){ui.post(()->{if(!destroyed)error(e);});}});
        });
    }
    @Override public void onRequestPermissionsResult(int request,String[] perms,int[] results){
        super.onRequestPermissionsResult(request,perms,results);
        if(request==9){enablePush(false);refresh(true);}
    }
    private void refresh(boolean show){
        if(!configured||FamilyApi.credential(this).isEmpty()||busy)return;
        if(pairInput!=null)typedCode=pairInput.getText().toString();
        String rid=outgoing;
        task(show?"Loading family devices…":"",()->{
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
                if(phase.equals("accepted")&&request.has("key")){openSession(false,request);return;}
                if(phase.equals("declined")||phase.equals("expired")||phase.equals("ended")){
                    outgoing="";notice="Help request "+phase+". You can send another request.";
                }else notice="Waiting for your family member to allow help…";
            }
            state=result;incoming=result.optJSONArray("incoming");if(incoming==null)incoming=new JSONArray();
            if(show||!previous.equals(result.toString()))render();
            else status.setText(notice);
        });
    }
    private void operation(String path,JSONObject payload,String message){
        task("Please wait…",()->FamilyApi.call(this,path,payload),r->{notice=message;refresh(true);});
    }
    private void legacy(){
        Intent i=new Intent(this,MainActivity.class).putExtra("legacy",true);
        startActivity(i);finish();
    }
    private void render(){
        if(destroyed)return;
        if(pairInput!=null)typedCode=pairInput.getText().toString();
        pairInput=null;body.removeAllViews();status.setText(notice);
        if(!configured){
            LinearLayout c=card();add(c,text("Family notifications aren't configured",22,INK,true),0);
            add(c,text("The Firebase project must be connected before this build can receive family requests.",16,MUTED,false),8);
            add(c,button("Use one-time help instead",false,this::legacy),12);add(body,c,8);return;
        }
        if(FamilyApi.credential(this).isEmpty()){
            LinearLayout c=card();add(c,text("Set up this phone once",23,INK,true),0);
            EditText name=entry("Name, e.g. Father or Mahesh");add(c,name,10);
            add(c,button("This phone needs help",true,()->register(name,"parent")),10);
            add(c,button("I help my family",false,()->register(name,"helper")),8);
            add(body,c,8);return;
        }
        boolean parent=FamilyApi.role(this).equals("parent");
        if(state==null){
            add(body,button("Refresh",true,()->refresh(true)),8);return;
        }
        if(parent){
            add(body,text("Hello, "+state.optString("name"),24,INK,true),6);
            // Push notifications never enable media. A fresh, authenticated
            // review is displayed on this screen before "Allow help".
            for(int i=0;i<incoming.length();i++){
                JSONObject r=incoming.optJSONObject(i);if(r==null)continue;
                String id=r.optString("id");if(!id.matches("[0-9a-f]{48}"))continue;
                LinearLayout c=card();add(c,text(r.optString("helper_name")+" wants to help you",24,INK,true),0);
                add(c,text("Allow a 20-minute help session? Nothing is shared until you choose to share photos or your screen.",17,MUTED,false),8);
                add(c,button("✓  Allow help",true,()->task("Opening your help session…",()->FamilyApi.call(this,"/requests/"+id+"/allow",new JSONObject()),x->openSession(true,x))),12);
                add(c,button("Decline",false,()->operation("/requests/"+id+"/decline",new JSONObject(),"Request declined.")),6);
                add(body,c,10);
            }
            LinearLayout links=card();add(links,text("Your trusted helpers",19,INK,true),0);
            renderLinks(links,true);
            JSONObject invite=state.optJSONObject("invite");
            if(invite!=null){
                String code=invite.optString("code");String candidate=invite.optString("candidate");
                add(links,text("One-time pairing code",15,MUTED,false),15);
                TextView codeView=text(code,24,GREEN,true);codeView.setTextIsSelectable(true);add(links,codeView,5);
                if(!candidate.isEmpty()){
                    add(links,text(candidate+" wants to become your trusted helper.",18,INK,true),10);
                    add(links,button("Confirm trusted helper",true,()->new AlertDialog.Builder(this)
                        .setTitle("Trust "+candidate+"?").setMessage("Confirm only the person you gave this code to. This allows them to request help, never to share your screen or photos without permission.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Confirm",(d,w)->{
                            try{operation("/confirm",FamilyApi.obj("code",code),"Family member paired.");}catch(Exception e){error(e);}
                        }).show()),6);
                }else add(links,text("Give this code to your helper privately. It expires after five minutes.",15,MUTED,false),6);
            }
            add(links,button(invite==null?"Add trusted helper":"Replace pairing code",false,()->operation("/invite",new JSONObject(),"Pair your helper once.")),12);
            add(body,links,10);
            LinearLayout notifications=card();
            boolean enabled=getSystemService(NotificationManager.class).areNotificationsEnabled()&&
                getSystemService(NotificationManager.class).getNotificationChannel(FamilyPushService.CHANNEL).getImportance()!=NotificationManager.IMPORTANCE_NONE;
            add(notifications,text(enabled&&state.optBoolean("notifications_registered")?"Notifications ready":"Enable help notifications",18,INK,true),0);
            if(!enabled||!state.optBoolean("notifications_registered")){
                add(notifications,button("Enable notifications",true,()->{
                    if(!getSystemService(NotificationManager.class).areNotificationsEnabled()&&Build.VERSION.SDK_INT<33){
                        startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));
                    }else enablePush(true);
                }),8);
            }
            add(body,notifications,10);
        }else{
            add(body,text("My family devices",24,INK,true),6);
            if(!outgoing.isEmpty()){
                LinearLayout pending=card();add(pending,text("Waiting for approval",23,INK,true),0);
                add(pending,text("Your family member can approve from their help notification.",16,MUTED,false),6);
                String rid=outgoing;
                add(pending,button("Cancel request",false,()->task("Cancelling…",()->FamilyApi.call(this,"/requests/"+rid+"/decline",new JSONObject()),r->{outgoing="";notice="Request cancelled.";refresh(true);})),10);
                add(body,pending,8);
            }
            LinearLayout devices=card();renderLinks(devices,false);add(body,devices,10);
            LinearLayout pairing=card();add(pairing,text("Add family device",20,INK,true),0);
            add(pairing,text("Only needed once per phone.",15,MUTED,false),5);
            pairInput=entry("One-time pairing code");pairInput.setText(typedCode);add(pairing,pairInput,10);
            add(pairing,button("Pair device",false,()->{
                String code=pairInput.getText().toString().trim();
                try{operation("/claim",FamilyApi.obj("code",code),"Ask your family member to confirm this pairing on their phone.");typedCode="";pairInput.setText("");}catch(Exception e){error(e);}
            }),6);
            add(body,pairing,10);
        }
        add(body,button("Refresh",false,()->refresh(true)),10);
        add(body,text("Paired devices can send help requests only. No unattended access or automatic sharing.",14,MUTED,false),12);
    }
    private void renderLinks(LinearLayout target,boolean parent){
        JSONArray links=state.optJSONArray("links");
        if(links==null||links.length()==0){add(target,text("No paired devices yet.",16,MUTED,false),8);return;}
        for(int i=0;i<links.length();i++){
            JSONObject l=links.optJSONObject(i);if(l==null)continue;
            String id=l.optString("id"),name=l.optString("name");
            add(target,text(name,22,INK,true),12);
            add(target,text("Paired • help requests only",14,MUTED,false),2);
            if(!parent&&outgoing.isEmpty())add(target,button("Request help session",true,()->task("Sending a request to "+name+"…",()->FamilyApi.call(this,"/request",FamilyApi.obj("link",id)),r->{
                outgoing=r.getString("id");notice="Request sent. Waiting for "+name+".";render();
            })),6);
            add(target,button("Remove "+name,false,()->new AlertDialog.Builder(this).setTitle("Remove "+name+"?")
                .setMessage("This prevents future help requests until you pair again.")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{
                    try{operation("/revoke",FamilyApi.obj("link",id),"Pairing removed.");}catch(Exception e){error(e);}
                }).show()),4);
        }
    }
    private void register(EditText field,String role){
        String name=field.getText().toString().trim();
        if(name.isEmpty()||name.length()>32){field.setError("Enter a name (1–32 characters).");return;}
        task("Setting up this phone…",()->{FamilyApi.register(this,name,role);return new JSONObject();},r->{
            notice="Phone set up. Pair your family once.";enablePush(true);refresh(true);
        });
    }
    private void openSession(boolean parent,JSONObject result) throws Exception{
        String code=result.getString("code"),key=result.getString("key");
        if(!code.matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}")||!key.matches("[A-Za-z0-9_-]{43}"))throw new java.io.IOException("Invalid session response.");
        if(!active){notice="Return to ParentHelper to start a new request.";status.setText(notice);return;}
        MainActivity.handoff=new MainActivity.FamilyJoin(parent,code,key);
        startActivity(new Intent(this,MainActivity.class));finish();
    }
    @Override protected void onResume(){super.onResume();active=true;ui.removeCallbacks(poll);ui.post(poll);enablePush(false);}
    @Override protected void onPause(){active=false;ui.removeCallbacks(poll);super.onPause();}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);refresh(true);}
    @Override protected void onDestroy(){destroyed=true;active=false;ui.removeCallbacks(poll);worker.shutdownNow();super.onDestroy();}
}
