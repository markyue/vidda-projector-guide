package tv.c3s.guide.home;

import java.util.Locale;
import java.util.regex.Pattern;

/** Classifies a bounded, visible confirmation panel. No state survives a check. */
final class ExitPolicy {
    private ExitPolicy(){}
    static final int OTHER=0, LEAVE=1, EXPLICIT=2, YES=3, STAY=4, BROWSE=5, QUESTION=6, APP_QUESTION=7, BLOCK=8;
    private static final String[][] APPS={
        {"com.ktcp.video","腾讯视频","云视听极光","极光电视","极光","newtv极光"},
        {"com.ktcp.csvideo","腾讯视频","newtv极光","云视听极光","极光","极光tv"},
        {"com.gitvdemo.video","爱奇艺","银河奇异果","奇异果tv","奇异果","iqiyi"},
        {"com.hunantv.license","芒果","芒果tv","芒果电视"},
        {"com.cibn.tv","优酷","酷喵","优酷视频","酷喵影视","优酷tv"},
        {"com.youku.bluray.tv","优酷","酷喵","酷喵帧享影院","优酷视频"},
        {"com.xiaodianshi.tv.yst","哔哩哔哩","云视听小电视","小电视","bilibili","b站"},
        {"com.together.video","人人视频","人人影视"},
        {"io.github.grahamzen.anime.tv","izuko"},
        {"org.smarttube.stable","smarttube","smarttubenext"},
    };
    private static final Pattern SPACE=Pattern.compile("[\\s\\p{Z}，,。.!！?？~～、：:「」“”【】]+");
    private static final Pattern UNSAFE=Pattern.compile(
        "退出播放|播放中|退出视频|结束播放|继续播放|停止播放|暂停播放|当前播放|播放器|正在播放|当前视频|正片|退出直播|全屏|小窗|投屏|投射|断开|追剧|剧集|清晰度|倍速|弹幕|观看历史|记录|片尾|试看|播放进度|下载|缓存|离线|安装|更新|升级|清理|释放|保存|修改|放弃|删除|清空|移除|丢失|编辑|重置|恢复出厂|重启|关机|关闭电视|"
        +"登录|登陆|登出|注销|账号|帐号|账户|帐户|绑定|解绑|设备管理|切换用户|身份|验证|密码|安全|用户协议|隐私|同意|允许|授权|权限|条款|注册|拒绝|二维码|扫码|订阅|续费|付费|支付|购买|结算|退款|退订|充值|交易|订单|开通|会员|优惠|领取|vip|儿童|青少年|少儿|家长|学生模式|长辈模式|模式|时间管理|守护|限制|解锁|锁定|游戏|会议|小程序|直播间|正在进行|未完成|影响|将会|确认关闭|再按|再次按|再次点击|长按|按返回|不要退出|请勿退出|"
        +"logout|logoff|signin|signout|account|password|parental|child|purchase|pay(?:ment)?|billing|subscribe|subscription|delete|data|lose|discard|download|recording|fullscreen|playback|player|stopping|stopwatching|save|privac|consent|cancelorder|casting|streaming|update|changemode");
    private static final Pattern UNSAFE_ID=Pattern.compile(
        "login|logout|sign_?out|sign_?in|passport|password|pinentry|pay(?:ment)?|cashier|billing|purchase|orderdialog|vipdialog|usercenter|account|delete|removeaccount|clearhistory|subscription|agreement|consent|privacy|permission|edittext|verify|binddialog|settings|configactivity|install|storage|download|savechanges|updateactivity|upgrade|kids?|children|teenager|parental|youth|minorprotect|unlock|castdialog|airplay|dlna|albumdetail_exit|external_exit|fullscreen|player|playactivity|videoactivity|playvideo|liveactivity|playdetail|playback|advert|splash|welcome|adactivity|addialog|shortcut|searchactivity|checkout");
    private static final Pattern DIALOG=Pattern.compile("dialog|popup|exitactivity|exitpage|exitwindow|exitpanel|exitlayout|quitactivity|quitpage|quitwindow|quitpanel");
    private static final Pattern EXIT_SURFACE=Pattern.compile("exit|quit|leaveapp|leave_app");
    private static final Pattern Q=Pattern.compile("(?:(?:亲|您|你|亲爱的用户|温馨提示|提示|请问|提示您)){0,2}(?:是否|确定|确认|真的|真|是否确定|是否确认|是否真的|确定真的|真的确定|现在|是否现在|确认现在|确定现在)?(?:要|想要|想|需要)?(?:立即|现在|直接)?(?:退出|离开)(.*?)(?:么|吗|嘛|呢|吧|啦|了)?$");
    static boolean supports(String pkg){
        if(GuardRule.kind(pkg)>0)return true;
        for(String[] a:APPS)if(a[0].equals(pkg))return true;
        return false;
    }
    static String normal(CharSequence text){
        if(text==null)return "";
        if(text.length()>130)return "#overflow";
        return SPACE.matcher(text.toString().toLowerCase(Locale.ROOT)).replaceAll("");
    }
    static boolean unsafeId(String id){
        if(id==null)return false;
        int colon=id.lastIndexOf('/');
        return UNSAFE_ID.matcher(id.substring(colon+1).toLowerCase(Locale.ROOT)).find();
    }
    static boolean dialog(String cls){
        return cls!=null && DIALOG.matcher(cls.toLowerCase(Locale.ROOT)).find();
    }
    static boolean exitSurface(String id){
        return id!=null && EXIT_SURFACE.matcher(id.substring(id.lastIndexOf('/')+1).toLowerCase(Locale.ROOT)).find();
    }
    private static boolean app(String pkg,String noun){
        switch(noun){
        case "应用": case "当前应用": case "本应用": case "该应用": case "程序": case "当前程序":
        case "app": case "本app": case "该app": case "客户端": case "软件": case "本软件": case "应用程序": case "此应用":
            return true;
        default:
            for(String[] row:APPS)if(row[0].equals(pkg)){
                for(int i=1;i<row.length;i++)
                    if(noun.equals(row[i]) || noun.equals(row[i]+"app") || noun.equals(row[i]+"客户端"))return true;
                break;
            }
            return false;
        }
    }
    static int label(String pkg,String s){
        if(s.isEmpty())return OTHER;
        if(s.equals("#overflow") || UNSAFE.matcher(s).find())return BLOCK;
        switch(s){
        case "确定":case "确认":case "是":case "好的":case "ok":case "yes":return YES;
        case "取消":case "取消退出":case "不退出":case "留下":case "留下来":case "不走了":
        case "暂不退出":case "暂不离开":case "继续使用":case "继续体验":case "不退了":case "取消离开":case "再想想":case "否":case "不":case "返回":
        case "stay":case "cancel":case "no":case "keepusing":case "不离开":return STAY;
        case "再看看":case "再看看吧":case "再逛逛吧":case "返回首页":case "再看一下":case "继续看看":case "再看会":case "再看一会":case "再看一会儿":case "继续浏览":
        case "再逛逛":case "再逛一会":case "继续逛逛":case "继续逛":case "再看一看":case "再逛一会儿":case "再看一会吧":
        case "继续观看":case "继续看":case "再看会儿":case "留下看看":case "我再看看":case "再逛一逛":return BROWSE;
        case "我要退出":case "我想退出":case "我想退出应用":case "我要退出应用":case "我要退出app":
        case "退出到桌面":case "退出并返回桌面":case "退出并回到桌面":case "exitapp":case "quitapp":return EXPLICIT;
        case "确定退出":case "退出":case "确认退出":case "立即退出":case "坚持退出":case "直接退出":
        case "狠心退出":case "残忍退出":case "忍心退出":case "仍要退出":case "坚决退出":case "退出吧":
        case "离开":case "确定离开":case "确认离开":case "我要离开":case "exit":case "quit":return LEAVE;
        case "quitapplication":case "exitapplication":return EXPLICIT;
        case "areyousureyouwanttoexit":case "doyouwanttoexit":return QUESTION;
        }
        for(String verb:new String[]{"exit","quit","exitfrom","doyouwanttoexit","areyousureyouwanttoexit"}){
            if(s.startsWith(verb)&&app(pkg,s.substring(verb.length())))return verb.length()>9?APP_QUESTION:EXPLICIT;
        }
        if(!s.contains("退出")&&!s.contains("离开"))return OTHER;
        java.util.regex.Matcher m=Q.matcher(s);
        if(!m.matches())return BLOCK;
        String noun=m.group(1);
        if(noun.isEmpty())return QUESTION;
        if(!app(pkg,noun))return BLOCK;
        if(s.equals("退出"+noun)||s.equals("离开"+noun)||s.equals("确认退出"+noun)||s.equals("确定退出"+noun))
            return EXPLICIT;
        return APP_QUESTION;
    }

