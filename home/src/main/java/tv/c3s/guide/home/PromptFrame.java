package tv.c3s.guide.home;

/** Map just the existing prompt regions into the current window. A smaller
 * window keeps the same text proportions, not the projector's absolute x/y. */
final class PromptFrame {
    final int x,y,width,height;
    private PromptFrame(int x,int y,int w,int h){this.x=x;this.y=y;width=w;height=h;}
    static boolean valid(int w,int h){
        return w>=480 && h>=240 && w<=4096 && h<=2304 && w>=h && w<=h*4;
    }
    static PromptFrame map(int w,int h,int x,int y,int cw,int ch,int screenW,int screenH){
        if(!valid(w,h))return null;
        if(screenW>0 && screenH>0 && x>=0 && y>=0 && valid(cw,ch) &&
           x<=screenW-cw && y<=screenH-ch && (cw<screenW || ch<screenH) &&
           Math.abs((long)w*screenH-(long)h*screenW)<=2L*Math.max(screenW,screenH) &&
           (w==screenW && h==screenH || w==2*screenW && h==2*screenH)){
            int scale=w/screenW;
            return new PromptFrame(x*scale,y*scale,cw*scale,ch*scale);
        }
        return new PromptFrame(0,0,w,h);
    }
    // The system may provide either the display buffer or an already cropped
    // window. Only use a sub-panel fully contained in that window.
    static PromptFrame locate(int w,int h,int sw,int sh,int x,int y,int cw,int ch,
                              int px,int py,int pw,int ph){
        boolean panel=valid(pw,ph) && px>=x && py>=y && px-x<=cw-pw && py-y<=ch-ph;
        if(panel && (w==cw && h==ch || w==2*cw && h==2*ch))
            return map(w,h,px-x,py-y,pw,ph,cw,ch);
        return panel ? map(w,h,px,py,pw,ph,sw,sh) : map(w,h,x,y,cw,ch,sw,sh);
    }
    private int ref(int v){return Math.round(v*Math.min(width/1920f,height/1080f));}
    int left(int area){return x+(area==Match.BOTTOM?ref(Match.x(area)):width-ref(1920-Match.x(area)));}
    int top(int area){return y+(area==Match.BOTTOM?height-ref(1080-Match.y(area)):ref(Match.y(area)));}
    int right(int area){return left(area)+ref(Match.w(area));}
    int bottom(int area){return top(area)+ref(Match.h(area));}
    boolean same(PromptFrame p){return p!=null && x==p.x && y==p.y && width==p.width && height==p.height;}
    boolean partial(int w,int h){
        return x!=0 || y!=0 || w!=width || h!=height || !((w==1920&&h==1080)||(w==3840&&h==2160));
    }
}
