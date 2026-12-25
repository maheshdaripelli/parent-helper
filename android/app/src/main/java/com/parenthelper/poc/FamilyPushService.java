package com.parenthelper.poc;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/** User-visible notification only. Never starts sharing or performs remote actions. */
public final class FamilyPushService extends FirebaseMessagingService {
    static final String CHANNEL="family_requests";
    static void channel(Context context){
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        NotificationChannel ch=new NotificationChannel(CHANNEL,Language.text(context,"Family help requests"),NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(Language.text(context,"Requests from people you paired with. Nothing is shared until you choose it."));
        ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        manager.createNotificationChannel(ch);
    }
    @Override public void onNewToken(String token){
        if(FamilyApi.role(this).equals("parent")){
            try{FamilyApi.updatePush(this,token,false);}catch(Exception ignored){/* Refresh on the next local app launch. */}
        }
    }
    @Override public void onMessageReceived(RemoteMessage message){
        String rid=message.getData().get("help_request");
        boolean pairing=false;
        if(rid==null){rid=message.getData().get("pairing_request");pairing=true;}
        if(rid==null||!rid.matches("[0-9a-f]{48}")||!FamilyApi.role(this).equals("parent"))return;
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        channel(this);
        // The request is fetched and authenticated in the visible activity;
        // arriving push data is never sufficient to authorize a session.
        Intent intent=new Intent(this,FamilyActivity.class).setAction("com.parenthelper.REVIEW")
            .putExtra(pairing?"pairing_request":"help_request",rid).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(this,rid.hashCode(),intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_help).setContentTitle(Language.text(this,pairing?"Family pairing request":"Family help request"))
            .setContentText(Language.text(this,pairing?"Tap to review a pairing request.":"Tap to review a request from your paired helper."))
            .setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,android.R.drawable.ic_menu_help),Language.text(this,"Review request"),open).build()).build();
        getSystemService(NotificationManager.class).notify(rid,100,notification);
    }
}
