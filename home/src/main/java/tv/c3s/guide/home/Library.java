package tv.c3s.guide.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.*;

final class Library {
    static final String LIVE="tv.c3s.guide.live";
    static final String[] PRIMARY={
        "com.ktcp.csvideo","com.gitvdemo.video","com.xiaodianshi.tv.yst","com.hunantv.license","com.cibn.tv",
        "org.smarttube.stable","com.together.video","com.youku.bluray.tv","io.github.grahamzen.anime.tv",
        LIVE,"com.jamdeo.tv.mediacenter","com.quark.yun.tv","com.baidu.netdisk.tv","com.netease.cloudmusic.tv",
        "com.ktcp.video"
    };
    static final String[] NAMES={
        "腾讯视频","爱奇艺","哔哩哔哩","芒果 TV","优酷",
        "SmartTube","人人视频","酷喵帧享影院","Izuko",
        "轻直播","本地媒体","夸克网盘","百度网盘","网易云音乐","云视听极光"
    };
    static final String STORE="com.dangbeimarket", SETTINGS="com.android.tv.settings", STOCK="com.jamdeo.tv.vod",
        CAST="com.hisense.multiscreen.screenhelper", PREV="com.dangbei.tvlauncher";
    private static final String[] NEAR={STORE,CAST,SETTINGS,"com.hisense.vidaaassistant"};
    private static final String[] NEAR_NAMES={"当贝市场","投屏助手","系统设置","电视助手"};
    private static final String[] CATEGORIES={Intent.CATEGORY_LAUNCHER,Intent.CATEGORY_LEANBACK_LAUNCHER};

    static int index(String p){
        if(p!=null)for(int i=0;i<PRIMARY.length;i++)if(PRIMARY[i].equals(p))return i;
        return -1;
    }
    static boolean eligible(String p){return Targets.accepts(p);}
    static final class Tile {
        final String pkg, name;
        final ActivityInfo entry;
        final String launchCategory;
        Tile(ActivityInfo a,String n,String category){pkg=a.packageName;name=n;entry=a;launchCategory=category;}
        // The query already resolved a launchable, enabled, exported entry off the UI thread.
        Intent launch(){
            return new Intent(Intent.ACTION_MAIN).addCategory(launchCategory).setPackage(pkg)
                .setClassName(pkg,entry.name).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
    }
    private static String name(PackageManager pm,ActivityInfo a){
        int i=index(a.packageName);
        if(i>=0)return NAMES[i];
        for(i=0;i<NEAR.length;i++)if(NEAR[i].equals(a.packageName))return NEAR_NAMES[i];
        String label;
        try{label=String.valueOf(a.loadLabel(pm)).replaceAll("[\\r\\n\\t]"," ");}
        catch(RuntimeException e){label=a.packageName;}
        return label.length()>15?label.substring(0,14)+"…":label;
    }
    // Carry capability hints from the existing app query. Never add a package
    // lookup to launcher startup. Only the dedicated page resolves actions.
    static final class Origins {
        boolean stock,live;
        Origins(){}
        Origins(Origins old){stock=old.stock;live=old.live;}
        void remove(String pkg){
            if(STOCK.equals(pkg))stock=false;
            if(LIVE.equals(pkg))live=false;
        }
        boolean any(){return stock||live;}
    }
    private static void query(Context c,String only,Map<String,Tile> out,Origins origins){
        PackageManager pm=c.getPackageManager();
        for(String category:CATEGORIES){
            Intent i=new Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(only);
            for(ResolveInfo r:pm.queryIntentActivities(i,0)){
                ActivityInfo a=r.activityInfo;
                if(a==null||!a.enabled||!a.exported||a.applicationInfo==null||!a.applicationInfo.enabled)continue;
                if((a.applicationInfo.flags & ApplicationInfo.FLAG_SUSPENDED)!=0)continue;
                String pkg=a.packageName;
                if(out.containsKey(pkg)||pkg.equals(c.getPackageName())||pkg.equals(PREV))continue;
                if(only!=null&&!only.equals(pkg))continue;
                if(a.permission!=null&&c.checkSelfPermission(a.permission)!=PackageManager.PERMISSION_GRANTED)continue;
                if(STOCK.equals(pkg)){origins.stock=true;continue;}
                if(LIVE.equals(pkg) && "tv.c3s.guide.live.Main".equals(a.name))origins.live=true;
                out.put(pkg,new Tile(a,name(pm,a),category));
                if(only!=null)return;
            }
        }
    }

