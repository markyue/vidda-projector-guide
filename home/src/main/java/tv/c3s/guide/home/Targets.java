package tv.c3s.guide.home;
final class Targets {
    static final String[] PRIMARY={
        "com.ktcp.video","com.gitvdemo.video","com.xiaodianshi.tv.yst","com.hunantv.license","com.cibn.tv",
        "com.ktcp.csvideo","com.together.video","com.youku.bluray.tv","io.github.grahamzen.anime.tv",
        "com.quark.yun.tv","com.baidu.netdisk.tv","com.netease.cloudmusic.tv","com.jamdeo.tv.mediacenter"
    };
    static boolean accepts(String p) {
        if("com.dangbeimarket".equals(p))return true;
        for(String name:PRIMARY)if(name.equals(p))return true;
        return false;
    }
    static int visual(String p) {
        if("com.ktcp.video".equals(p)||"com.ktcp.csvideo".equals(p))return 1;
        if("com.hunantv.license".equals(p))return 2;
        if("com.cibn.tv".equals(p)||"com.youku.bluray.tv".equals(p))return 3;
        return 0;
    }
}
