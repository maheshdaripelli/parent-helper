package com.parenthelper.poc;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayDeque;
import java.util.List;

/** Carries out the helper's touches, only while the family member's approved screen sharing is running.
 *
 * The family member enables this once in Android settings. Outside a session it asks Android for no
 * events and ignores everything. During a session a red stop button floats above every app. */
public final class RemoteControlService extends AccessibilityService {
    interface Watcher {
        void guardChanged(ScreenPolicy.Guard guard);
        void stopPressed();
    }
    private static volatile RemoteControlService instance;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ArrayDeque<RemoteInput> queue=new ArrayDeque<>();
    private Watcher watcher;
    private boolean touch,gestureRunning;
    private ScreenPolicy.Guard guard=ScreenPolicy.Guard.LOOK;
    private TextView stopButton;
    private int epoch;
    private final Runnable recheck=this::updateGuard;
    /** Backstop for apps that change what is on screen without sending an event. */
    private final Runnable heartbeat=new Runnable(){@Override public void run(){
        if(watcher==null)return;updateGuard();ui.postDelayed(this,1000);
    }};

    static boolean ready(){return instance!=null;}
    /** True when switched on in settings, even if Android has not started the service yet. */
    static boolean enabled(Context c){
        String list=Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if(list==null)return false;
        ComponentName own=new ComponentName(c,RemoteControlService.class);
        for(String item:list.split(":"))if(own.equals(ComponentName.unflattenFromString(item)))return true;
        return false;
    }
    /** Main thread. False when the service is not running. */
    static boolean begin(boolean allowTouch,Watcher watcher){
        RemoteControlService s=instance;
        if(s==null)return false;
        s.start(allowTouch,watcher);return true;
    }
    static void end(){RemoteControlService s=instance;if(s!=null)s.finish();}
    static void perform(RemoteInput input){RemoteControlService s=instance;if(s!=null)s.accept(input);}

    /** Whole display including system bars, which is what screen capture records. */
    static Point displaySize(Context c){
        Point size=new Point();
        c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(size);
        return size;
    }

