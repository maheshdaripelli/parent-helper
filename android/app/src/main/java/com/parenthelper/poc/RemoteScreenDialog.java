package com.parenthelper.poc;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;

/** Full-screen view for the helper: the family member's screen, plus Back, Home, Recents and typing. */
final class RemoteScreenDialog {
    interface Actions { void send(RemoteInput input); void end(); }
    private final Activity activity;
    private final Actions actions;
    private final Dialog dialog;
    private final RemoteScreenView screen;
    private final TextView hint;
    private final LinearLayout keys;
    private String shown="";

    RemoteScreenDialog(Activity activity,Actions actions){
        this.activity=activity;this.actions=actions;
        dialog=new Dialog(activity,android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.rgb(16,24,22));
        LinearLayout top=new LinearLayout(activity);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(12),dp(6),dp(8),dp(6));
        hint=new TextView(activity);hint.setTextSize(16);hint.setTextColor(Color.WHITE);
        top.addView(hint,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=key("—",t("Close full screen"),Color.rgb(48,66,60),dialog::dismiss);
        top.addView(close,new LinearLayout.LayoutParams(dp(52),dp(48)));
        LinearLayout.LayoutParams stopSize=new LinearLayout.LayoutParams(dp(60),dp(48));stopSize.setMarginStart(dp(8));
        top.addView(key("✕",t("End help session"),Color.rgb(190,38,38),actions::end),stopSize);
        root.addView(top);
        screen=new RemoteScreenView(activity,actions::send);
        screen.setContentDescription(t("Your family member's screen"));
        root.addView(screen,new LinearLayout.LayoutParams(-1,0,1));
        keys=new LinearLayout(activity);keys.setPadding(dp(6),dp(6),dp(6),dp(6));
        addKey("▦",t("Open an app"),this::apps);
        addKey("◀",t("Back"),()->actions.send(RemoteInput.key(RemoteInput.Kind.BACK)));
        addKey("●",t("Home"),()->actions.send(RemoteInput.key(RemoteInput.Kind.HOME)));
        addKey("■",t("Recent apps"),()->actions.send(RemoteInput.key(RemoteInput.Kind.RECENTS)));
        addKey("▼",t("Notifications"),()->actions.send(RemoteInput.key(RemoteInput.Kind.NOTIFICATIONS)));
        addKey("⌨",t("Type"),this::type);
        root.addView(keys);
        dialog.setContentView(root);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setLayout(-1,-1);
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});
    }
    private String t(String s){return Language.text(activity,s);}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private TextView key(String symbol,String label,int color,Runnable action){
        TextView b=new TextView(activity);b.setText(symbol);b.setTextSize(24);b.setTextColor(Color.WHITE);b.setGravity(Gravity.CENTER);
        b.setContentDescription(label);
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));b.setBackground(d);
        b.setOnClickListener(v->action.run());return b;
    }
    private void addKey(String symbol,String label,Runnable action){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(56),1);p.setMargins(dp(3),0,dp(3),0);
        keys.addView(key(symbol,label,Color.rgb(48,66,60),action),p);
    }
    private void apps(){
        RemoteInput.App[] all=RemoteInput.App.values();
        String[] names=new String[all.length];
        for(int i=0;i<all.length;i++)names[i]=t(all[i].label);
        new AlertDialog.Builder(activity).setTitle(t("Open an app on their phone"))
            .setItems(names,(d,which)->actions.send(RemoteInput.open(all[which]))).show();
    }
    private void type(){
        EditText field=new EditText(activity);field.setTextSize(20);field.setMaxLines(4);
        field.setHint(t("First tap a text box on their screen"));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(RemoteInput.MAX_TEXT)});
        field.setSaveEnabled(false);field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        AlertDialog box=new AlertDialog.Builder(activity).setTitle(t("Type on their phone")).setView(field)
            .setPositiveButton(t("Send"),(d,w)->{
                RemoteInput typed=RemoteInput.type(field.getText().toString());
                if(typed!=null)actions.send(typed);
            })
            .setNeutralButton("⌫",null).setNegativeButton("↵",null).create();
        box.setOnShowListener(d->{
            // These two keep the box open so they can be pressed repeatedly.
            box.getButton(AlertDialog.BUTTON_NEUTRAL).setContentDescription(t("Delete one letter on their phone"));
            box.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->actions.send(RemoteInput.key(RemoteInput.Kind.DELETE)));
            box.getButton(AlertDialog.BUTTON_NEGATIVE).setContentDescription(t("Press Enter on their phone"));
            box.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->actions.send(RemoteInput.key(RemoteInput.Kind.ENTER)));
        });
        box.show();
    }
    void show(){if(!dialog.isShowing())dialog.show();}
    void dismiss(){if(dialog.isShowing())dialog.dismiss();}
    void frame(Bitmap bitmap){screen.setFrame(bitmap);}
    void update(boolean control,ScreenPolicy.Guard guard){
        boolean hidden=guard==ScreenPolicy.Guard.HIDDEN;
        String message=hidden?t("Private screen. Only they can see it."):
            !control?t("View only. Tap help is off on their phone."):guard==ScreenPolicy.Guard.LOOK?t("Ask them to tap this one, or press Home."):t("You can tap and scroll");
        if(!message.equals(shown)){shown=message;hint.setText(message);}
        screen.setTouch(control&&guard==ScreenPolicy.Guard.OPEN);
        screen.setAlpha(hidden?0f:1f);
        keys.setVisibility(control?View.VISIBLE:View.GONE);
    }
}
