package com.parenthelper.poc;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import java.io.ByteArrayOutputStream;

/** Shares the screen after Android's own approval prompt, and hosts tap help for the same period only. */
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
    private static final int LONG_EDGE=960,QUALITY=50;
    // Quick right after a touch, slower otherwise: the free relay has a small monthly data allowance.
    private static final long FAST_MS=300,SLOW_MS=900,TOUCH_WINDOW_MS=4000,ACK_WAIT_MS=5000;
    private long previousFrame;
    private int width,height;
    // The next four belong to the worker thread.
    private Image pending;
    private int unseen;
    private boolean hidden;
    private volatile long lastInput;
    private DisplayManager displays;
    private final Runnable pump=this::pump;
    private final DisplayManager.DisplayListener rotation=new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}
        @Override public void onDisplayChanged(int id) {
            if(id==android.view.Display.DEFAULT_DISPLAY && active) resize();
        }
    };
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
        boolean tapping=intent!=null && intent.getBooleanExtra("control",false);
        Notification n=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(Language.text(this,"ParentHelper: screen sharing"))
            .setContentText(Language.text(this,tapping?"Your approved helper can see and tap this phone.":"Your approved helper can view the shared screen."))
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
            Point size=captureSize();
            width=size.x;height=size.y;
            workerThread=new HandlerThread("ParentHelperScreen");workerThread.start();
            worker=new Handler(workerThread.getLooper());
            reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,4);
            display=projection.createVirtualDisplay("ParentHelperView",width,height,getResources().getDisplayMetrics().densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,worker);
            if(!session.startScreen()) throw new IllegalStateException("Session ended");
            active=true;running=true;
            displays=getSystemService(DisplayManager.class);
            displays.registerDisplayListener(rotation,worker);
            startHelp(intent.getBooleanExtra("control",false));
            reader.setOnImageAvailableListener(this::frame,worker);
            // A still screen may have been drawn before the listener existed.
            worker.post(()->frame(reader));
            ui.post(guard);
        } catch(RuntimeException e) { stopSelf(); }
        return START_NOT_STICKY;
    }
    private Point captureSize() {
        Point full=RemoteControlService.displaySize(this);
        double scale=Math.min(1.0,LONG_EDGE/(double)Math.max(full.x,full.y));
        return new Point(Math.max(2,(int)Math.round(full.x*scale)),Math.max(2,(int)Math.round(full.y*scale)));
    }
    /** With tap help set up, private screens are hidden and a stop button floats on top, even if only looking is allowed. */
    private void startHelp(boolean control) {
        final SessionClient s=session;
        s.peer=new SessionClient.Peer() {
            @Override public void input(RemoteInput input) {
                lastInput=SystemClock.elapsedRealtime();
                ui.post(()->{ if(active && s.control && s.approved) RemoteControlService.perform(input); });
            }
            @Override public void frameSeen() { worker.post(()->{ unseen=Math.max(0,unseen-1); pump(); }); }
        };
        if(!RemoteControlService.ready()) return;
        boolean touch=control && s.startControl();
        // Until the first look at the screen says otherwise, treat it as private.
        hidden=true;
        RemoteControlService.begin(touch,new RemoteControlService.Watcher() {
            @Override public void guardChanged(ScreenPolicy.Guard now) {
                s.sendGuard(now);
                worker.post(()->hide(now==ScreenPolicy.Guard.HIDDEN));
            }
            @Override public void stopPressed() { s.stop(); stopSelf(); }
        });
    }
    private void dropPending() { if(pending!=null) { pending.close(); pending=null; } }
    /** Disconnects capture on private screens. Reconnecting makes Android draw a fresh picture. */
    private void hide(boolean now) {
        if(!active) return;
        if(now) { hidden=true; dropPending(); display.setSurface(null); }
        else if(hidden) { display.setSurface(null); dropPending(); drain(); hidden=false; display.setSurface(reader.getSurface()); }
    }
    private void drain() { try(Image old=reader.acquireLatestImage()) { /* Closing discards it. */ } catch(IllegalStateException ignored) {} }
    private void resize() {
        try {
            Point size=captureSize();
            if(size.x==width && size.y==height) return;
            ImageReader old=reader;
            ImageReader next=ImageReader.newInstance(size.x,size.y,PixelFormat.RGBA_8888,4);
            old.setOnImageAvailableListener(null,null);
            display.setSurface(null);dropPending();
            width=size.x;height=size.y;reader=next;
            next.setOnImageAvailableListener(this::frame,worker);
            display.resize(width,height,getResources().getDisplayMetrics().densityDpi);
            if(!hidden) display.setSurface(next.getSurface());
            old.close();
        } catch(RuntimeException e) { ui.post(this::stopSelf); }
    }

    /** Always keeps the newest picture, so the helper never ends up looking at an old screen. */
    private void frame(ImageReader source) {
        if(!active || source!=reader) return;
        try {
            Image image=source.acquireLatestImage();
            if(image==null) return;
            dropPending();
            if(hidden) { image.close(); return; }
            pending=image;pump();
        } catch(RuntimeException e) { ui.post(this::stopSelf); }
    }
    private void later(long ms) { worker.removeCallbacks(pump);worker.postDelayed(pump,ms); }
    private void pump() {
        if(!active || hidden || pending==null || session==null || !session.approved) return;
        long now=SystemClock.elapsedRealtime();
        long wait=(now-lastInput<TOUCH_WINDOW_MS?FAST_MS:SLOW_MS)-(now-previousFrame);
        if(wait>0) { later(wait);return; }
        if(session.controlSupported && unseen>=2) {
            // frameSeen() continues this; the timeout covers a lost acknowledgement.
            if(now-previousFrame<ACK_WAIT_MS) { later(ACK_WAIT_MS-(now-previousFrame));return; }
            unseen=0;
        }
        if(session.congested()) { later(250);return; }
        if(getSystemService(KeyguardManager.class).isKeyguardLocked() ||
                !getSystemService(PowerManager.class).isInteractive() ||
                !notificationsAvailable(this)) { ui.post(this::stopSelf); return; }
        Image image=pending;pending=null;
        try {
            Image.Plane plane=image.getPlanes()[0];
            int w=image.getWidth(),h=image.getHeight(),stride=plane.getRowStride()/plane.getPixelStride();
            if(stride<w || plane.getPixelStride()!=4) return;
            Bitmap padded=Bitmap.createBitmap(stride,h,Bitmap.Config.ARGB_8888);
            Bitmap proper=null;
            try {
                padded.copyPixelsFromBuffer(plane.getBuffer());
                proper=Bitmap.createBitmap(padded,0,0,w,h);
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                proper.compress(Bitmap.CompressFormat.JPEG,QUALITY,out);
                previousFrame=now;unseen++;
                if(active && !session.sendImage(SessionClient.SCREEN,out.toByteArray())) ui.post(this::stopSelf);
            } finally {
                if(proper!=null && proper!=padded) proper.recycle();
                padded.recycle();
            }
        } catch(RuntimeException e) { ui.post(this::stopSelf); }
        finally { image.close(); }
    }

    @Override public void onDestroy() {
        active=false;running=false;ui.removeCallbacks(guard);
        RemoteControlService.end();
        if(session!=null) session.stopScreen();
        if(displays!=null) displays.unregisterDisplayListener(rotation);
        if(worker!=null) {
            // Release capture on its own thread, after any picture being compressed right now.
            final VirtualDisplay d=display;
            worker.removeCallbacks(pump);
            worker.post(()->{
                if(d!=null) d.release();
                dropPending();
                if(reader!=null) {reader.setOnImageAvailableListener(null,null);reader.close();}
            });
        }
        if(projection!=null) {
            projection.unregisterCallback(callback);
            projection.stop();
        }
        if(workerThread!=null) workerThread.quitSafely();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