    @Override protected void onServiceConnected(){listen(false);instance=this;}
    @Override public boolean onUnbind(Intent intent){close();return false;}
    @Override public void onDestroy(){close();super.onDestroy();}
    @Override public void onInterrupt(){}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        // Event contents are never read, stored or sent. They only say "look again".
        if(watcher==null)return;
        ui.removeCallbacks(recheck);ui.post(recheck);
    }
    private void close(){
        Watcher w=watcher;
        finish();
        if(instance==this)instance=null;
        if(w!=null)w.stopPressed();
    }
    private void listen(boolean on){
        AccessibilityServiceInfo info=getServiceInfo();
        if(info==null)return;
        info.eventTypes=on?AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED|AccessibilityEvent.TYPE_WINDOWS_CHANGED
            |AccessibilityEvent.TYPE_VIEW_FOCUSED:0;
        setServiceInfo(info);
    }
    private void start(boolean allowTouch,Watcher next){
        finish();
        watcher=next;touch=allowTouch;
        listen(true);guard=inspect();
        if(!showStop()){watcher=null;touch=false;listen(false);next.stopPressed();return;}
        // Leave ParentHelper so the helper starts from the home screen.
        if(allowTouch)performGlobalAction(GLOBAL_ACTION_HOME);
        next.guardChanged(guard);
        ui.post(heartbeat);
    }
    private void finish(){
        epoch++;
        ui.removeCallbacks(recheck);ui.removeCallbacks(heartbeat);
        queue.clear();gestureRunning=false;touch=false;
        if(watcher!=null){watcher=null;listen(false);}
        if(stopButton!=null){
            try{getSystemService(WindowManager.class).removeViewImmediate(stopButton);}catch(RuntimeException ignored){}
            stopButton=null;
        }
    }

    // ----- What is on screen -----

    private void updateGuard(){
        if(watcher==null)return;
        ScreenPolicy.Guard now=inspect();
        if(now!=ScreenPolicy.Guard.OPEN)queue.clear();
        if(now==guard)return;
        guard=now;watcher.guardChanged(now);
    }
    private ScreenPolicy.Guard inspect(){
        if(getSystemService(KeyguardManager.class).isKeyguardLocked())return ScreenPolicy.Guard.HIDDEN;
        ScreenPolicy.Guard result=ScreenPolicy.Guard.OPEN;
        boolean app=false;
        try{
            AccessibilityNodeInfo focus=findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if(focus!=null&&focus.isPassword())return ScreenPolicy.Guard.HIDDEN;
            for(AccessibilityWindowInfo window:getWindows()){
                if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;
                app=true;
                result=result.strictest(ScreenPolicy.forPackage(packageOf(window),getPackageName()));
            }
        }catch(RuntimeException e){return ScreenPolicy.Guard.LOOK;}
        // If the screen cannot be identified, let the helper look but not touch.
        return app?result:result.strictest(ScreenPolicy.Guard.LOOK);
    }
    private static String packageOf(AccessibilityWindowInfo window){
        AccessibilityNodeInfo root=window.getRoot();
        return root==null||root.getPackageName()==null?null:root.getPackageName().toString();
    }

    // ----- Doing what the helper asked -----

    private void accept(RemoteInput input){
        if(watcher==null||!touch)return;
        updateGuard();
        if(watcher==null)return;
        // Home and Recents always work, so the helper can leave a screen they may not touch.
        if(input.kind==RemoteInput.Kind.HOME){queue.clear();performGlobalAction(GLOBAL_ACTION_HOME);return;}
        if(input.kind==RemoteInput.Kind.RECENTS){queue.clear();performGlobalAction(GLOBAL_ACTION_RECENTS);return;}
        if(input.kind==RemoteInput.Kind.OPEN){queue.clear();open(input.app());return;}
        if(guard!=ScreenPolicy.Guard.OPEN)return;
        if(queue.size()>=12)return;
        queue.add(input);next();
    }
    private void next(){
        while(!gestureRunning&&!queue.isEmpty()){
            updateGuard();
            RemoteInput input=queue.poll();
            if(input==null||watcher==null||guard!=ScreenPolicy.Guard.OPEN)return;
            try{
                switch(input.kind){
                    case BACK: performGlobalAction(GLOBAL_ACTION_BACK);break;
                    case NOTIFICATIONS: performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);break;
                    case TYPE: edit(input.text);break;
                    case DELETE: edit(null);break;
                    case ENTER: enter();break;
                    default: gesture(input);
                }
            }catch(RuntimeException ignored){/* The app under the touch went away. */}
        }
    }
    /** Opens one everyday app, as if its icon was tapped. Never on a locked phone. */
    private void open(RemoteInput.App app){
        if(app==null||getSystemService(KeyguardManager.class).isKeyguardLocked())return;
        Intent[] choices;
        switch(app){
            case WHATSAPP: choices=new Intent[]{launcher("com.whatsapp"),launcher("com.whatsapp.w4b")};break;
            case YOUTUBE: choices=new Intent[]{launcher("com.google.android.youtube")};break;
            case GALLERY: choices=new Intent[]{Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_GALLERY),
                launcher("com.google.android.apps.photos")};break;
            case CAMERA: choices=new Intent[]{new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)};break;
            default: choices=new Intent[]{new Intent(Settings.ACTION_SETTINGS)};
        }
        for(Intent choice:choices){
            if(choice==null)continue;
            try{startActivity(choice.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return;}
            catch(RuntimeException ignored){/* Not on this phone: try the next one. */}
        }
        // Shown on the family member's phone, so the helper sees it in the picture too.
        Toast.makeText(this,Language.text(this,"This app is not available on this phone."),Toast.LENGTH_LONG).show();
    }
    private Intent launcher(String pkg){return getPackageManager().getLaunchIntentForPackage(pkg);}
    private void gesture(RemoteInput in){
        Point size=displaySize(this);
        // The phone turned after the helper's picture was taken: the position means nothing now.
        if((size.x>size.y)!=(in.width>in.height))return;
        float sx=size.x/(float)in.width,sy=size.y/(float)in.height;
        float x1=(in.x1+.5f)*sx,y1=(in.y1+.5f)*sy,x2=(in.x2+.5f)*sx,y2=(in.y2+.5f)*sy;
        if(onStopButton(x1,y1))return;
        Path path=new Path();path.moveTo(x1,y1);
        long time=60;
        if(in.kind==RemoteInput.Kind.HOLD)time=ViewConfiguration.getLongPressTimeout()+300L;
        if(in.kind==RemoteInput.Kind.SWIPE){path.lineTo(x2,y2);time=in.millis;}
        GestureDescription gesture=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,time)).build();
        final int started=epoch;
        gestureRunning=dispatchGesture(gesture,new GestureResultCallback(){
            @Override public void onCompleted(GestureDescription g){done();}
            @Override public void onCancelled(GestureDescription g){done();}
            private void done(){if(started==epoch){gestureRunning=false;next();}}
        },ui);
    }
    /** Inserts text at the cursor, or deletes one character when text is null. */
    private void edit(String text){
        AccessibilityNodeInfo field=findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if(field==null||!field.isEditable()||field.isPassword())return;
        String old=field.getText()==null||field.isShowingHintText()?"":field.getText().toString();
        int from=field.getTextSelectionStart(),to=field.getTextSelectionEnd();
        if(from<0||to<0||from>old.length()||to>old.length()){from=old.length();to=from;}
        if(from>to){int swap=from;from=to;to=swap;}
        if(text==null){
            if(from==to){if(from==0)return;from=old.offsetByCodePoints(from,-1);}
            text="";
        }
        Bundle value=new Bundle();
        value.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,old.substring(0,from)+text+old.substring(to));
        if(!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,value))return;
        Bundle cursor=new Bundle();
        cursor.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,from+text.length());
        cursor.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,from+text.length());
        field.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,cursor);
    }
    private void enter(){
        AccessibilityNodeInfo field=findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        // Older phones have no such action; the helper taps the key on the phone's keyboard instead.
        if(Build.VERSION.SDK_INT>=30&&field!=null&&field.isEditable())
            field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
    }

    // ----- The red stop button -----

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private boolean onStopButton(float x,float y){
        if(stopButton==null)return false;
        int[] at=new int[2];stopButton.getLocationOnScreen(at);
        return new Rect(at[0],at[1],at[0]+stopButton.getWidth(),at[1]+stopButton.getHeight()).contains((int)x,(int)y);
    }
    private boolean showStop(){
        TextView b=new TextView(this);
        b.setText("✕");b.setTextSize(34);b.setTextColor(Color.WHITE);b.setGravity(Gravity.CENTER);
        b.setContentDescription(Language.text(this,"Stop help now"));
        GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.rgb(190,38,38));circle.setStroke(dp(3),Color.WHITE);b.setBackground(circle);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(dp(68),dp(68),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Keeping the screen on matters: Android ends screen sharing when the phone locks.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.END|Gravity.CENTER_VERTICAL;p.x=dp(4);
        WindowManager manager=getSystemService(WindowManager.class);
        b.setOnClickListener(v->{Watcher w=watcher;finish();if(w!=null)w.stopPressed();});
        final int slop=ViewConfiguration.get(this).getScaledTouchSlop();
        b.setOnTouchListener(new android.view.View.OnTouchListener(){
            private float downY;private int startY;private boolean moved;
            @Override public boolean onTouch(android.view.View v,MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN: downY=e.getRawY();startY=p.y;moved=false;return true;
                    case MotionEvent.ACTION_MOVE:
                        if(Math.abs(e.getRawY()-downY)>slop)moved=true;
                        if(moved){p.y=startY+Math.round(e.getRawY()-downY);manager.updateViewLayout(v,p);}
                        return true;
                    case MotionEvent.ACTION_UP: if(!moved)v.performClick();return true;
                    default: return true;
                }
            }
        });
        try{manager.addView(b,p);stopButton=b;return true;}
        catch(RuntimeException e){return false;}
    }
}
