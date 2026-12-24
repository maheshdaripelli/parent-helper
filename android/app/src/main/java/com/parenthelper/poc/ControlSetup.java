package com.parenthelper.poc;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

/** One-time setup of tap help. Explains it first; the person switches it on in Android's own settings. */
final class ControlSetup {
    private ControlSetup(){}
    static void open(Activity a){
        AlertDialog.Builder b=new AlertDialog.Builder(a)
            .setTitle(Language.text(a,"Turn on tap help?"))
            .setMessage(Language.text(a,"ParentHelper uses Android's Accessibility service so a helper you approve can tap, scroll and type on this phone. To keep you safe it also checks which app is open, and hides payment apps and password boxes. It works only during a session you allow. Nothing from the screen is saved. You can turn it off in Settings at any time."))
            .setNegativeButton(Language.text(a,"Cancel"),null)
            .setPositiveButton(Language.text(a,"Continue"),(d,w)->go(a,new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        // Android 13+ greys the switch out for apps installed from a file until the owner allows it in App info.
        if(Build.VERSION.SDK_INT>=33)b.setNeutralButton(Language.text(a,"Switch is greyed out"),(d,w)->
            new AlertDialog.Builder(a).setTitle(Language.text(a,"Switch is greyed out"))
                .setMessage(Language.text(a,"On the next screen tap the three dots at the top, then Allow restricted settings. Then come back and turn on tap help."))
                .setNegativeButton(Language.text(a,"Cancel"),null)
                .setPositiveButton(Language.text(a,"Continue"),(x,y)->go(a,new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",a.getPackageName(),null))))
                .show());
        b.show();
    }
    private static void go(Activity a,Intent i){
        try{a.startActivity(i);}
        catch(RuntimeException e){Toast.makeText(a,Language.text(a,"Open Settings, then Accessibility, then ParentHelper."),Toast.LENGTH_LONG).show();}
    }
}
