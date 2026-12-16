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
    private int item=-1, redirects;
    private long pendingUntil, sessionUntil, lastRedirect, lastContent;

    synchronized void begin(int category,long now){
        if(category<2 || category>4){end();return;}
        item=category;redirects=0;lastRedirect=0;lastContent=0;
        pendingUntil=now+ROUTE_MS;sessionUntil=now+SESSION_MS;
    }
    synchronized void end(){item=-1;redirects=0;pendingUntil=0;sessionUntil=0;lastRedirect=0;lastContent=0;}
    synchronized boolean session(long now){
        if(item<0)return false;
        if(now>=sessionUntil){end();return false;}
        return true;
    }
    synchronized boolean pending(long now){return session(now) && now<pendingUntil && redirects<=MAX_REDIRECTS;}
    synchronized int item(){return item;}
    synchronized int redirects(){return redirects;}
    synchronized boolean recentRedirect(long now){return item>=0 && lastRedirect>0 && now-lastRedirect<BOUNCE_MS;}
    /** A TYPE_WINDOW_STATE_CHANGED from a watched package. */
    synchronized int window(String pkg,String cls,long now){
        if(!session(now))return NONE;
        if(!PKG.equals(pkg)){end();return NONE;}
        // Dialogs/plain views (vendor notices over its launcher) are neutral.
        if(cls==null || !cls.endsWith("Activity"))return NONE;
        if(!launcher(cls)){lastContent=now;return NONE;}
        // One vendor-launcher appearance emits several state events (launcher, notice
        // dialog, launcher again). Redirect once per appearance.
        if(lastRedirect>0 && now-lastRedirect<SAME_MS)return NONE;
        boolean recentContent=lastContent==0 || now-lastContent<BOUNCE_MS;
        boolean afterRedirect=lastRedirect==0 || now-lastRedirect<BOUNCE_MS;
        if(now<pendingUntil && redirects<MAX_REDIRECTS && recentContent && afterRedirect){
            redirects++;lastRedirect=now;return REDIRECT;
        }
        end();
        return HOME;
    }
}
