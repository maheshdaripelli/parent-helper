package com.parenthelper.poc;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** The family member's screen on the helper's phone. Turns the helper's finger into tap, hold or swipe. */
final class RemoteScreenView extends View {
    interface Sink { void send(RemoteInput input); }
    private final Paint picture=new Paint(Paint.FILTER_BITMAP_FLAG),ring=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF area=new RectF();
    private final int slop;
    private final Sink sink;
    private Bitmap frame;
    private boolean touch;
    private float downX,downY,lastX,lastY;
    private long downTime,ringUntil;
    private boolean tracking,held,moved;
    private int downWidth,downHeight;
    private final Runnable hold=()->{
        if(tracking&&!moved){held=true;send(RemoteInput.Kind.HOLD,downX,downY);performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);}
    };

    RemoteScreenView(Context c,Sink sink){
        super(c);this.sink=sink;slop=ViewConfiguration.get(c).getScaledTouchSlop();
        ring.setStyle(Paint.Style.STROKE);ring.setStrokeWidth(5*getResources().getDisplayMetrics().density);
        ring.setColor(Color.rgb(74,222,160));
    }
    void setFrame(Bitmap value){frame=value;layoutFrame();invalidate();}
    void setTouch(boolean on){if(touch!=on){touch=on;cancel();}}
    private void cancel(){tracking=false;removeCallbacks(hold);}
    private void layoutFrame(){
        if(frame==null||getWidth()==0||getHeight()==0){area.setEmpty();return;}
        float scale=Math.min(getWidth()/(float)frame.getWidth(),getHeight()/(float)frame.getHeight());
        float w=frame.getWidth()*scale,h=frame.getHeight()*scale,left=(getWidth()-w)/2,top=(getHeight()-h)/2;
        area.set(left,top,left+w,top+h);
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){layoutFrame();}
    @Override protected void onDraw(Canvas canvas){
        canvas.drawColor(Color.rgb(16,24,22));
        if(frame!=null)canvas.drawBitmap(frame,null,area,picture);
        if(android.os.SystemClock.uptimeMillis()<ringUntil){
            canvas.drawCircle(lastX,lastY,22*getResources().getDisplayMetrics().density,ring);
            postInvalidateDelayed(80);
        }
    }
    private int px(float x){return Math.max(0,Math.min(frame.getWidth()-1,(int)((x-area.left)*frame.getWidth()/area.width())));}
    private int py(float y){return Math.max(0,Math.min(frame.getHeight()-1,(int)((y-area.top)*frame.getHeight()/area.height())));}
    /** False if the picture turned while the finger was down. */
    private boolean sameFrame(){return frame!=null&&!area.isEmpty()&&frame.getWidth()==downWidth&&frame.getHeight()==downHeight;}
    private void send(RemoteInput.Kind kind,float x,float y){
        if(sameFrame()){sink.send(RemoteInput.touch(kind,frame.getWidth(),frame.getHeight(),px(x),py(y)));flash(x,y);}
    }
    private void flash(float x,float y){lastX=x;lastY=y;ringUntil=android.os.SystemClock.uptimeMillis()+350;invalidate();}
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!touch||frame==null)return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(!area.contains(e.getX(),e.getY()))return false;
                downX=e.getX();downY=e.getY();downTime=e.getEventTime();
                downWidth=frame.getWidth();downHeight=frame.getHeight();
                tracking=true;held=false;moved=false;
                postDelayed(hold,ViewConfiguration.getLongPressTimeout());return true;
            case MotionEvent.ACTION_POINTER_DOWN: cancel();return true;
            case MotionEvent.ACTION_MOVE:
                if(tracking&&!moved&&Math.hypot(e.getX()-downX,e.getY()-downY)>slop){moved=true;removeCallbacks(hold);}
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(hold);
                if(tracking&&!held){
                    if(!moved){performClick();send(RemoteInput.Kind.TAP,downX,downY);}
                    else if(sameFrame()){
                        sink.send(RemoteInput.swipe(frame.getWidth(),frame.getHeight(),px(downX),py(downY),px(e.getX()),py(e.getY()),e.getEventTime()-downTime));
                        flash(e.getX(),e.getY());
                    }
                }
                tracking=false;return true;
            case MotionEvent.ACTION_CANCEL: cancel();return true;
            default: return true;
        }
    }
    @Override protected void onDetachedFromWindow(){cancel();super.onDetachedFromWindow();}
}
