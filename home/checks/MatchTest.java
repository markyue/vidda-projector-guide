package tv.c3s.guide.home;

import java.util.Random;

public final class MatchTest {
    private static int cases;
    private static int[] hint(int kind,int mask,int dx,int dy,int badge){
        int[] p=new int[430*120];
        int[] ref=kind==2?Directions.MANGO:Directions.YOUKU;
        for(int i=0;i<ref.length;i+=4){
            int part=i/240;
            if((mask&(1<<part))!=0)
                p[(ref[i+1]+dy)*430+ref[i]+dx+(part==2?badge:0)]=0xffffffff;
        }
        return p;
    }
    private static void check(int[] p,int kind,boolean expected) {
        int score=Match.instruction(p,kind);
        if((score>=84)!=expected)throw new AssertionError("case "+cases+" score "+score);
        cases++;
    }
    public static void main(String[] args) {
        for(int k:new int[]{2,3}){
            for(int offset:new int[]{0,9}){
                for(int dx:new int[]{-8,0,8})for(int dy:new int[]{-6,0,6}){
                    int[] p=hint(k,7,dx,dy,offset);
                    check(p,k,true);
                    check(p,k==2?3:2,false);
                }
                for(int mask=0;mask<7;mask++)check(hint(k,mask,0,0,offset),k,false);
            }
            check(hint(k,7,0,0,21),k,false);
            check(hint(k,7,0,0,-25),k,false);
            check(hint(k,7,0,0,0),1,false);
            check(null,k,false);
            check(new int[431*120],k,false);
            int[] flat=new int[430*120];
            java.util.Arrays.fill(flat,0xffffffff);check(flat,k,false);
            Random r=new Random(244);
            for(int sample=0;sample<96;sample++){
                for(int j=0;j<flat.length;j++)flat[j]=r.nextBoolean()?0xffffffff:0xff151515;
                check(flat,k,false);
            }
        }
        System.out.println("Hint layout tests passed: "+cases);
    }
}
