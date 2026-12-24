package com.parenthelper.poc;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/** Explicit foreground handoff only. No auto-connection, access tokens, device controls,
 * accessibility grants or vendor permissions are requested by ParentHelper. */
final class AttendedSupport {
    private static final String QUICK="com.teamviewer.quicksupport.market";
    private static final String HELPER="com.teamviewer.teamviewer.market.mobile";
    private AttendedSupport(){}
    static void open(Activity a,boolean parent){
        String pkg=parent?QUICK:HELPER;
        Intent launch=a.getPackageManager().getLaunchIntentForPackage(pkg);
        if(launch!=null){try{a.startActivity(launch);return;}catch(ActivityNotFoundException|SecurityException ignored){}}
        try{
            a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id="+pkg)).setPackage("com.android.vending"));
        }catch(ActivityNotFoundException|SecurityException e){
            try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+pkg)));}
            catch(ActivityNotFoundException|SecurityException ignored){Toast.makeText(a,Language.text(a,"Open Google Play to install the support app."),Toast.LENGTH_LONG).show();}
        }
    }
}
