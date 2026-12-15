package tv.c3s.guide.home;

import java.util.Arrays;

// Independent fixture data from the installed TV clients' layout and string tables.
// Do not reuse implementation constants when checking allowlist boundaries.
public final class ExitPairTest {
    static final String IQ="com.gitvdemo.video", MG="com.hunantv.license";
    static final String[][] rows={
        {IQ,"epg_exit_app_layout_content","epg_exit_app_exit","退出不看了","epg_exit_app_cancel","再看一会儿"},
        {IQ,"epg_exit_app_layout_content","epg_exit_app_exit","立刻退出","epg_exit_app_cancel","再看一会儿"},
        {MG,"channel_dialog_exit_area","channel_dialog_exit_recommend_exit_stv","狠心退出","channel_dialog_exit_recommend_watch_more_stv","再看一会"}
    };
    static String[] sample(int i,boolean reverse){
        String[] r=rows[i].clone();
        for(int k=1;k<6;k+=1)if(k==1||k==2||k==4)r[k]=r[0]+":id/"+r[k];
        if(reverse){String id=r[2],txt=r[3];r[2]=r[4];r[3]=r[5];r[4]=id;r[5]=txt;}
        return r;
    }
    static int checks;
    static void check(String[] row,int expected){
        int result=ExitPair.pick(row[0],row[1],row[2],row[3],row[4],row[5]);
        checks++;
        if(result!=expected)throw new AssertionError(Arrays.toString(row)+" expected "+expected+" got "+result);
    }
    public static void main(String[] args){
        String[] distractors={null,"","com.gitvdemo.video:layout/epg_exit_app_layout_content",
            IQ+":id/albumdetail_exit_app_exit",IQ+":id/epg_exit_auto_boot_switch",IQ+":id/player_exit_btn_text",
            MG+":id/channel_dialog_exit_auto_start_open_view",MG+":id/channel_dialog_exit_auto_start_close_view",
            MG+":id/dlna_dialog_exit_recommend_exit_stv","付款","退出播放","退出登录","开机自启动","开启","退出应用",
            "退出不看了\u200b","继续观看","再看一会儿\u202e","确认","删除","再看一会 ","取消","退出儿童模式",
            "支付","强制退出","ｃｏｍ","确认现在退出吗？","x".repeat(100_000)};
        for(String p:new String[]{null,"",IQ+".test",MG+"x","com.android.settings"}){
            if(ExitPair.area(p)!=null)throw new AssertionError("unknown package");
        }
        for(int i=0;i<rows.length;i++)for(int side=0;side<2;side++){
            String[] good=sample(i,side==1);
            if(!good[1].equals(ExitPair.area(good[0])))throw new AssertionError("wrong panel");
            check(good,side);
            for(int j=0;j<6;j++){
                String[] bad=good.clone();
                for(String x:distractors){bad[j]=x;check(bad,-1);}
                for(int k=0;k<good[j].length();k++){
                    bad[j]=good[j].substring(0,k)+"!"+good[j].substring(k+1);check(bad,-1);
                }
                bad[j]=good[j]+"x";check(bad,-1);bad[j]="x"+good[j];check(bad,-1);
                bad[j]=new String(good[j]);check(bad,side);
            }
            String[] other=sample(i==2?0:2,side==1);
            for(int mask=1;mask<63;mask++){
                String[] mix=good.clone();
                for(int j=0;j<6;j++)if((mask&(1<<j))!=0)mix[j]=other[j];
                check(mix,-1);
            }
            for(int j=2;j<6;j++)for(int k=2;k<6;k++)if(j!=k){
                String[] bad=good.clone();bad[j]=bad[k];check(bad,-1);
            }
        }
        System.out.println("Exit pair tests passed "+checks);
    }
}
