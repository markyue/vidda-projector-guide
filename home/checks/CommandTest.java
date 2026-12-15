package tv.c3s.guide.home;
public final class CommandTest {
    private static int cases;
    static void expect(boolean ok){if(!ok)throw new AssertionError("case "+cases);cases++;}
    public static void main(String[] args) {
        String[] packages={"com.ktcp.csvideo","com.ktcp.video","com.hunantv.license","com.cibn.tv","com.youku.bluray.tv","com.gitvdemo.video","com.xiaodianshi.tv.yst","com.android.settings","org.example.unrelated","",null};
        int[] keys={1,1,2,3,3,3,0,0,0,0,0};
        String[][] valid={{},{"按遥控器右键关闭广告","按 > 键，关闭该广告","请按右键跳过广告 9秒"},{"按确定跳过广告","按 OK 键关闭广告 5 秒","请按遥控器确认键跳过此广告","按下ok键关闭该广告"},{"按返回键关闭广告 9 秒","按下返回键跳过广告","请按遥控器返回即可关闭本次广告","8s 返回键关闭广告"}};
        String[] bad={"跳过","广告","剩余 5 秒","广告后返回","确认会员","右键快进","按确定跳过登录","关闭广告","按返回键退出播放","按确定键进入广告","按返回免费试用关闭广告","按右键购买免广告","请按确认键关闭广告￥20","按确定跳过会员广告","按确定跳过广告去支付","按返回跳过广告并订购","按返回键关闭广告详情页","确定可立即领取优惠","，","",null};
        for(int i=0;i<packages.length;i++){
            String p=packages[i];
            for(int j=1;j<4;j++)for(String line:valid[j]){
                String s=Rules.normalize(line);
                boolean enabled=j==keys[i] || (j==3 && "com.hunantv.license".equals(p));
                expect(Rules.supports(p,j)==enabled);
                expect(Rules.remote(p,s,3250,100,0)==(enabled?j:0));
                expect(Rules.remote(p,s,3200,900,1900)==0);
                expect(Rules.remote(p,s,18000,2000,0)==0);
                expect(Rules.remote(p,s,3500,4000,0)==0);
            }
            for(String s:bad)expect(Rules.remote(p,Rules.normalize(s),3000,800,0)==0);
        }
        for(String pkg:packages){
            expect(!Rules.supports(pkg,0) && !Rules.supports(pkg,-1) && !Rules.supports(pkg,4));
            for(String badLine:new String[]{"按返回键退出","按返回键关闭","按返回键跳过","广告","按返回关闭广告会员",
                    "点击确认","按返回键去广告","按返回键跳过广告并登录","按右键关闭广告后购买","按返回键跳过广告领取权益",
                    "按返回键跳过广告详情","广告倒计时后按返回键关闭广告","按右键关闭广告 7秒后","先按确定键跳过广告",
                    "剧情讲解：按右键跳过广告","按返回键跳过广告和按确定键关闭广告","右键关闭广告？","按确定键登录免广告"})
                expect(Rules.remote(pkg,Rules.normalize(badLine),4300,1000,0)==0);
        }
        String mg="com.hunantv.license",tx="com.ktcp.csvideo";
        expect(Rules.remoteType(mg)==Rules.CONFIRM);
        for(String line:new String[]{"按返回键跳过广告","请按下遥控器返回键即可关闭广告","按一下遥控器上的返回键跳过广告","7S 按返回键关闭本次广告"}){
            String s=Rules.normalize(line);
            expect(Rules.remote(mg,s,15999,1000,13399)==Rules.RETURN);
            expect(Rules.remote(mg,s,16000,1000,13399)==0);
            expect(Rules.remote(mg,s,15999,1000,13400)==0);
            expect(Rules.remote(tx,s,3200,1000,0)==0);
        }
        for(String line:new String[]{"9S 按右键关闭广告","请按下遥控器上的右键跳过广告","按遥控器【向右键】即可关闭广告","按遥控器的右键关闭广告 8S","按右键跳过广告 7\u202f秒"}){
            String s=Rules.normalize(line);
            expect(Rules.remote(tx,s,3200,1000,0)==Rules.RIGHT);
            expect(Rules.remote(mg,s,3200,1000,0)==0);
        }
        Repeat r=new Repeat();
        expect(!r.confirm(3,4*8+Rules.CONFIRM,500));
        expect(!r.confirm(3,4*8+Rules.RETURN,900));
        expect(r.confirm(3,4*8+Rules.RETURN,1295));
        r.clear();
        expect(!r.confirm(3,2,0));expect(!r.confirm(3,2,294));expect(r.confirm(3,2,295));
        expect(!r.confirm(3,2,600));expect(!r.confirm(4,2,1200));expect(!r.confirm(4,1,1800));
        expect(!r.confirm(4,1,3500));expect(r.confirm(4,1,5199));
        expect(!r.confirm(5,4,6000));r.clear();expect(!r.confirm(5,4,6500));
        expect(!r.confirm(5,0,6900));expect(!r.confirm(5,4,7200));
        expect(!r.confirm(-1,4,7600));expect(!r.confirm(5,4,8000));
        System.out.println("Command and repeat checks passed: "+cases);
    }
}
