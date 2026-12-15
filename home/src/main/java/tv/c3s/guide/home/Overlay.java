package tv.c3s.guide.home;

import java.util.regex.Pattern;

/** Exact TV controls from the launch and promotion layouts. No offer text or media. */
final class Overlay {
    private Overlay(){}
    static final String MANGO="com.hunantv.license";
    static final String NOTICE="com.mgtv.tv.channel.activity.VipMessageActivity";
    static final String FLOAT="ad_float_back_tip_ext", FLOAT_START="ad_float_back_tip_text_pre",
        BACK="ad_back_tip_text", OK="press_ok_tip_text", OK_START="press_ok_tip_text_pre",
        TIMER="ad_remaind_time";
    static final String[] NOTICE_IDS={"channel_vip_imagemsg_back_tv","channel_vip_textmsg_back_tv","channel_vip_ltfree_back_tv"};
    private static final Pattern CLOCK=Pattern.compile("^(?:(?:广告)?(?:0?[1-9]|[1-9][0-9])(?:秒|[sS])?|(?:0?[1-9]|[1-9][0-9])(?:秒|[sS])?广告)$");
    private static final Pattern RETURN=Pattern.compile("^(?:请)?按(?:下)?(?:遥控器)?返回键?关闭(?:此广告|广告)?(?:[0-9]{1,2}(?:秒|[sS])?)?$");
    private static String tidy(String s){
        return Rules.normalize(s).replace("“","").replace("”","").replace("\"","")
            .replace("「","").replace("」","").replace("『","").replace("』","");
    }
    static boolean sameLine(int ly,int lh,int ry,int rh,int gap){
        int unit=Math.min(lh,rh);
        return unit>0 && Math.abs(ly-ry)<=unit/2 && gap>=-unit/4 && gap<=unit*5;
    }
    private static boolean back(String text){
        return RETURN.matcher(text).matches() || Rules.remote(MANGO,text,1,1,0)==Rules.RETURN;
    }
    static boolean timerNear(int y,int h,int ty,int th,int gap){
        int unit=Math.min(h,th);
        return unit>0 && Math.abs(y-ty)<=unit && gap>=-unit/3 && gap<=6*unit;
    }
    static int prompt(String who,boolean launcher,boolean popup,String name,String text,
                      String start,String clock){
        if(!MANGO.equals(who)||!launcher||name==null||text==null||text.length()>32)return 0;
        String t=tidy(text);
        if(popup){
            for(String id:NOTICE_IDS){
                if(id.equals(name) && back(t))return Rules.RETURN;
            }
            return 0;
        }
        if(FLOAT.equals(name) || BACK.equals(name)){
            if(back(t))return Rules.RETURN;
            if(FLOAT.equals(name) && "按".equals(tidy(start)) && back("按"+t))return Rules.RETURN;
        }
        // The centre key is drawn as an image. Require both text spans and a timer.
        if(OK.equals(name) && "按".equals(tidy(start)) && ("键跳过".equals(t)||"键跳过广告".equals(t))
            && CLOCK.matcher(tidy(clock)).matches())return Rules.CONFIRM;
        return 0;
    }
    static boolean targeted(String who,String cls,boolean launched,long age,long since){
        return launched && MANGO.equals(who) && NOTICE.equals(cls)
            && ((age>=0 && age<15000)||(since>=0 && since<3500));
    }
}
