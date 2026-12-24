package com.parenthelper.poc;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.io.ByteArrayOutputStream;

/** View-only screen sharing; only a local system-approved MediaProjection starts capture. */
public final class ScreenShareService extends Service {
    private static final String CHANNEL="parenthelper_screen";
    private static final String STOP="com.parenthelper.STOP_SCREEN";
    static volatile boolean running=false;
    private volatile boolean active;
    private SessionClient session;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private HandlerThread workerThread;
    private Handler worker;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private long previousFrame;
    private int width,height;
    private final MediaProjection.Callback callback=new MediaProjection.Callback() {
        @Override public void onStop() { stopSelf(); }
    };
    private final Runnable guard=new Runnable() {
        @Override public void run() {
            if(!active) return;
            NotificationManager nm=getSystemService(NotificationManager.class);
            NotificationChannel ch=nm.getNotificationChannel(CHANNEL);
            KeyguardManager kg=getSystemService(KeyguardManager.class);
            PowerManager pm=getSystemService(PowerManager.class);
            if(session==null || !session.active() || !session.approved ||
                !nm.areNotificationsEnabled() || ch==null || ch.getImportance()==NotificationManager.IMPORTANCE_NONE ||
                kg.isKeyguardLocked() || !pm.isInteractive()) { stopSelf();return; }
            ui.postDelayed(this,1000);
        }
    };
    static void channel(Context context) {
        NotificationChannel ch=new NotificationChannel(CHANNEL,Language.text(context,"Live screen assistance"),NotificationManager.IMPORTANCE_LOW);
        ch.setDescription(Language.text(context,"Displays live screen sharing and an immediate stop action."));
        context.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    static boolean notificationsAvailable(Context context) {
        NotificationManager nm=context.getSystemService(NotificationManager.class);
        NotificationChannel ch=nm.getNotificationChannel(CHANNEL);
        return nm.areNotificationsEnabled() && ch!=null && ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if(intent!=null && STOP.equals(intent.getAction())) { stopSelf();return START_NOT_STICKY; }
        if(active) return START_NOT_STICKY;
        channel(this);
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,ScreenShareService.class).setAction(STOP),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(Language.text(this,"ParentHelper: screen sharing"))
            .setContentText(Language.text(this,"Your approved helper can view the shared screen."))
            .setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,Language.text(this,"Stop sharing"),stop).build()).build();
        try {
            if(Build.VERSION.SDK_INT>=29) startForeground(21,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(21,n);
            session=MainActivity.current;
            Intent data=null;
            if(intent!=null) {
                if(Build.VERSION.SDK_INT>=33) data=intent.getParcelableExtra("projection",Intent.class);
                else data=intent.getParcelableExtra("projection");
            }
            if(session==null || !session.parent || !session.active() || !session.approved ||
                    data==null || !notificationsAvailable(this)) { stopSelf();return START_NOT_STICKY; }
            MediaProjectionManager mgr=getSystemService(MediaProjectionManager.class);
            projection=mgr.getMediaProjection(Activity.RESULT_OK,data);
            if(projection==null) throw new IllegalStateException("Screen permission unavailable");
            projection.registerCallback(callback,ui);
            DisplayMetrics dm=getResources().getDisplayMetrics();
            int w=dm.widthPixels,h=dm.heightPixels;
            if(Build.VERSION.SDK_INT>=30) {
                Rect bounds=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
                w=bounds.width();h=bounds.height();
            }
            double scale=Math.min(1.0,960.0/Math.max(w,h));
            width=Math.max(2,(int)(w*scale)); height=Math.max(2,(int)(h*scale));
            workerThread=new HandlerThread("ParentHelperScreen");workerThread.start();
            worker=new Handler(workerThread.getLooper());
            reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);
            display=projection.createVirtualDisplay("ParentHelperView",width,height,dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,worker);
            if(!session.startScreen()) throw new IllegalStateException("Session ended");
            active=true;running=true;
            reader.setOnImageAvailableListener(this::frame,worker);
            ui.post(guard);
        } catch(RuntimeException e) { stopSelf(); }
        return START_NOT_STICKY;
    }

    private void frame(ImageReader source) {
        try(Image image=source.acquireLatestImage()) {
            if(image==null || !active || session==null || !session.approved) return;
            if(getSystemService(KeyguardManager.class).isKeyguardLocked() ||
                    !getSystemService(PowerManager.class).isInteractive() ||
                    !notificationsAvailable(this)) { ui.post(this::stopSelf); return; }
            long now=SystemClock.elapsedRealtime();
            if(now-previousFrame<700) return;
            previousFrame=now;
            Image.Plane plane=image.getPlanes()[0];
            int stride=plane.getRowStride()/plane.getPixelStride();
            if(stride<width || plane.getPixelStride()!=4) return;
            Bitmap padded=Bitmap.createBitmap(stride,height,Bitmap.Config.ARGB_8888);
            Bitmap proper=null;
            try {
                padded.copyPixelsFromBuffer(plane.getBuffer());
                proper=Bitmap.createBitmap(padded,0,0,width,height);
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                proper.compress(Bitmap.CompressFormat.JPEG,55,out);
                if(active && !session.sendImage(SessionClient.SCREEN,out.toByteArray())) ui.post(this::stopSelf);
            } finally {
                if(proper!=null && proper!=padded) proper.recycle();
                padded.recycle();
            }
        } catch(RuntimeException e) { ui.post(this::stopSelf); }
    }

    @Override public void onDestroy() {
        active=false;running=false;ui.removeCallbacks(guard);
        if(session!=null) session.stopScreen();
        if(display!=null) display.release();
        if(reader!=null) {reader.setOnImageAvailableListener(null,null);reader.close();}
        if(projection!=null) {
            projection.unregisterCallback(callback);
            projection.stop();
        }
        if(workerThread!=null) workerThread.quitSafely();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
