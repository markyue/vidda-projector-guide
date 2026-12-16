package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Direct Boot uses only APK assets and the clock supplied by Home. User media,
 * preferences and network clients must wait until the user is unlocked.
 */
final class LockedScreen extends View {
    private static final String[] DAYS={"周一","周二","周三","周四","周五","周六","周日"};
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Paint text=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF art=new RectF();
    private final Bitmap scene;
    private final Typeface numbers=Typeface.create(Typeface.SANS_SERIF,500,false);
    private final Typeface captions;
    private Shader shade;
    private float scale;
    private String clock="",date="";
    private boolean preview,entered;

    LockedScreen(Context c){this(c,null);}
    /** Only an unlocked preview may supply an already decoded desktop bitmap. */
    LockedScreen(Context c,Bitmap reuse){
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        scene=reuse!=null && !reuse.isRecycled()?reuse:bundled(c);
        captions=UiFont.medium(c);
        text.setTextAlign(Paint.Align.CENTER);
    }
    private static Bitmap bundled(Context c){
        try(java.io.InputStream in=c.getAssets().open(Wallpaper.STILL)){
            return BitmapFactory.decodeStream(in);
        }catch(java.io.IOException|RuntimeException|OutOfMemoryError unavailable){return null;}
    }
    boolean hasWallpaper(){return scene!=null && !scene.isRecycled();}
    Bitmap wallpaper(){return hasWallpaper()?scene:null;}
    String clockText(){return clock;}
    String dateText(){return date;}
    boolean preview(){return preview;}
    void setPreview(boolean value){preview=value;invalidate();}
    void setTime(String hhmm,int month,int day,int weekday){
        String d=month+"月"+day+"日  "+DAYS[Math.max(1,Math.min(7,weekday))-1];
        if(hhmm.equals(clock) && d.equals(date))return;
        clock=hhmm;date=d;invalidate();
    }

    // Animate one view property once. Home owns the preview and exit fades.
    // No frame callback or recurring invalidation while waiting for unlock.
    void startMotion(){
        if(preview || entered)return;
        entered=true;
        setAlpha(0f);
        animate().alpha(1f).setDuration(280).setInterpolator(new DecelerateInterpolator()).start();
    }
    void stopMotion(){animate().cancel();}
    @Override protected void onDetachedFromWindow(){stopMotion();super.onDetachedFromWindow();}

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w<=0 || h<=0)return;
        scale=Math.min(w/1920f,h/1080f);
        shade=new LinearGradient(0,0,0,h,
            new int[]{0x39030e1e,0x66030e1e,0x03030e1e,0x03030e1e,0x4a030e1e},
            new float[]{0,.30f,.54f,.74f,1},Shader.TileMode.CLAMP);
        if(hasWallpaper()){
            float fit=Math.max(w/(float)scene.getWidth(),h/(float)scene.getHeight());
            float dw=scene.getWidth()*fit,dh=scene.getHeight()*fit;
            art.set((w-dw)/2f,(h-dh)/2f,(w+dw)/2f,(h+dh)/2f);
        }
    }
    private void label(Canvas c,String value,float y,float size,Typeface face,float spacing,int color){
        text.setTypeface(face);
        text.setTextSize(size*scale);
        text.setLetterSpacing(spacing);
        text.setColor(color);
        text.setShadowLayer(size*.12f*scale,0,2*scale,0x55000a14);
        c.drawText(value,getWidth()*.5f,getHeight()*y,text);
    }
    @Override protected void onDraw(Canvas c){
        if(scale<=0)return;
        paint.setShader(null);
        if(hasWallpaper())c.drawBitmap(scene,null,art,paint);
        else c.drawColor(0xff182d47);
        paint.setShader(shade);c.drawRect(0,0,getWidth(),getHeight(),paint);
        // Keep the horizon open. Only previews have an instruction at the bottom.
        label(c,date,.192f,38,captions,.018f,0xeff4f8ff);
        label(c,clock,.355f,176,numbers,-.045f,0xfffafcff);
        if(preview)label(c,"预览 · 按任意键返回",.913f,28,captions,.015f,0xeff4f8ff);
    }
}
