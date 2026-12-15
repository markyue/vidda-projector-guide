package tv.c3s.guide.home;

/** Sparse matching only inside the existing 430x120 prompt crop.
 * All three groups translate as one line. The middle group anchors two
 * bounded horizontal gaps. Scores below the action threshold return zero.
 * The input arrays remain owned by the caller. No image or state is retained.
 */
final class PromptLayout {
    private static final int W=430, H=120, N=60, STRIDE=N*4;
    private static final int NEED=(84*N+99)/100; // 51/60. No rounding up a weaker group.
    private static final int DX=40, DY=22, LEFT_GAP=6, RIGHT_GAP=14;
    private PromptLayout(){}

    private static int light(int rgb){
        return Math.min((rgb>>>16)&255,Math.min((rgb>>>8)&255,rgb&255));
    }

    // Return the exact hit count of a contender, or zero as soon as it cannot win.
    private static int hits(int[] pix,int[] ref,int base,int offset,int need){
        int misses=0;
        for(int i=base;i<base+STRIDE;i+=4){
            int fg=light(pix[offset+ref[i]+W*ref[i+1]]);
            if(fg>=162 && fg-light(pix[offset+ref[i+2]+W*ref[i+3]])>=60)continue;
            if(++misses>N-need)return 0;
        }
        return N-misses;
    }
    private static int near(int i){return (i&1)==0 ? i/2 : -(i+1)/2;}

    // Both sides have independent, tightly bounded gaps relative to the anchor.
    // Search separately rather than trying every combination of the two gaps.
    private static int side(int[] pix,int[] ref,int base,int offset,int low,int high,int need,int ceiling){
        int best=0;
        for(int i=0;i<=2*Math.max(-low,high);i++){
            int gap=near(i);
            if(gap<low || gap>high)continue;
            int n=hits(pix,ref,base,offset+gap,Math.max(need,best+1));
            if(n>=ceiling)return ceiling;
            if(n>best)best=n;
        }
        return best;
    }

    static int score(int[] pix,int[] ref){
        if(pix==null || pix.length!=W*H || ref==null || ref.length!=3*STRIDE)return 0;
        // Bounds include the paired background pixels. Never wrap at a row edge.
        int left=W, right=-1, top=H, bottom=-1, gap1=0, gap2=0, commonTop=0, commonBottom=H-1;
        for(int part=0;part<3;part++){
            int minX=W,maxX=-1,minY=H,maxY=-1;
            for(int i=part*STRIDE;i<(part+1)*STRIDE;i+=2){
                int x=ref[i],y=ref[i+1];
                if(x<0 || x>=W || y<0 || y>=H)return 0;
                minX=Math.min(minX,x);maxX=Math.max(maxX,x);
                minY=Math.min(minY,y);maxY=Math.max(maxY,y);
            }
            if(minX<=right)return 0;
            if(part==0)left=minX;
            if(part==1)gap1=minX-right;
            if(part==2)gap2=minX-right;
            right=maxX;
            top=Math.min(top,minY); bottom=Math.max(bottom,maxY);
            commonTop=Math.max(commonTop,minY); commonBottom=Math.min(commonBottom,maxY);
        }
        if(commonTop>commonBottom)return 0;
        int best=NEED-1;
        for(int yi=0;yi<=2*DY;yi++){
            int dy=near(yi);
            if(top+dy<0 || bottom+dy>=H)continue;
            for(int xi=0;xi<=2*DX;xi++){
                int dx=near(xi);
                // Only search positions for which the anchor and both side ranges fit.
                int low0=Math.max(-LEFT_GAP,-left-dx),high0=Math.min(LEFT_GAP,gap1-1);
                int low2=Math.max(-RIGHT_GAP,1-gap2),high2=Math.min(RIGHT_GAP,W-1-right-dx);
                if(low0>high0 || low2>high2)continue;
                int off=dy*W+dx;
                int a=hits(pix,ref,STRIDE,off,best+1);
                if(a<=best)continue;
                int b=side(pix,ref,0,off,low0,high0,best+1,a);
                if(b<=best)continue;
                int c=side(pix,ref,2*STRIDE,off,low2,high2,best+1,b);
                if(c>best)best=c;
                if(best==N)return 100;
            }
        }
        return best>=NEED?best*100/N:0;
    }
}
