package com.parenthelper.poc;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared, accessible app identity for both the family and session screens. */
final class BrandHeader {
    private BrandHeader() {}
    private static int dp(Context c,float n) {
        return Math.round(n*c.getResources().getDisplayMetrics().density);
    }
    static LinearLayout create(Context c,int ink,int muted) {
        LinearLayout row=new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(c);
        logo.setImageResource(R.drawable.parenthelper_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(c.getColor(R.color.launcher_background));
        shape.setCornerRadius(dp(c,16));
        logo.setBackground(shape);
        logo.setClipToOutline(true);
        LinearLayout.LayoutParams imageParams=new LinearLayout.LayoutParams(dp(c,76),dp(c,76));
        imageParams.setMarginEnd(dp(c,14));
        row.addView(logo,imageParams);
        LinearLayout labels=new LinearLayout(c);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView title=new TextView(c);
        title.setText("ParentHelper");
        title.setTextColor(ink);
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        labels.addView(title);
        TextView subtitle=new TextView(c);
        subtitle.setText(Language.text(c,"Help your family, wherever you are."));
        subtitle.setTextColor(muted);
        subtitle.setTextSize(15);
        labels.addView(subtitle);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        return row;
    }
}
