package tv.c3s.guide.home;

import android.graphics.*;
import java.util.Random;

/** Original static dusk landscape, rendered once on the launcher's low-priority worker. */
final class Horizon {
    private static final int W=1280, H=720;
    private Horizon(){}
    static Bitmap render(){
        Bitmap image=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(image);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        Random r=new Random(491);
        p.setShader(new LinearGradient(0,0,0,385,new int[]{0xff122540,0xff364e75,0xff7985a5,0xfffbb591,0xffffdfa8},
                new float[]{0,.30f,.58f,.89f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,0,W,H,p);
        p.setShader(new RadialGradient(858,335,508,0xaaffe4b2,0x00ff9b92,Shader.TileMode.CLAMP));
        c.drawRect(0,0,W,385,p);p.setShader(null);
        for(int i=0;i<94;i++){
            p.setColor(Color.argb(35+r.nextInt(100),245,247,255));
            c.drawCircle(r.nextFloat()*W,r.nextFloat()*167,.4f+r.nextFloat()*.69f,p);
        }
        for(int i=0;i<44;i++){
            float x=r.nextFloat()*W,y=211+r.nextFloat()*120,dx=20+210*r.nextFloat();
            p.setColor(i%3==0?0x18ffd6be:0x0b482954);
            c.drawOval(x-dx,y-1-r.nextFloat()*2,x+dx,y+1+r.nextFloat()*4,p);
        }
        p.setColor(0xfffff1cb);c.drawCircle(857,334,25,p);
        p.setShader(new LinearGradient(0,380,0,H,new int[]{0xffd0a1a0,0xff477392,0xff20506a,0xff122341},
                new float[]{0,.22f,.56f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,380,W,H,p);
        p.setShader(new RadialGradient(845,375,268,0x97fff1b9,0x00ffaf83,Shader.TileMode.CLAMP));
        c.drawRect(0,380,W,H,p);p.setShader(null);
        for(int i=0;i<600;i++){
            float t=r.nextFloat(),y=380+t*t*230,x=855+(r.nextFloat()-.5f)*(74+t*380);
            p.setColor(Color.argb(18+r.nextInt(55),255,228,181));
            c.drawRect(x,y,x+1+r.nextFloat()*32,y+1,p);
        }
        ridge(c,p,r,0xff928395,384,0,930,48,344);
        ridge(c,p,r,0xff646888,397,1280,715,20,330);
        ridge(c,p,r,0xff464f71,420,0,693,86,287);
        ridge(c,p,r,0xff304760,451,1280,952,36,271);
        ridge(c,p,r,0xff213954,487,0,807,109,263);
        ridge(c,p,r,0xff142f47,520,1280,1013,44,302);
        ridge(c,p,r,0xff0c233a,627,0,480,116,352);
        ridge(c,p,r,0xff0c2037,683,1280,900,36,443);
        image.setHasAlpha(false);return image;
    }
    private static void ridge(Canvas c,Paint p,Random r,int color,int floor,int start,int end,float scale,float top){
        Path path=new Path();path.moveTo(start,floor);
        double a=r.nextDouble()*6;
        float noise=0f;
        int points=Math.abs(end-start);
        for(int i=0;i<=points;i++){
            float t=(float)i/points;
            noise=.92f*noise+(r.nextFloat()-.5f)*2.2f;
            double contour=Math.sin(t*5+a)*.38+Math.sin(t*19+a)*.22+Math.sin(t*42)*.07+Math.cos(t*103)*.024;
            float y=floor+(1-t)*(top-floor+(float)contour*scale+noise);
            path.lineTo(start+t*(end-start),y);
        }
        path.lineTo(end,floor);path.close();p.setColor(color);c.drawPath(path,p);
    }
}
