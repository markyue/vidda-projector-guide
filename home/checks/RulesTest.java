package tv.c3s.guide.home;
public final class RulesTest {
    public static void main(String[] a) {
        int n=0;
        for(String s:new String[]{"按右键 关闭广告 10秒","按 > 键，关闭该广告","按【右键】关闭广告","遥控器右键关闭广告","按方向键右关闭广告", "请按遥控器右键跳过广告", "按右键可关闭此广告"}) {
            if(!Rules.actionable("com.ktcp.video",Rules.normalize(s),15500,1000,0)) throw new AssertionError(s);n++;
        }
        for(String s:new String[]{"确认购买","按右键快进","右键关闭","跳过广告","按键，关闭该广告","关闭广告","按右键打开广告", "继续播放", "右键查看广告", "右键关闭广告购买", "广告 15", "按确定按钮跳过广告","剧情讲解：按右键关闭广告","立即登录","右键关闭会员提示","按返回键关闭广告",""}) {
            if(Rules.actionable("com.ktcp.video",Rules.normalize(s),15500,1000,0)) throw new AssertionError(s);n++;
        }
        if(Rules.actionable("other","按右键关闭广告",15000,1,0) ||
           Rules.actionable("com.ktcp.csvideo","按右键关闭广告",16300,1000,0) ||
           Rules.actionable("com.ktcp.video","按右键关闭广告",15000,1,14900) ||
           !Rules.actionable("com.ktcp.csvideo","按右键关闭广告",15000,1,0)) throw new AssertionError();
        for(String who:Targets.PRIMARY){
            for(String sample:new String[]{"跳过广告","关闭该广告","跳过 3 秒","5s 跳过"}){
                if(!Rules.clickable(who,Rules.normalize(sample),true))throw new AssertionError(sample);n++;
            }
            for(String sample:new String[]{"去广告","跳过片头","跳过会员广告","开通会员跳过广告","跳过","点击购买","充值免广告","按确认键进入","按返回键退出","广告投放","观看广告","关闭弹窗","同意并继续","跳过登录","跳过引导","免费试用","确定"}){
                if(Rules.clickable(who,Rules.normalize(sample),false))throw new AssertionError(sample);n++;
            }
        }
        if(Rules.clickable("com.android.tv.settings","跳过广告",true) || Targets.visual("com.baidu.netdisk.tv")!=0)throw new AssertionError("scope");n+=2;
        String mg="com.hunantv.license", close="com.mgtv.tv.channel.activity.VipMessageActivity";
        if(!Rules.promo(mg,close,2700,900) || Rules.promo(mg,close,900,0) ||
            Rules.promo(mg,close,4400,900) || Rules.promo(mg,close,899,900) ||
            Rules.promo("com.ktcp.csvideo",close,900,400) || Rules.promo(mg,"VipMessageActivity",900,400) ||
            Rules.promo(mg,"com.mgtv.tv.channel.activity.PurchaseActivity",900,400) ||
            Targets.accepts("org.example.unrelated") || Targets.accepts("org.smarttube.stable"))throw new AssertionError("scope2");
        n+=9;
        System.out.println("Rules passed: "+(n+4));
    }
}
