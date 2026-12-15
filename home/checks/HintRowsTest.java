package tv.c3s.guide.home;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
public final class HintRowsTest {
    private static final String MG="com.hunantv.license",TX="com.ktcp.csvideo",YK="com.cibn.tv",IQ="com.gitvdemo.video";
    private static int cases;
    private static final Random random=new Random(1123);
    private static void expect(int got,int wanted){
        if(got!=wanted)throw new AssertionError("case "+cases+" expected "+wanted+" got "+got);
        cases++;
    }
    private static HintRows.Part part(String text,int x,int y){
        String normalized=Rules.normalize(text);
        return new HintRows.Part(normalized,x,x+22*normalized.length(),y,24);
    }
    private static List<HintRows.Part> row(int x,int y,String... text){
        List<HintRows.Part> l=new ArrayList<>();
        for(String s:text){
            HintRows.Part p=part(s,x,y);
            l.add(p);
            x=p.right+4;
        }
        return l;
    }
    private static int token(String pkg,List<HintRows.Part> pieces){
        return HintRows.token(pkg,pieces,1920,1080,0,12000,100,0);
    }
    public static void main(String[] args) {
        List<HintRows.Part> mg=row(1500,62,"按","返回","键","跳过","广告","8秒");
        List<HintRows.Part> tx=row(1420,55,"8S","请按下","遥控器","向右键","关闭广告");
        List<HintRows.Part> ok=row(1480,78,"请按","OK","键","关闭广告");
        for(int i=0;i<100;i++){
            Collections.shuffle(mg,random);
            Collections.shuffle(tx,random);
            Collections.shuffle(ok,random);
            expect(token(MG,mg),35);expect(token(MG,ok),34);expect(token(MG,tx),0);
            expect(token(TX,mg),0);expect(token(TX,ok),0);expect(token(TX,tx),9);
            expect(token(YK,mg),35);expect(token(IQ,mg),35);expect(token("unrelated",mg),0);
        }
        List<HintRows.Part> lower=row(20,1010,"按遥控器","右键关闭广告");
        expect(token(TX,lower),17);
        expect(HintRows.token(TX,lower,1920,1080,2,3900,100,0),0);
        expect(HintRows.token(TX,lower,1920,1080,0,15100,100,0),0);
        expect(HintRows.token(TX,lower,1920,1080,0,3900,100,2300),0);
        expect(token(MG,row(1470,60,"剧情讲解","按返回键跳过广告")),0);
        expect(token(MG,row(1470,60,"按返回键跳过广告","去登录")),0);
        expect(token(MG,row(1470,60,"按返回键关闭广告","详情页")),0);
        expect(token(MG,row(1470,60,"按返回键","关闭")),0);
        expect(token(MG,row(1470,60,"按返回键","退出播放")),0);
        expect(token(MG,row(1470,60,"广告","按返回键","关闭")),0);
        expect(token(MG,row(1470,60,"按","返回","键","跳","过","广告","8S")),0);
        expect(token(MG,row(1480,60,"按返回键","可免广告")),0);
        expect(token(MG,row(1480,60,"按确定键","跳过广告","并购买")),0);
        List<HintRows.Part> conflict=row(1450,50,"按返回键跳过广告");
        conflict.add(part("按确定键跳过广告",1460,116));
        expect(token(MG,conflict),0);
        List<HintRows.Part> split=row(1480,60,"按返回键");
        split.add(part("跳过广告",1570,110));
        expect(token(MG,split),0);
        split.set(1,part("跳过广告",1660,63));
        expect(token(MG,split),0);
        split.set(1,part("跳过广告",1490,61));
        expect(token(MG,split),0);
        split.set(1,part("跳过广告",1570,64));
        expect(token(MG,split),35);
        split.add(part("订阅",1570,64));
        expect(token(MG,split),0);
        split.add(null);expect(token(MG,split),0);
        expect(token(MG,null),0);expect(token(MG,new ArrayList<>()),0);
        expect(token(MG,Collections.nCopies(31,part("按返回键跳过广告",1450,58))),0);
        expect(token(MG,row(-60,60,"按返回键跳过广告")),0);
        expect(token(MG,row(1890,60,"按返回键跳过广告")),0);
        System.out.println("Remote command fragment checks passed: "+cases);
    }
}
