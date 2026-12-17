package tv.c3s.guide.home;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/** Landscape tvOS proportion, two tangent-matched cubics per corner.
 * Paths and shaders are shared across cards with the same physical footprint. */
final class TileFrame {
    static final TileFrame FIVE=new TileFrame(284f,20);
    static final TileFrame SIX=new TileFrame(TvTheme.WIDTH,18);
    final float width,height;
    private final Path face,ring,gutter,inside;
    private final Shader highlight;
    private final float ratio;
    private TileFrame(float size,float corner){
        width=size;height=size*3f/5f;
        ratio=width/TvTheme.WIDTH;
        face=shape(width,height,corner,0);
        artPath.set(shape(TvTheme.WIDTH,TvTheme.WIDTH*3f/5f,corner/ratio,0));
        inside=shape(width,height,corner,1);
        gutter=shape(width,height,corner,-1.4f);
        ring=shape(width,height,corner,-4.3f);
        highlight=new LinearGradient(0,0,size*.8f,height,0x80ffffff,0x14ffffff,Shader.TileMode.CLAMP);
    }
    // The control points enter a flat edge with zero curvature. The two cubics
    // meet on the diagonal. The same offsets describe the focus halo and mask.
    static Path shape(float w,float h,float radius,float inset){
        float l=inset,t=inset,r=w-inset,b=h-inset,k=radius-inset;
        float a=k*1.50f,d=k*.288f,e=d*2,f=k*.912f;
        Path p=new Path();
        p.moveTo(l+a,t);p.lineTo(r-a,t);
        p.cubicTo(r-f,t,r-e,t,r-d,t+d);p.cubicTo(r,t+e,r,t+f,r,t+a);
        p.lineTo(r,b-a);p.cubicTo(r,b-f,r,b-e,r-d,b-d);p.cubicTo(r-e,b,r-f,b,r-a,b);
        p.lineTo(l+a,b);p.cubicTo(l+f,b,l+e,b,l+d,b-d);p.cubicTo(l,b-e,l,b-f,l,b-a);
        p.lineTo(l,t+a);p.cubicTo(l,t+f,l,t+e,l+d,t+d);p.cubicTo(l+e,t,l+f,t,l+a,t);
        p.close();return p;
    }
    private static void stroke(Canvas c,Paint p,Path path,float thickness,int color){
        p.setColor(color);p.setStrokeWidth(thickness);c.drawPath(path,p);
    }
    void draw(Canvas c,Paint p,Shader picture,float focus){
        p.setShader(null);p.setStyle(Paint.Style.FILL);
        c.save();c.translate(0,10+4*focus);
        p.setColor(0x36000610);c.drawPath(face,p);
        p.setStyle(Paint.Style.STROKE);
        stroke(c,p,face,23,0x08000000);stroke(c,p,face,15,0x0e000000);stroke(c,p,face,8,0x12000000);
        c.restore();
        if(focus>0){
            stroke(c,p,ring,32,fade(0x0f96c4ff,focus));
            stroke(c,p,ring,21,fade(0x1d9eceff,focus));
            stroke(c,p,ring,12,fade(0x2cbbd9ff,focus));
            stroke(c,p,ring,7,fade(0x31daeeff,focus));
        }
        c.save();c.scale(ratio,ratio);
        p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);p.setShader(picture);
        c.drawPath(artPath,p);p.setShader(null);
        c.restore();
        if(focus<1){p.setColor(fade(0x24000000,1-focus));c.drawPath(face,p);}
        p.setStyle(Paint.Style.STROKE);
        stroke(c,p,inside,5,0x05ffffff);stroke(c,p,inside,2,TvTheme.INNER);
        if(focus>0){
            p.setShader(highlight);p.setAlpha((int)(215*focus));p.setStrokeWidth(2.4f);c.drawPath(inside,p);
            p.setShader(null);
            stroke(c,p,gutter,2.8f,fade(0x7814273b,focus));
            stroke(c,p,ring,3f,fade(TvTheme.LIGHT,focus));
        }
        p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);
    }
    private final Path artPath= new Path();
    private static int fade(int color,float strength){return color&0x00ffffff | (Math.round((color>>>24)*strength)<<24);}
}