    // Unaffected packages keep the same immutable Tile and its cached art.
    // Only the first load or an explicit refresh needs a full launcher query.
    static List<Tile> list(Context c,List<Tile> previous,Set<String> changed,Origins origins){
        Map<String,Tile> available=new LinkedHashMap<>();
        if(changed==null)query(c,null,available,origins);
        else{
            Map<String,Tile> refreshed=new LinkedHashMap<>();
            for(String pkg:changed){origins.remove(pkg);query(c,pkg,refreshed,origins);}
            for(Tile old:previous){
                Tile t=changed.contains(old.pkg)?refreshed.remove(old.pkg):old;
                if(t!=null)available.put(t.pkg,t);
            }
            available.putAll(refreshed);
        }
        List<Tile> tiles=new ArrayList<>(available.size());
        for(String[] group:new String[][]{PRIMARY,NEAR}){
            for(String pkg:group){
                Tile t=available.remove(pkg);
                if(t!=null)tiles.add(t);
            }
        }
        tiles.addAll(available.values());
        return tiles;
    }
    static Intent original(Context c,String p){
        PackageManager pm=c.getPackageManager();
        Intent a;
        try{
            a=pm.getLaunchIntentForPackage(p);
            if(a==null)a=pm.getLeanbackLaunchIntentForPackage(p);
        }catch(RuntimeException changing){return null;}
        if(a==null || a.getComponent()==null || !p.equals(a.getComponent().getPackageName()))return null;
        // Keep the app's task if it still exists. Do not request a task reset.
        return a.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    // An optional owner-supplied picture takes precedence over the installed banner.
    static Bitmap art(Context c,Tile t,boolean primary){return art(c,t,primary,1);}
    // factor 2 builds the same tile for the 4K plane: generated icons are made at
    // twice the design size instead of upscaled.
    static Bitmap art(Context c,Tile t,boolean primary,int factor){
        PackageManager pm=c.getPackageManager();
        Bitmap replacement=LocalTile.read(c,t.pkg);
        if(replacement!=null)return replacement;
        ActivityInfo a=t.entry;
        Drawable d=null;
        try{d=a.loadBanner(pm);}catch(RuntimeException ignored){}
        if(d==null)try{d=a.applicationInfo.loadBanner(pm);}catch(RuntimeException ignored){}
        if(d==null)try{d=a.loadIcon(pm);}catch(RuntimeException ignored){}
        if(d==null)return null;
        int width=(primary?352:320)*factor,height=(primary?198:180)*factor;
        int dw=d.getIntrinsicWidth(),dh=d.getIntrinsicHeight();
        float ratio=dw<=0||dh<=0?1:Math.max(.45f,Math.min(3f,dw/(float)dh));
        int h=height,w=Math.round(ratio*h);
        Bitmap icon=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        d.setBounds(0,0,w,h);d.draw(new Canvas(icon));
        if(w==width && d.getOpacity()==PixelFormat.OPAQUE)return icon;
        long r=0,g=0,b=0;int n=0;
        for(int k=0;k<40;k++){
            int x=(k*11)%w,y=(k*13)%h;
            int color=icon.getPixel(k%2==0?x:k%4==1?w/16:15*w/16,k%2==1?y:k%4==0?h/16:15*h/16);
            if(Color.alpha(color)>243){r+=Color.red(color);g+=Color.green(color);b+=Color.blue(color);n++;}
        }
        int base=n>3?Color.rgb((int)(r/n),(int)(g/n),(int)(b/n)):0xff233855;
        if(Color.red(base)>234&&Color.green(base)>234&&Color.blue(base)>234)base=Color.WHITE;
        Bitmap result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(result);
        canvas.drawColor(base);
        float scale=ratio>1.42f?Math.max((float)width/w,(float)height/h):Math.min(.836f*width/w,(float)height/h);
        float x=(width-w*scale)/2f,y=(height-h*scale)/2f;
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(icon,null,new RectF(x,y,width-x,height-y),paint);
        icon.recycle();return result;
    }
}
