package tv.c3s.guide.home;

import android.graphics.*;

/** Static, draw-on-demand shapes. All dimensions are in a 100-unit square. */
final class SkyMark {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bolt=new Path();
    SkyMark(){
        p.setStrokeCap(Paint.Cap.ROUND);
        bolt.moveTo(48,58);bolt.lineTo(66,58);bolt.lineTo(54,72);
        bolt.lineTo(66,72);bolt.lineTo(40,98);bolt.lineTo(46,80);bolt.lineTo(35,80);bolt.close();
    }
    private void disk(Canvas c,float x,float y,float r,int color){
        p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawCircle(x,y,r,p);
    }
    private void line(Canvas c,float x,float y,float x1,float y1,float w,int color){
        p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(w);c.drawLine(x,y,x1,y1,p);
    }
    private void star(Canvas c,boolean day,float x,float y,float r){
        if(day){
            disk(c,x,y,r,0xffffd880);
            for(int j=0;j<8;j++){
                line(c,x,y-r*1.34f,x,y-r*1.62f,r*.20f,0xffffd880);
                c.rotate(45,x,y);
            }
        }else{
            p.setStyle(Paint.Style.FILL);p.setColor(0xffe4ecff);
            c.save();c.translate(x,y);c.scale(r/24,r/24);
            Path arc=new Path();arc.moveTo(-6,-30);arc.cubicTo(-53,-10,-16,51,25,13);
            arc.cubicTo(-4,18,-17,-11,-6,-30);arc.close();c.drawPath(arc,p);c.restore();
            disk(c,x+r*.68f,y-r*.55f,r*.14f,0xfff2f8ff);
        }
    }
    void draw(Canvas c,int code,boolean day,float x,float y,float size){
        c.save();c.translate(x-size/2,y-size/2);c.scale(size/100,size/100);
        if(code==0){star(c,day,50,50,27);c.restore();return;}
        if(code<0 || code<=2)star(c,day,67,32,18);
        boolean storm=code>=95, mist=code==45||code==48;
        boolean snow=(code>=71&&code<=77)||code==85||code==86;
        int white=0xffedf6ff;
        float cy=code>=45?55:68;
        disk(c,28,cy-6,18,white);disk(c,49,cy-18,24,white);disk(c,73,cy-6,18,white);
        c.drawRect(27,cy-12,74,cy+12,p);
        if(storm){p.setColor(0xffffcd67);c.drawPath(bolt,p);}
        else if(mist){
            line(c,18,77,72,77,6,0xffcae6fb);line(c,38,89,87,89,6,0xffbbdef6);
        }else if(snow){for(int j=0;j<3;j++)disk(c,30+j*20,82-j%2*5,5,white);}
        else if(code>=50)for(int j=0;j<3;j++){
            float dx=31+j*20;
            line(c,dx+4,78,dx-2,j==1?94:88,7,0xff81d6ff);
        }
        c.restore();
    }
}
