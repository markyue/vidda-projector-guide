package tv.c3s.guide.home;

/** One user-started 聚好看 category route (电影/电视剧/综艺), as pure state so the
 * decision is host-testable. A cold 聚好看 start shows its own launcher
 * (com.ju.main.launcher.LauncherActivity, a HOME-type task) instead of the category;
 * that "bounce" is re-dispatched in-app. Remote keys never cancel a route: only
 * another app, our Home resuming, expiry or the redirect budget ends it. When the
 * vendor launcher shows outside a bounce during the session (e.g. after BACK),
 * the caller returns to the self-built Home instead of stranding the user. */
final class VodRoute {
    static final String PKG="com.jamdeo.tv.vod";
    static final String LAUNCHER="com.ju.main.launcher.LauncherActivity";
    // Accessibility reports the plugin class, not the manifest stub.
    static final String LAUNCHER_IMPL="com.ju.homepage.launcher.LauncherActivity";
    static boolean launcher(String cls){return LAUNCHER.equals(cls) || LAUNCHER_IMPL.equals(cls);}
    static final int NONE=0, REDIRECT=1, HOME=2;
    static final long ROUTE_MS=45000, SESSION_MS=30L*60000L, BOUNCE_MS=4000, SETTLE_MS=150, SAME_MS=1500;
    static final int MAX_REDIRECTS=3;
    static final String CATEGORY="com.jamdeo.tv.vod.newui.CategoryActivity";
    static final String FILTER="com.ju.component.common.filterpage.filter.FilterPageActivity";
    static final String LOADER="com.jamdeo.tv.vod.loader.a.ActivityN1NRNTSLS3";
    private int item=-1, redirects, generation;
    private long started,pendingUntil,sessionUntil,lastRedirect,lastContent;
    private boolean category,arrived;

    private int delivered;
    // A cold launcher may report its window before its root is available. A later
    // event can repeat the identity check, but can never deliver the same request twice.
    synchronized boolean awaiting(long now){
        return pending(now) && delivered<redirects && recentRedirect(now) && now-lastRedirect<SAME_MS;
    }
    synchronized boolean claim(long now){
        if(!awaiting(now))return false;
        delivered=redirects;return true;
    }
    synchronized int generation(){return generation;}
    synchronized boolean accepts(long time){return item>=0 && (time<=0 || time>=started);}
    static boolean sameWindow(int wanted,int actual,CharSequence pkg){
        return wanted>=0 && wanted==actual && pkg!=null && PKG.contentEquals(pkg);
    }

    synchronized void begin(int category,long now){
        if(category<2 || category>4){end();return;}
        generation++;this.category=false;arrived=false;started=now;
        item=category;delivered=0;redirects=0;lastRedirect=0;lastContent=0;
        pendingUntil=now+ROUTE_MS;sessionUntil=now+SESSION_MS;
    }
    synchronized void end(){
        generation++;category=false;arrived=false;
        item=-1;redirects=0;pendingUntil=0;sessionUntil=0;lastRedirect=0;lastContent=0;
    }
    synchronized boolean session(long now){
        if(item<0)return false;
        if(now>=sessionUntil){end();return false;}
        return true;
    }
    synchronized boolean pending(long now){return session(now) && !arrived && now<pendingUntil && redirects<=MAX_REDIRECTS;}
    synchronized int item(){return item;}
    synchronized int redirects(){return redirects;}
    synchronized boolean recentRedirect(long now){return item>=0 && !arrived && lastRedirect>0 && now-lastRedirect<BOUNCE_MS;}
    /** A TYPE_WINDOW_STATE_CHANGED from a watched package. */
    synchronized int window(String pkg,String cls,long now){
        if(!session(now))return NONE;
        if(!PKG.equals(pkg)){end();return NONE;}
        // A cold start can expose the category briefly before bouncing. Only a
        // known second page *after* the requested category confirms arrival on
        // a retry, or on a warm start where both appear within 900 ms.
        if(CATEGORY.equals(cls)){category=true;lastContent=now;return NONE;}
        if(FILTER.equals(cls) || LOADER.equals(cls)){
            if(category && (redirects>0 || now-started<=900))arrived=true;
            lastContent=now;return NONE;
        }
        if(!launcher(cls)){
            // Never carry category navigation into another activity, including
            // playback, account and purchase pages. A plain view is not a page.
            if(cls!=null && cls.endsWith("Activity"))end();
            return NONE;
        }
        if(arrived){end();return HOME;}
        // One vendor-launcher appearance emits several state events (launcher, notice
        // dialog, launcher again). Redirect once per appearance.
        if(lastRedirect>0 && now-lastRedirect<SAME_MS)return NONE;
        boolean recentContent=lastContent==0 || now-lastContent<BOUNCE_MS;
        boolean afterRedirect=lastRedirect==0 || now-lastRedirect<BOUNCE_MS;
        if(now<pendingUntil && redirects<MAX_REDIRECTS && recentContent && afterRedirect){
            category=false;redirects++;lastRedirect=now;return REDIRECT;
        }
        end();
        return HOME;
    }
}
