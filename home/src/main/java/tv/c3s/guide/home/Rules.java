package tv.c3s.guide.home;
import java.util.regex.Pattern;

final class Rules {
    static boolean accepts(String pkg) {
        return "com.ktcp.video".equals(pkg) || "com.ktcp.csvideo".equals(pkg);
    }
    private static final Pattern EXPLICIT=Pattern.compile(
        "^(?:[0-9]{1,2}(?:秒|s)?)?(?:点击|立即|直接|免费)?(?:关闭|跳过)(?:此|该|本次)?广告(?:[0-9]{1,2}(?:秒|s)?)?$"
    );
    private static final Pattern SHORT=Pattern.compile("^(?:[0-9]{1,2}(?:秒|s)?)?跳过(?:[0-9]{1,2}(?:秒|s)?)?$");
    static boolean clickable(String pkg,String text,boolean adContext){
        if(!Targets.accepts(pkg)||text==null||text.length()>24)return false;
        return EXPLICIT.matcher(text).matches() || (adContext&&SHORT.matcher(text).matches());
    }
    // Accept one whole instruction. A timer is optional but never an instruction.
    private static final String TIMER="(?:[0-9]{1,2}(?:秒|[sS])?)?";
    private static final String KEY_START="^"+TIMER+"(?:请?按(?:下|一下)?)?(?:遥控器(?:上的|上|的)?)?";
    private static final String KEY_END="(?:键)?(?:即可|可)?(?:关闭|跳过)(?:此|该|本次)?广告"+TIMER+"$";
    private static final Pattern MATCH=Pattern.compile(KEY_START+
        "(?:方向)?(?:向右|右方向键|方向键右|右|[→▶▷❯＞>])"+KEY_END);
    private static final Pattern CENTER=Pattern.compile(KEY_START+"(?:确认|确定|[oO][kK])"+KEY_END);
    private static final Pattern BACK=Pattern.compile(KEY_START+"返回"+KEY_END);
    private static final Pattern SPACES=Pattern.compile("[\\s\\u3000，,。:：!！·()（）【】\\[\\]\\u00a0\\u2009\\u202f\\u200b]+");
    static final int RIGHT=1, CONFIRM=2, RETURN=3;
    // Default for the original visual templates only. Never substitute that
    // key for a different instruction shown by a client.
    static int remoteType(String pkg){
        if(accepts(pkg))return RIGHT;
        if("com.hunantv.license".equals(pkg))return CONFIRM;
        if("com.cibn.tv".equals(pkg)||"com.youku.bluray.tv".equals(pkg)||
           "com.gitvdemo.video".equals(pkg))return RETURN;
        return 0;
    }
    static boolean supports(String pkg,int instruction){
        return instruction>0 && (instruction==remoteType(pkg) ||
            (instruction==RETURN && "com.hunantv.license".equals(pkg)));
    }
    static int remote(String pkg,String hint,long now,long start,long last){
        if(hint==null || hint.length()>36 || !hint.contains("广告") || start<=0 ||
            now<start || now-start>=15000 || (last!=0 && now-last<2600))return 0;
        int type=remoteType(pkg);
        if(type==RIGHT && prompt(hint))return RIGHT;
        if(type==CONFIRM && CENTER.matcher(hint).matches())return CONFIRM;
        if(supports(pkg,RETURN) && BACK.matcher(hint).matches())return RETURN;
        return 0;
    }
    static String normalize(CharSequence s) {
        if(s==null || s.length()>48)return "";
        return SPACES.matcher(s).replaceAll("");
    }
    static boolean prompt(String s) { return s!=null && s.length()<=36 && MATCH.matcher(s).matches(); }
    static boolean actionable(String pkg,String hint,long now,long windowStart,long lastPress) {
        return accepts(pkg) && windowStart>0 && now>=windowStart && now-windowStart<15300
            && (lastPress==0 || now-lastPress>=2600) && prompt(hint);
    }
    // A specific startup promotion immediately following a matched skip. Never
    // send back to a player, login, purchase or manually opened membership page.
    static boolean promo(String pkg,String cls,long now,long matched){
        return matched>0 && now>=matched && now-matched<3500 &&
               "com.hunantv.license".equals(pkg) &&
               "com.mgtv.tv.channel.activity.VipMessageActivity".equals(cls);
    }
}
