package tv.c3s.guide.home;

import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.function.BooleanSupplier;

/**
 * One local, silent video plane behind the desktop. No snapshots, CPU frame
 * copies, wakelocks, audio focus, per-frame Java callbacks or background service.
 * Only the active launcher owns the plane. Android still controls sleep and HDMI.
 */
final class Aerial {
    static final String PREF="aerial.auto";
    static final long MOTION_MS=45000, FULL_MS=60000, TIMEOUT_MS=6000;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Activity owner;
    private final FrameLayout stage;
    private final View chrome, backdrop;
    private final BooleanSupplier ready;
    private final Runnable launch=this::idle, hide=this::hideChrome, timeout=()->failed();
    private File movie;
    private boolean bundled;
    private Session session;
    private boolean resumed, automatic, scheduled, manual, swallowTouch;
    private int swallowed=KeyEvent.KEYCODE_UNKNOWN;
    private long idleSince, requested, firstMs=-1;
    private int starts, errors, stops,decodedWidth,decodedHeight,bufferWidth,bufferHeight;
    private boolean resolved,awaitingBack;
    boolean motion, full;

    Aerial(Activity owner, FrameLayout stage, View chrome, View backdrop, BooleanSupplier ready){
        this.owner=owner;this.stage=stage;this.chrome=chrome;this.backdrop=backdrop;this.ready=ready;
    }
    void asset(File f,boolean sample){
        if(resolved){
            boolean requested=showing();
            cancelAlarm();stop();
            awaitingBack=requested;
            decodedWidth=decodedHeight=bufferWidth=bufferHeight=0;
            firstMs=-1;
        }
        movie=f;bundled=sample;
        assetReady();
    }
    private boolean available(){return movie!=null || bundled;}
    private void assetReady(){
        resolved=true;boolean request=awaitingBack;awaitingBack=false;
        if(resumed && !(request && begin(true)))arm();
    }
    void resume(boolean allow){
        automatic=allow;resumed=true;arm();
    }
    void pause(){
        resumed=false;awaitingBack=false;swallowed=KeyEvent.KEYCODE_UNKNOWN;swallowTouch=false;
        cancelAlarm();stop();
    }
    private void cancelAlarm(){ui.removeCallbacks(launch);scheduled=false;}
    private void arm(){
        idleSince=SystemClock.uptimeMillis();
        if(!resumed || !automatic || !available() || scheduled || session!=null)return;
        scheduled=true;
        ui.postDelayed(launch,MOTION_MS);
    }
    // A long remote repeat only updates idleSince. It does not queue a timer per key.
    private void idle(){
        scheduled=false;
        long left=MOTION_MS-(SystemClock.uptimeMillis()-idleSince);
        if(left>0){scheduled=true;ui.postDelayed(launch,left);return;}
        begin(false);
    }
    private boolean eligible(){
        if(!resumed || !ready.getAsBoolean() || !owner.hasWindowFocus() ||
           owner.isFinishing() || owner.isDestroyed() || owner.isInPictureInPictureMode())return false;
        try{
            PowerManager p=owner.getSystemService(PowerManager.class);
            AudioManager a=owner.getSystemService(AudioManager.class);
            return p!=null && p.isInteractive() && a!=null && !a.isMusicActive();
        }catch(RuntimeException e){return false;}
    }
    boolean showing(){return full || manual || awaitingBack;}
    boolean preview(){
        if(!resolved && session==null && eligible()){awaitingBack=true;return true;}
        if(session==null)return begin(true);
        // Promote an idle background or a pending first frame in place.
        if(showing() || !eligible())return false;
        manual=true;
        ui.removeCallbacks(hide);
        if(motion)hideChrome();
        return session!=null;
    }
    private boolean begin(boolean now){
        if(!available() || session!=null || !eligible())return false;
        cancelAlarm();requested=SystemClock.uptimeMillis();manual=now;
        Session s=new Session(movie);
        session=s;starts++;
        ui.postDelayed(timeout,TIMEOUT_MS);
        try{stage.addView(s.plane,0,new FrameLayout.LayoutParams(-1,-1));}
        catch(RuntimeException e){failed();return false;}
        return true;
    }
    private void playing(Session s){
        if(session!=s || motion)return;
        ui.removeCallbacks(timeout);
        if(!eligible()){stop();return;}
        firstMs=SystemClock.uptimeMillis()-requested;
        motion=true;backdrop.invalidate();
        if(manual)hideChrome();else ui.postDelayed(hide,Math.max(0,FULL_MS-(SystemClock.uptimeMillis()-idleSince)));
    }
    private void hideChrome(){
        if(session==null || !motion)return;
        if(!eligible()){stop();return;}
        full=true;
        // Keep the focus tree intact. No full-screen crossfade or offscreen blur layer.
        chrome.setAlpha(0f);
        chrome.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    private void failed(){
        if(session==null)return;
        errors++;stop(); // no automatic retries while the user remains idle
    }
    private void stop(){
        Session s=session;
        if(s==null)return;
        session=null;stops++;
        ui.removeCallbacks(hide);ui.removeCallbacks(timeout);
        boolean restore=full;
        motion=full=manual=false;
        if(restore){
            chrome.setAlpha(1f);
            chrome.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        }
        backdrop.invalidate();
        s.close();
        if(s.plane.getParent()==stage)stage.removeView(s.plane);
    }
    boolean wake(){
        boolean consume=full || manual || awaitingBack;awaitingBack=false;
        stop();arm();return consume;
    }
    boolean key(KeyEvent e){
        int k=e.getKeyCode();
        if(e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0)swallowed=KeyEvent.KEYCODE_UNKNOWN;
        if(swallowed!=KeyEvent.KEYCODE_UNKNOWN && k==swallowed){
            if(e.getAction()==KeyEvent.ACTION_UP)swallowed=KeyEvent.KEYCODE_UNKNOWN;
            return true;
        }
        if(e.getAction()==KeyEvent.ACTION_DOWN && wake()){swallowed=k;return true;}
        return false;
    }
    boolean touch(MotionEvent e){
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN)swallowTouch=wake();
        boolean result=swallowTouch;
        if(a==MotionEvent.ACTION_UP || a==MotionEvent.ACTION_CANCEL)swallowTouch=false;
        return result;
    }
    String state(){
        return "C3S-AERIAL source="+(available()?1:0)+" state="+(full?"saver":motion?"motion":session!=null?"loading":"still")+
            " starts="+starts+" stops="+stops+" errors="+errors+" firstMs="+firstMs+" timer="+(scheduled?1:0)+
            " video="+decodedWidth+"x"+decodedHeight+" buffer="+bufferWidth+"x"+bufferHeight+
            " scene="+(movie!=null?"custom":bundled?"bundled":"still");
    }

