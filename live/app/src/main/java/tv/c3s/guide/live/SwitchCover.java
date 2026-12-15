package tv.c3s.guide.live;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceView;
import java.util.concurrent.Executor;
import android.view.View;

/**
 * Keep a single low-resolution still only during channel changes. PixelCopy uses
 * this app's SurfaceView. No screen capture, media file or second stream.
 */
final class SwitchCover {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final View board;
    private final Runnable update;
    private final Executor copies;
    private final RectF rect=new RectF();
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap still;
    private boolean ready,copying,unsupported;
    private volatile int ticket;
    private int swaps,hits,missed;
    private long copyTime;
    boolean visible;
    private final Runnable clear=()->{
        if(!visible&&!copying){still=null;ready=false;}
    };
    SwitchCover(View view,Runnable callback,Executor worker){board=view;update=callback;copies=worker;}
    void prepare(SurfaceView sv){
        if(visible||ready||copying||unsupported||!sv.getHolder().getSurface().isValid())return;
        int width=sv.getWidth(),height=sv.getHeight();
        if(width<1||height<1)return;
        main.removeCallbacks(clear);
        long started=SystemClock.elapsedRealtime();
        int token=++ticket;
        Surface source=sv.getHolder().getSurface();
        float factor=Math.min(1920f/width,1080f/height);
        float dx=(1920-width*factor)*.5f,dy=(1080-height*factor)*.5f;
        rect.set(dx,dy,1920-dx,1080-dy);
        copying=true;
        // A 4K readback can block the caller for hundreds of ms on some TV GPUs.
        // Work exclusively on our own decoder surface and never make tuning wait.
        Bitmap reuse=still;
        still=null;
        copies.execute(()->{
            if(token!=ticket)return;
            try{
                Bitmap frame=reuse==null?Bitmap.createBitmap(960,540,Bitmap.Config.ARGB_8888):reuse;
                if(token!=ticket)return;
                PixelCopy.request(source,frame,status->{
                    if(token!=ticket)return;
                    copying=false;
                    ready=status==PixelCopy.SUCCESS;
                    still=ready?frame:null;
                    copyTime=SystemClock.elapsedRealtime()-started;
                    if(visible)board.invalidate();
                    else main.postDelayed(clear,1800);
                },main);
            }catch(RuntimeException|OutOfMemoryError e){
                main.post(()->{if(token==ticket){copying=false;unsupported=e instanceof OutOfMemoryError;}});
            }
        });
    }
    void engage(){
        swaps++;visible=true;
        main.removeCallbacks(clear);
        board.invalidate();
    }
    void finish(){
        if(!visible)return;
        if(ready)hits++;else missed++;
        final int token=ticket;
        // A decoder callback may precede the first SurfaceFlinger presentation.
        // Leave the cover until the following display traversal.
        board.postOnAnimation(()->board.postOnAnimation(()->{
            if(token!=ticket || !visible)return;
            visible=false;ready=false;copying=false;ticket++;
            main.removeCallbacks(clear);main.postDelayed(clear,1800);
            update.run();
        }));
    }
    void cancel(){
        ticket++;visible=false;ready=false;copying=false;still=null;
        main.removeCallbacksAndMessages(null);
    }
    void draw(Canvas canvas){
        if(!ready||still==null)return;
        canvas.drawColor(0xff000000);
        canvas.drawBitmap(still,null,rect,paint);
        canvas.drawColor(0x24071323);
    }
    String counters(){return " switches="+swaps+" retained="+hits+" missed="+missed+" copyMs="+copyTime;}
}
