package tv.c3s.guide.home;

import java.util.Arrays;
import java.util.Random;

/** Pure synthetic fixtures. No images, network, IPC or Android runtime. */
public final class PromptLayoutTest {
    private static final int W=430,H=120;
    private static int tested;
    private static void expect(int expected,int actual,String label){
        tested++;
        if(actual!=expected)throw new AssertionError(label+" expected "+expected+" observed "+actual);
    }
    private static void add(int[] frame,int[] ref,int part,int x,int y,int n,int value){
        for(int i=240*part;i<240*part+4*n;i+=4){
            int xx=ref[i]+x,yy=ref[i+1]+y;
            if(xx<0||xx>=W||yy<0||yy>=H)throw new AssertionError("invalid fixture");
            frame[yy*W+xx]=value;
        }
    }
    private static int[] frame(int[] ref,int dx,int dy,int l,int r,int ty,int weak,int n,int fg,int bg){
        int[] pix=new int[W*H];
        Arrays.fill(pix,bg);
        for(int p=0;p<3;p++)add(pix,ref,p,dx+(p==0?l:p==2?r:0),dy+(p==2?ty:0),p==weak?n:60,fg);
        return pix;
    }
    private static int[] normal(int[] ref,int dx,int dy,int l,int r){
        return frame(ref,dx,dy,l,r,0,-1,60,0xffffffff,0xff000000);
    }
    private static void valid(int[] ref){
        expect(100,PromptLayout.score(normal(ref,0,0,0,0),ref),"exact");
        expect(100,PromptLayout.score(normal(ref,0,0,0,9),ref),"single-digit badge +9");
        expect(100,PromptLayout.score(normal(ref,16,-10,5,-9),ref),"independent spacing");
        expect(100,PromptLayout.score(normal(ref,-40,-22,-6,-14),ref),"left boundary");
        expect(100,PromptLayout.score(normal(ref,40,22,6,14),ref),"right boundary");
        for(int p=0;p<3;p++){
            expect(85,PromptLayout.score(frame(ref,3,2,0,9,0,p,51,0xffffff,0),ref),"51 valid "+p);
            expect(0,PromptLayout.score(frame(ref,3,2,0,9,0,p,50,0xffffff,0),ref),"50 insufficient "+p);
            expect(0,PromptLayout.score(frame(ref,0,0,0,0,0,p,0,0xffffff,0),ref),"missing "+p);
        }
        expect(100,PromptLayout.score(frame(ref,0,0,0,0,0,-1,60,0xa2a2a2,0x666666),ref),"contrast exact");
        expect(0,PromptLayout.score(frame(ref,0,0,0,0,0,-1,60,0xffffa1,0),ref),"one channel too dark");
        expect(0,PromptLayout.score(frame(ref,0,0,0,0,0,-1,60,0xa2a2a2,0x676767),ref),"contrast short");
        expect(0,PromptLayout.score(frame(ref,0,0,0,0,8,-1,60,0xffffff,0),ref),"separate rows");
        expect(0,PromptLayout.score(normal(ref,0,0,0,26),ref),"far badge");
        expect(0,PromptLayout.score(normal(ref,0,0,-15,0),ref),"far first group");
        expect(0,PromptLayout.score(normal(ref,41,0,0,0),ref),"excess shift");
        expect(0,PromptLayout.score(normal(ref,0,23,0,0),ref),"excess vertical");
        int[] reversed=new int[W*H];
        add(reversed,ref,0,220,0,60,0xffffff);
        add(reversed,ref,1,0,0,60,0xffffff);
        add(reversed,ref,2,-230,0,60,0xffffff);
        expect(0,PromptLayout.score(reversed,ref),"reversed");
        int[] crossed=ref.clone();
        for(int i=0;i<240;i++){int temp=crossed[i];crossed[i]=crossed[i+480];crossed[i+480]=temp;}
        expect(0,PromptLayout.score(reversed,crossed),"invalid reference");
        int[] original=normal(ref,8,-2,2,3),copy=original.clone(),model=ref.clone();
        PromptLayout.score(original,model);
        expect(1,Arrays.equals(original,copy)&&Arrays.equals(model,ref)?1:0,"read only");
    }
    public static void main(String[] args){
        int[] a=Directions.MANGO,b=Directions.YOUKU;
        valid(a);valid(b);
        expect(0,PromptLayout.score(normal(a,0,0,0,9),b),"wrong app");
        expect(0,PromptLayout.score(normal(b,0,0,0,0),a),"wrong app reverse");
        int[] empty=new int[W*H];
        expect(0,PromptLayout.score(empty,a),"black");
        expect(0,PromptLayout.score(null,a),"null pixels");
        expect(0,PromptLayout.score(empty,null),"null template");
        expect(0,PromptLayout.score(new int[W*H-1],a),"short pixels");
        expect(0,PromptLayout.score(empty,new int[719]),"short template");
        int[] bad=a.clone();bad[1]=Integer.MAX_VALUE;
        expect(0,PromptLayout.score(empty,bad),"invalid coordinate");
        int[] noise=new int[W*H];
        Random rnd=new Random(977482);
        for(int i=0;i<64;i++){
            for(int j=0;j<noise.length;j++)noise[j]=(i%2==0?rnd.nextInt():rnd.nextBoolean()?0xffffff:0);
            expect(0,PromptLayout.score(noise,a),"noise");
            expect(0,PromptLayout.score(noise,b),"noise");
        }
        System.out.println("passed="+tested);
    }
}
