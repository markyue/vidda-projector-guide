package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/**
 * Direct Boot locked-phase screen of Home: shown from power-on until the user is
 * unlocked, then faded out over the desktop.
 * Pure drawing: the wallpaper is the same procedurally rendered landscape as the
 * desktop (Horizon), so nothing is read from or written to any storage, no network,
 * no settings. If rendering fails it falls back to the desktop's base gradient.
 */
final class LockedScreen extends View {
    static final long BREATH_MS=2400;
    private static final String[] DAYS={"周一","周二","周三","周四","周五","周六","周日"};
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Paint text=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF bounds=new RectF(),art=new RectF();
    private final Bitmap scene;
    private final float scale;
    private Shader base,shade,glow;
    private String clock="",date="";
    private long motionStart=-1;
    private boolean preview;

    LockedScreen(Context c){this(c,null);}
    /** @param reuse an already rendered desktop wallpaper, or null to render one now. */
    LockedScreen(Context c,Bitmap reuse){
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        scale=Math.min(getResources().getDisplayMetrics().widthPixels/1920f,
            getResources().getDisplayMetrics().heightPixels/1080f);
        Bitmap b=reuse;
        if(b==null || b.isRecycled()){
            b=null;
            try{b=Horizon.render();}catch(RuntimeException|OutOfMemoryError ignored){}
        }
        scene=b;
        text.setTextAlign(Paint.Align.CENTER);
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
    void startMotion(){if(motionStart<0)motionStart=SystemClock.uptimeMillis();invalidate();}
    void stopMotion(){motionStart=-1;}

    /** 0..1 breathing wave; exposed for tests. */
    static float breath(long elapsed){
        long m=elapsed%BREATH_MS;if(m<0)m+=BREATH_MS;
        double t=m/(double)BREATH_MS;
        return (float)(0.5-0.5*Math.cos(2*Math.PI*t));
    }
    private float px(float n){return n*scale;}
    private void label(Canvas c,String s,float y,float size,int color,Typeface face,float spacing,float shadow){
        text.setTypeface(face);text.setTextSize(px(size));text.setLetterSpacing(spacing);
        text.setColor(color);
        if(shadow>0)text.setShadowLayer(px(shadow),0,px(2),0x66000000);else text.clearShadowLayer();
        c.drawText(s,getWidth()/2f,y,text);
    }

    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        bounds.set(0,0,w,h);
        base=new LinearGradient(0,0,w,h,new int[]{0xff18314b,0xff0b1425,0xff101527},new float[]{0,.6f,1},Shader.TileMode.CLAMP);
        // Same top/bottom shading the normal desktop lays over the wallpaper.
        shade=new LinearGradient(0,0,0,h,new int[]{0x21030a16,0x00030a16,0x00030a16,0x9b030a16,0xda030a16},
            new float[]{0,.23f,.49f,.79f,1},Shader.TileMode.CLAMP);
        // Soft central dimming so the clock stays readable over the bright sunset.
        glow=new RadialGradient(w/2f,h*0.47f,Math.max(1f,w*0.40f),new int[]{0x80030a16,0x40030a16,0x00030a16},
            new float[]{0,.55f,1},Shader.TileMode.CLAMP);
        if(scene!=null){
            // Center-crop like the desktop backdrop.
            float s=Math.max(w/(float)scene.getWidth(),h/(float)scene.getHeight());
            float dw=scene.getWidth()*s,dh=scene.getHeight()*s;
            art.set((w-dw)/2f,(h-dh)/2f,(w+dw)/2f,(h+dh)/2f);
        }
    }

    @Override protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();
        if(w<=0 || h<=0)return;
        p.setShader(null);p.setColor(0xffffffff);
        if(hasWallpaper())c.drawBitmap(scene,null,art,p);
        else{p.setShader(base);c.drawRect(bounds,p);}
        p.setShader(shade);c.drawRect(bounds,p);
        p.setShader(glow);c.drawRect(bounds,p);
        p.setShader(null);

        float cx=w/2f;
        // Accent hairline above the clock, in the theme accent #7DE4C1.
        p.setColor(0xff7de4c1);p.setAlpha(0xd0);p.setStrokeWidth(Math.max(1f,px(3)));p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx-px(36),h*0.285f,cx+px(36),h*0.285f,p);
        p.setAlpha(255);

        label(c,clock,h*0.505f,176,0xfff8faff,Typeface.create("sans-serif-light",Typeface.NORMAL),-.045f,14);
        label(c,date,h*0.575f,38,0xeff4f7ff,Typeface.create("sans-serif",Typeface.NORMAL),.04f,8);

        long elapsed=motionStart<0?0:SystemClock.uptimeMillis()-motionStart;
        float dotY=h*0.672f,gap=px(30),r=px(7);
        for(int i=0;i<3;i++){
            float local=breath(elapsed-i*260L);
            p.setColor(0xffcfe3f2);
            p.setAlpha(Math.round(70+150*local));
            c.drawCircle(cx+(i-1)*gap,dotY,r*(0.82f+0.18f*local),p);
        }
        p.setAlpha(255);
        label(c,preview?"预览 · 按任意键返回":"正在启动",h*0.732f,26,
            0xffcedae9,Typeface.create("sans-serif",Typeface.NORMAL),.22f,6);
        label(c,"轻桌面",h*0.925f,28,0xb0dbe6f2,Typeface.create("sans-serif",Typeface.NORMAL),.36f,6);

        if(motionStart>=0 && isAttachedToWindow())postInvalidateOnAnimation();
    }
    @Override protected void onDetachedFromWindow(){stopMotion();super.onDetachedFromWindow();}
}
