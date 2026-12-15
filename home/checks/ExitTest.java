package tv.c3s.guide.home;

/** Java-only tests. All screens and key sequences are synthetic. */
public final class ExitTest {
    static final String TX="com.ktcp.csvideo";
    static int n;
    static void ok(boolean b,String msg){n++;if(!b)throw new AssertionError(msg);}
    static int result(String pkg,boolean modal,boolean named,String title,String yes,String no,String warning){
        ExitPolicy.Panel s=new ExitPolicy.Panel(pkg,modal,named);
        s.add(title,-1);s.add(yes,0);s.add(no,1);s.add(warning,-1);
        return s.choice();
    }
    static ExitGate open(){
        ExitGate g=new ExitGate();
        g.launch(TX,1200);
        ok(!g.listening(),"launch is not a screen");
        g.event(TX,"com.example.HomeSingleTaskActivity",true,21,1350,1351);
        ok(g.listening(),"home");
        return g;
    }
    static void down(ExitGate g){ok(g.press(2000,2000,2001,3,true),"short down");}
    static void up(ExitGate g){g.lift(2000,2100,2101,3,true);}
    static void shown(ExitGate g){g.event(TX,"android.app.AlertDialog",true,22,2120,2230);}
    public static void main(String[] args){
        String[] pkg={TX,"com.ktcp.video","com.hunantv.license","com.cibn.tv","com.youku.bluray.tv","com.gitvdemo.video","com.xiaodianshi.tv.yst","org.smarttube.stable","com.together.video","io.github.grahamzen.anime.tv"};
        String[] name={"NewTV 极光","云视听极光","芒果TV","优酷","酷喵帧享影院","奇异果TV","云视听小电视","SmartTube","人人视频","Izuko"};
        for(int k=0;k<pkg.length;k++){
            String p=pkg[k];
            for(String a:new String[]{"我要退出","退出应用","退出 APP","退出App","确定退出应用","退出"+name[k],"退出到桌面","我要退出！"}){
                for(String b:new String[]{"取消","再看看","再逛逛","留下来","不退出","继续浏览","继续观看","我再看看","暂不退出"}){
                    boolean unclear=a.startsWith("我要退出")&&!a.endsWith("用")&&b.equals("继续观看");
                    if(unclear){
                        ok(result(p,true,false,"",a,b,"")<0,"ambiguous watch");
                        ok(result(p,true,false,"确定退出应用吗？",b,a,"")==1,"clarified");
                    }else{
                        ok(result(p,true,false,"",a,b,"")==0,p+a+b);
                        ok(result(p,true,false,"",b,a,"")==1,"reversed "+p);
                    }
                }
            }
            for(String label:new String[]{"退出","确定退出","确认退出","确认","确定","是","直接退出"}){
                ok(result(p,true,false,"您确定要退出「"+name[k]+"」吗？",label,"取消","")==0,p+label);
                ok(result(p,true,false,"是否退出当前应用？",label,"取消","")==0,"app question");
                ok(result(p,true,false,"",label,"取消","")<0,"unscoped "+label);
            }
            ok(result(p,true,false,"亲，真的要退出吗？","退出","再逛逛","")==0,"question");
            ok(result(p,false,false,"确定退出吗","退出","再逛逛","")<0,"no modal");
            ok(result(p,true,false,"确定退出吗","确定","取消","")<0,"generic yes");
            ok(result(p,true,false,"退出游戏吗","我要退出","再看看","")<0,"game");
            ok(result(p,true,false,"","我要退出","继续支付","")<0,"not a stay button");
            ok(result(p,true,false,"是否退出应用？","退出","退出","")<0,"two positive choices");
            for(String critical:new String[]{
                "退出播放","再按一次退出播放","再按一次【返回键】退出全屏","再次点击返回退出应用","退出全屏","退出视频","退出本集","退出投屏","退出直播间","退出并删除账号","切换账号","退出登录","退出登陆","登出","注销","是否结束播放","放弃支付","确认订单","账户登录","重新登录","是否离开儿童模式","退出青少年模式","家长验证","打开少儿模式","不同意并退出应用","用户协议","会员付费","取消订阅","安全验证","权限授权","绑定手机","下载未完成","退出会影响缓存","退出并关闭电视","退出安装","退出下载","保存更改","放弃编辑","应用更新","退出后将会丢失进度","清空所有历史记录","需要密码","确认解绑此设备","退出播放页面","退出别的软件","退出并清理垃圾","confirm logout","stop playback","Sign out","Cancel purchase","Exit fullscreen","unsaved data","exit player","sign in","end casting","reset password","是否删除","APP 升级","开通 VIP","确认退款","退出设置","游戏时间限制","试看到期","未完成的任务","按返回键退出","退出全屏播放","影响下载进度","是否取消投屏","退出小程序","退出视频详情页"}){
                ok(result(p,true,true,critical,"我要退出","取消","")<0,"unsafe title "+critical);
                ok(result(p,true,true,"确认退出应用吗？","直接退出","再看看",critical)<0,"unsafe context "+critical);
                ok(result(p,true,true,"确认退出应用吗？",critical,"取消","")<0,"unsafe button "+critical);
            }
        }
        ok(result(TX,true,false,"是否退出芒果TV？","确定退出","取消","")<0,"different brand");
        for(String p:new String[]{"com.android.tv.settings","com.android.settings","com.ktcp.video.more","com.dangbeimarket","com.quark.yun.tv","com.baidu.netdisk.tv","com.netease.cloudmusic.tv","android",""}){
            ok(result(p,true,true,"确定退出应用？","我要退出","再看看","")<0,"other package");
        }
        ExitPolicy.Panel test=new ExitPolicy.Panel(TX,true,true);
        test.add("我要退出",2);test.add("取消",2);
        ok(test.choice()<0,"same parent");
        test=new ExitPolicy.Panel(TX,true,true);
        test.add("我要退出",2);test.add("取消",3);test.add("退出应用",1);
        ok(test.choice()<0,"two different targets");
        test=new ExitPolicy.Panel(TX,true,true);
        test.add("我要退出",2);test.add("取消",3);test.add("再逛逛",1);
        ok(test.choice()<0,"two different alternatives");
        for(String p:new String[]{"app.PlayerActivity","AccountLoginDialog","app.VipDialog","id/btn_pay","EditText","app.AccountCenterActivity","Android.Settings","ParentAlControlDialog"}){
            ok(ExitPolicy.unsafeId(p),"activity "+p);
        }
        ExitGate g=open();shown(g);ok(g.issue(2231)==null,"no BACK");
        g=open();down(g);up(g);ok(g.issue(2231)==null,"no event");
        shown(g);ExitGate.Request r=g.issue(2231);
        ok(r!=null && r.window==22 && r.dialog && g.valid(r,2331),"dialog");
        ok(!g.valid(r,3251),"expired");
        ok(g.issue(2232)==null,"no replay");
        g.release();ok(!g.valid(r,2330),"input abort");
        g=open();down(g);g.event(TX,"android.app.Dialog",true,22,2010,2090);
        ok(g.issue(2090)==null,"down only");up(g);r=g.issue(2110);
        ok(g.valid(r,2110),"dialog before up");
        g.finish(r);ok(!g.valid(r,2120),"completion");
        g=open();down(g);up(g);g.event(TX,"android.widget.FrameLayout",false,21,2130,2210);
        r=g.issue(2230);ok(g.valid(r,2231)&&!r.dialog,"in-place panel");
        g.event(TX,"com.example.PlayerActivity",true,31,2250,2380);
        ok(!g.valid(r,2381)&&!g.listening(),"player");
        for(String cls:new String[]{"PaymentActivity","AccountActivity","com.example.PlayerActivity","android.app.SettingsActivity","com.example.DownloadActivity","LoginActivity","KidModeActivity","CheckoutActivity","DetailActivity","OtherActivity"}){
            g=open();down(g);up(g);shown(g);r=g.issue(2231);
            g.event(TX,cls,true,27,2240,2310);
            ok(!g.valid(r,2310) && !g.listening(),"new screen "+cls);
        }
        for(int i=0;i<16;i++){
            g=open();
            if(i==0)g.press(2000,2000,2001,-1,true);
            else if(i==1)g.press(2000,2000,2001,0,true);
            else if(i==2)g.press(2000,2000,2300,1,true);
            else if(i==3)g.press(2000,2000,2001,3,false);
            else down(g);
            if(i==4)g.lift(2000,2730,2735,3,true);
            else if(i==5)g.lift(2000,2100,2102,4,true);
            else if(i==6)g.lift(2000,2100,2102,3,false);
            else if(i==7)g.lift(2010,2100,2102,3,true);
            else up(g);
            if(i==8)g.release();
            if(i==9)g.clear();
            if(i==10)g.launch(TX,2104);
            if(i==11)g.press(2110,2110,2111,3,false);
            if(i==12)g.event(TX,"LoginActivity",true,22,2110,2112);
            if(i==13)g.event("com.hunantv.license","android.app.Dialog",true,32,2110,2112);
            if(i==14)g.event(TX,"android.app.Dialog",true,-1,2110,2112);
            if(i==15)g.event(TX,"android.app.Dialog",true,66,1800,2112);
            shown(g);ok(g.issue(2232)==null,"reject seq "+i);
        }
        g=open();down(g);up(g);
        g.event(TX,"android.widget.FrameLayout",false,21,2110,2160);
        ExitGate.Request old=g.issue(2161);
        shown(g);r=g.issue(2231);
        ok(!g.valid(old,2240) && g.valid(r,2240) && r.window==22,"late dialog replaces page");
        g.finish(old);ok(g.valid(r,2245),"stale callback");
        g.event(TX,"android.app.AlertDialog",true,23,2250,2300);
        ok(!g.valid(r,2310),"new dialog cancels previous");
        System.out.println("Exit checks passed: "+n);
    }
}
