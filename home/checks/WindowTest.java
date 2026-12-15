package tv.c3s.guide.home;

public final class WindowTest {
    static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("window case "+count);count++;}
    static int prompt(boolean pop,String id,String text,String start,String clock){
        return Overlay.prompt(Overlay.MANGO,true,pop,id,text,start,clock);
    }
    static void overlays(){
        for(String id:Overlay.NOTICE_IDS){
            for(String s:new String[]{"按返回键关闭","按“返回”键关闭","请按遥控器返回键关闭广告","按 返回 关闭此广告 2秒","按返回键跳过广告"}){
                check(prompt(true,id,s,null,null)==Rules.RETURN);
                check(prompt(false,id,s,null,null)==0);
                check(Overlay.prompt("com.ktcp.video",true,true,id,s,null,null)==0);
                check(Overlay.prompt(Overlay.MANGO,false,true,id,s,null,null)==0);
            }
            for(String s:new String[]{"返回","返回上一页","关闭","广告","返回首页","按返回键退出播放","按返回键关闭广告并领取",
                "访问会员","按确定关闭广告","登录","免费试用","按右键购买","按返回键关闭支付","按返回键关闭窗口",null})
                check(prompt(true,id,s,null,null)==0);
        }
        check(prompt(true,Overlay.BACK,"按返回键关闭",null,null)==0);
        check(prompt(false,Overlay.BACK,"按返回键关闭",null,null)==Rules.RETURN);
        check(prompt(false,Overlay.FLOAT,"返回键关闭","按",null)==Rules.RETURN);
        check(prompt(false,Overlay.FLOAT,"返回键关闭",null,null)==0);
        check(prompt(false,Overlay.FLOAT,"返回键购买","按",null)==0);
        check(prompt(false,Overlay.FLOAT,"确认跳过广告","按",null)==0);
        check(prompt(false,"unrelated","按返回键关闭",null,null)==0);
        for(String ok:new String[]{"键跳过","键跳过广告"}){
            for(String duration:new String[]{"1","03s","广告 6秒","99 S","8秒广告"}){
                check(prompt(false,Overlay.OK,ok,"按",duration)==Rules.CONFIRM);
                check(prompt(true,Overlay.OK,ok,"按",duration)==0);
                check(prompt(false,Overlay.OK,ok,null,duration)==0);
                check(prompt(false,Overlay.OK,ok,"付费",duration)==0);
            }
            for(String bad:new String[]{"0","00秒","100秒","0S","广告00广告","广告3广告","立即开通","取消","限时","五","1:00","",null})
                check(prompt(false,Overlay.OK,ok,"按",bad)==0);
        }
        check(prompt(false,Overlay.OK,"键跳过并购买","按","2")==0);
        check(Overlay.sameLine(10,10,14,12,50));
        check(!Overlay.sameLine(10,10,14,12,51));
        check(!Overlay.sameLine(10,10,16,12,0));
        check(!Overlay.sameLine(10,10,10,12,-3));
        check(Overlay.timerNear(17,10,24,10,12));
        check(!Overlay.timerNear(17,10,24,10,65));
        check(!Overlay.timerNear(17,10,55,10,5));
        check(Overlay.targeted(Overlay.MANGO,Overlay.NOTICE,true,14999,-1));
        check(!Overlay.targeted(Overlay.MANGO,Overlay.NOTICE,true,15000,-1));
        check(Overlay.targeted(Overlay.MANGO,Overlay.NOTICE,true,-1,3499));
        check(!Overlay.targeted(Overlay.MANGO,Overlay.NOTICE,true,-1,3500));
        check(!Overlay.targeted(Overlay.MANGO,Overlay.NOTICE,false,250,250));
        check(!Overlay.targeted(Overlay.MANGO,"player",true,250,250));
        check(!Overlay.targeted(null,Overlay.NOTICE,true,250,250));
        Repeat r=new Repeat();
        check(!r.confirm(3,34,1000));
        check(!r.confirm(3,98,1400));
        check(!r.confirm(4,98,1800));
        check(!r.confirm(4,99,2200));
        check(r.confirm(4,99,2600));
    }
    static void box(PromptFrame f,int x,int y,int w,int h){
        check(f!=null && f.x==x && f.y==y && f.width==w && f.height==h);
        for(int area=1;area<=3;area++){
            check(f.left(area)>=x && f.top(area)>=y);
            check(f.right(area)<=x+w && f.bottom(area)<=y+h);
            check(f.right(area)>f.left(area) && f.bottom(area)>f.top(area));
        }
    }
    static void geometry(){
        check(PromptFrame.map(0,0,0,0,0,0,0,0)==null);
        for(int[] bad:new int[][]{{479,270},{1000,200},{1080,1920},{4097,2304},{2048,240},{-1,500}}){
            check(!PromptFrame.valid(bad[0],bad[1]));
        }
        for(int w:new int[]{480,640,720,960,1280,1600,1920,2048,2560,3840,4096}){
            int h=w*9/16;
            PromptFrame f=PromptFrame.map(w,h,0,0,w,h,w,h);
            box(f,0,0,w,h);
            check(f.same(f) && !f.same(null));
            if(w>1920)continue;
            int x=(1920-w)/3,y=(1080-h)/3;
            PromptFrame a=PromptFrame.map(1920,1080,x,y,w,h,1920,1080);
            box(a,x,y,w,h);check(a.partial(1920,1080)==(w!=1920));
            box(PromptFrame.map(3840,2160,x,y,w,h,1920,1080),2*x,2*y,w*2,h*2);
            box(PromptFrame.map(w,h,x,y,w,h,1920,1080),0,0,w,h);
        }
        box(PromptFrame.map(1920,1080,-1,8,800,450,1920,1080),0,0,1920,1080);
        box(PromptFrame.map(1920,1080,200,200,1800,990,1920,1080),0,0,1920,1080);
        // Crop nested in a dialog. The window buffer may already be cropped.
        box(PromptFrame.locate(1280,720,1920,1080,200,100,1280,720,300,200,960,540),100,100,960,540);
        box(PromptFrame.locate(2560,1440,1920,1080,200,100,1280,720,300,200,960,540),200,200,1920,1080);
        box(PromptFrame.locate(1920,1080,1920,1080,200,100,1280,720,300,200,960,540),300,200,960,540);
        box(PromptFrame.locate(1920,1080,1920,1080,200,100,1280,720,100,200,960,540),200,100,1280,720);
        for(int w=480;w<=4096;w+=59)for(int h=240;h<=2304;h+=57){
            if(PromptFrame.valid(w,h))box(PromptFrame.map(w,h,0,0,w,h,w,h),0,0,w,h);
        }
    }
    public static void main(String[] args){
        overlays();geometry();System.out.println("Window and overlay checks "+count);
    }
}