    /** A short adjective alone is not evidence. A button needs a distinct way to stay. */
    static final class Panel {
        private final String pkg;
        private boolean modal,named,unsafe,question,appQuestion,ambiguousLeave,watch;
        private int positive=-1,negative=-1,posType,negType;
        private int digest=17,others;
        Panel(String pkg,boolean modal,boolean named){
            this.pkg=pkg;this.modal=modal;this.named=named;
            unsafe=!supports(pkg);
        }
        void flagModal(boolean specific){modal=true;named|=specific;}
        void reject(){unsafe=true;}
        boolean rejected(){return unsafe;}
        void add(CharSequence text,int button){
            String s=normal(text);
            if(s.isEmpty())return;
            int type=label(pkg,s);
            // Only a transient match signature. No UI string is stored or logged.
            digest=31*digest+s.hashCode();digest=31*digest+button;
            if(type==BLOCK){unsafe=true;return;}
            if(button<0){
                if(type==APP_QUESTION || type==EXPLICIT)appQuestion=true;
                else if(type==QUESTION || type==LEAVE)question=true;
                return;
            }
            ambiguousLeave|=s.equals("我要退出")||s.equals("我想退出");
            watch|=s.equals("继续观看")||s.equals("继续看");
            if(type==OTHER)others|=1<<button;
            else if((others&(1<<button))!=0)unsafe=true;
            if(type==BROWSE || type==STAY){
                if(negative>=0 && negative!=button)unsafe=true;
                negative=button;negType=type;
            }else if(type==LEAVE || type==EXPLICIT || type==YES){
                if(positive>=0 && (positive!=button||posType!=type))unsafe=true;
                positive=button;posType=type;
            }else if(type!=OTHER || button==positive || button==negative)unsafe=true;
            if(positive>=0 && positive==negative)unsafe=true;
        }
        // Keep the general word rules independent of app-specific exit labels.
        boolean hasChoice(){return positive>=0 || negative>=0;}
        int fingerprint(){return digest;}
        int choice(){
            if(unsafe||positive<0||negative<0||positive==negative)return -1;
            if(ambiguousLeave && watch && !appQuestion && !named)return -1;
            if(posType==EXPLICIT)return positive;
            if(appQuestion && (posType==LEAVE || (posType==YES && modal)))return positive;
            if(posType==LEAVE && ((named && (question||negType==BROWSE)) ||
                (modal && negType==BROWSE && question)))return positive;
            return -1;
        }
    }
}