    private final class Session implements SurfaceHolder.Callback {
        final SurfaceView plane=new SurfaceView(owner);
        final File input;
        HandlerThread thread;
        Handler io;
        volatile boolean closed;
        MediaPlayer player; // decoder thread only
        Session(File f){
            input=f;plane.setFocusable(false);plane.setClickable(false);
            plane.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            plane.getHolder().addCallback(this);
        }
        @Override public void surfaceChanged(SurfaceHolder h,int format,int width,int height){if(!closed && session==this){bufferWidth=width;bufferHeight=height;}}
        @Override public void surfaceDestroyed(SurfaceHolder h){if(!closed)fail();}
        @Override public void surfaceCreated(SurfaceHolder h){
            if(closed || io!=null)return;
            Surface surface=h.getSurface();
            thread=new HandlerThread("aerial-player",android.os.Process.THREAD_PRIORITY_BACKGROUND);
            thread.start();io=new Handler(thread.getLooper());
            io.post(()->prepare(surface));
        }
        private void fail(){ui.post(()->{if(session==this)failed();});}
        private void readyToStart(MediaPlayer mp){
            int w=mp.getVideoWidth(),h=mp.getVideoHeight();
            if(w<1 || h<1 || w>4096 || h>2304){fail();return;}
            // Set the decoded buffer size on the video plane only. The window and
            // desktop stay at their original resolution. Never change system modes.
            ui.post(()->{
                if(closed || session!=this)return;
                try{
                    decodedWidth=w;decodedHeight=h;
                    if(w>plane.getWidth() || h>plane.getHeight())plane.getHolder().setFixedSize(w,h);
                }catch(RuntimeException ignored){}
                if(!closed)io.post(()->{
                    if(closed)return;
                    try{
                        mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT);
                        mp.setLooping(true);mp.start();
                    }catch(RuntimeException missed){fail();}
                });
            });
        }
        private void prepare(Surface surface){
            if(closed)return;
            try{
                if(!surface.isValid()){fail();return;}
                MediaPlayer p=new MediaPlayer();player=p;
                p.setOnErrorListener((mp,what,extra)->{fail();return true;});
                p.setOnInfoListener((mp,what,extra)->{
                    if(what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)ui.post(()->playing(this));
                    return true;
                });
                p.setOnPreparedListener(mp->{
                    if(closed)return;
                    try{
                        for(MediaPlayer.TrackInfo t:mp.getTrackInfo()){
                            if(t.getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO){fail();return;}
                        }
                        readyToStart(mp);
                    }catch(RuntimeException e){fail();}
                });
                if(input==null){
                    // The demo shares an APK with other files. Never pass the raw
                    // descriptor without its byte range to the platform decoder.
                    try(AssetFileDescriptor fd=owner.getAssets().openFd(Wallpaper.MOVIE)){
                        p.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
                    }
                }else{
                    try(FileInputStream fd=new FileInputStream(input)){p.setDataSource(fd.getFD());}
                }
                p.setSurface(surface);p.setVolume(0,0);
                if(!closed)p.prepareAsync();
            }catch(IOException|RuntimeException e){fail();}
        }
        void close(){
            closed=true;plane.getHolder().removeCallback(this);
            // Releasing a codec can block for tens of milliseconds. Never block a key on it.
            if(io!=null)io.post(()->{
                try{if(player!=null)player.release();}
                catch(RuntimeException ignored){}
                finally{player=null;thread.quitSafely();}
            });
        }
    }
}
