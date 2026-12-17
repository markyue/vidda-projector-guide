package tv.c3s.guide.home;

import android.graphics.*;
import android.view.View;
import android.view.animation.PathInterpolator;

/** All dimensions are in the 1920 x 1080 reference coordinate system. */
final class TvTheme {
    private TvTheme(){}
    static final int BG_START=0xff0b0d12, BG_END=0xff141824, TEXT=0xfff6f8fc, MUTED=0xb8e8eef9;
    static final int SURFACE=0xff1b202d, HIGH=0xff282f40, INNER=0x14ffffff, LIGHT=0xfff4faff;
    static final int SAFE_X=96, SAFE_Y=54, EDGE=144, GAP=48, MIN_GAP=32, COLUMNS=6;
    static final int WIDTH=232, SLOT=WIDTH+GAP, CARD_TOP=30, RADIUS=18;
    static final float HEIGHT=WIDTH*3f/5, SCALE=1.06f, IDLE=.86f;
    static final int SHELF_Y=792, SHELF_H=230, SHELF_R=40, TOP=842-CARD_TOP, SHELF_END=SHELF_Y+SHELF_H;
    static final int ROW=230, GRID_Y=337, NAME_SIZE=28, LABEL_GAP=42;
    static final int CLOCK=100, DATE=29, TEMP=63, ICON=67;
    static final int TOOL_X=1710, TOOL_Y=73, STEP=118;
    static final long DURATION=180;
    static final PathInterpolator EASE=new PathInterpolator(.2f,.75f,.25f,1f);
    static final PathInterpolator SLIDE=new PathInterpolator(.22f,.68f,.22f,1f);
    static long duration(int ms){
        float factor=android.animation.ValueAnimator.getDurationScale();
        return factor>0 && factor<1?Math.round(ms/Math.max(.1f,factor)):ms;
    }
    static float pointSize(int n){return new float[]{.78f,.9f,1f,1.18f,1.4f}[Math.max(0,Math.min(4,n))];}
    static void scale(View v,float zoom){
        v.animate().cancel();
        v.animate().scaleX(zoom).scaleY(zoom).setDuration(duration((int)DURATION)).setInterpolator(EASE).start();
    }
    static Shader background(float w,float h){
        return new LinearGradient(0,0,w,h,BG_START,BG_END,Shader.TileMode.CLAMP);
    }
    // A few tapered contours per tile. No saveLayer, blur, allocations or screen capture.
    private static final int[] AMBIENT={0x03000000,0x04000000,0x06000000,0x0a000000,0x10000000,0x15000000};
    private static final int[] RIM={0x06102e5f,0x081b4281,0x0f7fb1ff,0x15a7caff,0x20c1ddff,0x32d6e9ff};
    static void shadow(Canvas c,Paint p,float w,float h,float radius,boolean active){
        p.setShader(null);p.setStyle(Paint.Style.FILL);
        for(int i=0;i<AMBIENT.length;i++){
            float d=(AMBIENT.length-i)*(active?3.65f:2.9f),offset=(active?10:6)+d*.28f;
            p.setColor(AMBIENT[i]);
            c.drawRoundRect(-d,offset-d,w+d,h+offset+d,radius+d,radius+d,p);
        }
        if(active){
            p.setStyle(Paint.Style.STROKE);
            for(int i=0;i<RIM.length;i++){
                p.setStrokeWidth(34-5*i);p.setColor(RIM[i]);
                c.drawRoundRect(-4,-4,w+4,h+4,radius+4,radius+4,p);
            }
            p.setStyle(Paint.Style.FILL);
        }
    }
    static void finish(Canvas c,Paint p,float w,float h,float radius,boolean active){
        p.setShader(null);p.setStyle(Paint.Style.FILL);
        if(!active){p.setColor(0x24000000);c.drawRoundRect(0,0,w,h,radius,radius,p);}
        p.setStyle(Paint.Style.STROKE);
        for(int i=4;i>=1;i--){
            float r=radius-i;
            p.setStrokeWidth(i*2);p.setColor(i==1?INNER:0x03ffffff);
            c.drawRoundRect(i,i,w-i,h-i,r,r,p);
        }
        if(active){
            p.setColor(0x990a1220);p.setStrokeWidth(3f);
            c.drawRoundRect(-1.5f,-1.5f,w+1.5f,h+1.5f,radius+1.5f,radius+1.5f,p);
            p.setColor(LIGHT);
            c.drawRoundRect(-4.5f,-4.5f,w+4.5f,h+4.5f,radius+4.5f,radius+4.5f,p);
        }
        p.setStyle(Paint.Style.FILL);
    }
}
