package tv.c3s.guide.home;

import java.util.Arrays;
import java.util.Random;

/** Exercise the alternate layout inside each existing crop, without device inputs. */
public final class CrossLayoutTest {
    private static final int BLACK=0xff000000, WHITE=0xffffffff;
    private static int positive, negative;
    private final int area, w, h, gap;
    private final boolean color;
    private final int[] ref, pixels;

    private CrossLayoutTest(int area) {
        this.area=area;
        color=area==1;
        ref=color ? Glyphs.BOTTOM : Glyphs.TOP;
        w=area==1 ? 420 : 320;
        h=area==1 ? 104 : 84;
        gap=color ? 12 : 8;
        pixels=new int[w*h];
    }

    private void part(int[] model,int scale,int group,int dx,int dy,int samples,int fg) {
        int originX=model==Glyphs.BOTTOM ? 160 : 210;
        int originY=model==Glyphs.BOTTOM ? 42 : 52;
        for(int i=400*group;i<400*group+4*samples;i+=4) {
            int x=w/2+dx+(int)Math.round((model[i]-originX)*scale/100.0);
            int y=h/2+dy+(int)Math.round((model[i+1]-originY)*scale/100.0);
            if(x<0||x>=w||y<0||y>=h)throw new AssertionError("invalid test datum");
            pixels[x+y*w]=fg;
        }
    }
    private void scene(int scale,int dx,int dy,int delta,int vertical,int a,int b,int fg,int bg) {
        Arrays.fill(pixels,bg);
        part(ref,scale,0,dx,dy,a,fg);
        part(ref,scale,1,dx+delta,dy+vertical,b,fg);
    }
    private void check(int min,int max,String test) {
        int before=Arrays.hashCode(pixels);
        int score=CommandLayout.score(pixels,area);
        if(score<min || score>max)throw new AssertionError(test+" area="+area+" got "+score);
        if(before!=Arrays.hashCode(pixels))throw new AssertionError("image was changed");
        if(min>0)positive++;else negative++;
    }
    private void reject(String test){check(0,0,test);}
    private void bounds() {
        int[] sizes={100,92,96,104,108};
        for(int scale:sizes){
            int xBound=area==1?(scale==100?70:53):(scale==100?32:20);
            int yBound=area==1?31:20;
            for(int sign:new int[]{1,-1}){
                for(int dx=-xBound;dx<=xBound;dx++){
                    scene(scale,dx,sign*yBound,sign*gap,0,100,100,WHITE,BLACK);
                    check(scale==100?100:68,100,"max y and edge gap");
                }
                for(int dy=-yBound;dy<=yBound;dy++){
                    scene(scale,sign*xBound,dy,-sign*gap,0,100,100,WHITE,BLACK);
                    check(scale==100?100:68,100,"max x and edge gap");
                }
                scene(scale,sign*(xBound+1),0,0,0,100,100,WHITE,BLACK);
                reject("one beyond x");
                scene(scale,0,sign*(yBound+1),0,0,100,100,WHITE,BLACK);
                reject("one beyond y");
                scene(scale,0,0,sign*(gap+1),0,100,100,WHITE,BLACK);
                reject("one beyond spacing");
                scene(scale,0,0,0,sign,100,100,WHITE,BLACK);
                reject("one row off");
                for(int n:new int[]{0,1,50,67}){
                    scene(scale,sign*xBound,sign*yBound,0,0,n,100,WHITE,BLACK);
                    reject("weak left");
                    scene(scale,sign*xBound,sign*yBound,0,0,100,n,WHITE,BLACK);
                    reject("weak right");
                }
            }
        }
        for(int n=68;n<=100;n++){
            scene(100,1,-1,-8,0,n,100,0xff9e8a83,0xff78ffff);
            check(n,n,"38 red and left threshold");
            scene(100,-1,1,8,0,100,n,0xff9e8a83,0xff78ffff);
            check(n,n,"38 red and right threshold");
        }
        scene(100,2,3,2,0,100,100,0xff9e8a83,0xff790000);
        reject("red difference 37");
        for(int fg:new int[]{0xff9e8983,0xff9e8a82,0xff9e0000}){
            scene(100,2,3,1,0,100,100,fg,BLACK);
            check(color?0:100,color?0:100,"color constraint follows shape");
        }
        scene(100,-3,-4,-6,0,100,100,0xff9dffff,BLACK);
        reject("red under 158");
        scene(100,-3,-4,-6,0,100,100,BLACK,WHITE);
        reject("inverted edge");
    }
    private void conflicts(){
        int[] normal=area==1?Glyphs.TOP:Glyphs.BOTTOM;
        for(int group=0;group<2;group++){
            Arrays.fill(pixels,BLACK);
            part(ref,100,group,0,0,100,WHITE);
            part(normal,100,1-group,0,0,100,WHITE);
            reject("mixed shapes");
            Arrays.fill(pixels,BLACK);
            part(ref,92,group,0,0,100,WHITE);
            part(ref,108,1-group,0,0,100,WHITE);
            reject("mixed scales");
            Arrays.fill(pixels,BLACK);
            part(ref,100,group,0,-12,100,WHITE);
            part(ref,100,1-group,0,12,100,WHITE);
            part(ref,100,group,0,12,66,WHITE);
            part(ref,100,1-group,0,-12,66,WHITE);
            reject("two incomplete rows");
        }
        Arrays.fill(pixels,BLACK);
        part(ref,100,0,131,0,100,WHITE);
        part(ref,100,1,-122,0,100,WHITE);
        reject("swapped order");
        Arrays.fill(pixels,BLACK);
        part(ref,100,0,0,0,100,WHITE);
        part(ref,100,1,-93,0,100,WHITE);
        reject("overlap");
        Arrays.fill(pixels,BLACK);
        part(ref,100,0,-14,0,100,WHITE);
        part(ref,100,1,14,0,100,WHITE);
        reject("distant islands");
    }
    private void backgrounds(){
        Random r=new Random(area+81327);
        for(int n=0;n<64;n++){
            int bg=r.nextInt(219);
            for(int i=0;i<pixels.length;i++)
                pixels[i]=0xff000000|((bg+r.nextInt(38))<<16)|r.nextInt(65536);
            reject("limited red channel range");
            for(int i=0;i<pixels.length;i++)
                pixels[i]=r.nextBoolean()?WHITE:BLACK;
            part(ref,100,n&1,17,-4,100,WHITE);
            reject("random plus incomplete command");
        }
        for(int c:new int[]{158,159,180,201,217,218,255}){
            Arrays.fill(pixels,0xff000000|c*0x10101);
            pixels[pixels.length-1]=BLACK;
            reject("nearly uniform edge field");
        }
        Arrays.fill(pixels,BLACK);
        reject("no retained mask");
    }

    public static void main(String[] args) {
        for(int i=1;i<=2;i++){
            CrossLayoutTest t=new CrossLayoutTest(i);
            t.bounds();t.conflicts();t.backgrounds();
        }
        System.out.println("Cross checks passed. Positive "+positive+", negative "+negative);
    }
}
