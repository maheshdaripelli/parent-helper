package com.parenthelper.poc;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Explicit language selection before the first family setup; no account or pairing changes. */
public final class LanguageActivity extends Activity {
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void add(LinearLayout root,android.view.View view,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(margin);root.addView(view,p);
    }
    private TextView label(String value,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return v;
    }
    private Button choice(String label,String language){
        Button b=new Button(this);b.setText(label);b.setTextSize(25);b.setAllCaps(false);
        b.setMinHeight(dp(76));b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(16,105,80)));
        b.setOnClickListener(v->{
            Language.save(this,language);
            startActivity(new Intent(this,MainActivity.class));
            finish();
        });
        return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(240,245,243));setContentView(scroll);
        if(Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);root.setPadding(dp(24),dp(30),dp(24),dp(30));scroll.addView(root);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.parenthelper_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        GradientDrawable shape=new GradientDrawable();shape.setColor(getColor(R.color.launcher_background));shape.setCornerRadius(dp(28));
        logo.setBackground(shape);logo.setClipToOutline(true);
        logo.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(logo,new LinearLayout.LayoutParams(dp(138),dp(138)));
        add(root,label("ParentHelper",32,Color.rgb(28,49,44),true),18);
        add(root,label("Choose your language",22,Color.rgb(28,49,44),true),24);
        add(root,label("మీ భాషను ఎంచుకోండి",22,Color.rgb(28,49,44),true),5);
        add(root,choice("English","en"),24);
        add(root,choice("తెలుగు","te"),12);
        add(root,label("You can change this later.",15,Color.rgb(86,112,102),false),20);
        add(root,label("మీరు దీన్ని తర్వాత మార్చుకోవచ్చు.",15,Color.rgb(86,112,102),false),4);
    }
}
