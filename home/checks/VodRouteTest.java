package tv.c3s.guide.home;

public final class VodRouteTest {
    static final String P=VodRoute.PKG, L=VodRoute.LAUNCHER,
        CAT="com.jamdeo.tv.vod.newui.CategoryActivity", LOAD="com.jamdeo.tv.vod.loader.a.ActivityN1NRNTSLS3";
    static int n;
    static void eq(int want,int got,String what){n++;if(want!=got)throw new AssertionError(what+": want "+want+" got "+got);}
    static void ok(boolean b,String what){n++;if(!b)throw new AssertionError(what);}
    public static void main(String[] a){
        // Cold start: Category 1.9s, loader 4.1s, vendor launcher 5.1s.
        VodRoute r=new VodRoute();r.begin(2,0);
        eq(0,r.window(P,CAT,1900),"category");eq(0,r.window(P,LOAD,4100),"loader");
        eq(VodRoute.REDIRECT,r.window(P,L,5100),"cold bounce is re-dispatched");
        ok(r.pending(5400) && r.item()==2 && r.recentRedirect(5400),"route kept for the redirect");
        eq(0,r.window(P,CAT,5700),"target");eq(0,r.window(P,LOAD,6000),"target page");
        // Remote keys during the transition are not an input of the decision at all:
        // a key-press that delays the vendor launcher still gets the route.
        VodRoute k=new VodRoute();k.begin(4,0);
        eq(0,k.window(P,CAT,2000),"cat");
        eq(VodRoute.REDIRECT,k.window(P,L,3000),"keys pressed, still redirected");
        eq(0,k.window(P,CAT,3600),"cat2");
        eq(VodRoute.REDIRECT,k.window(P,L,4500),"second bounce");
        eq(0,k.window(P,CAT,5200),"cat3");
        eq(VodRoute.REDIRECT,k.window(P,L,6100),"third bounce");
        eq(0,k.window(P,CAT,6800),"cat4");
        eq(VodRoute.HOME,k.window(P,L,7600),"budget exhausted -> self Home, never stranded");
        ok(!k.session(7700),"session ended");
        // BACK after landing: vendor launcher long after the redirect -> back to Home.
        eq(VodRoute.HOME,r.window(P,L,15000),"BACK revealing vendor launcher returns Home");
        ok(!r.session(15001) && r.item()==-1,"ended after Home");
        eq(0,r.window(P,L,16000),"no session, no action");
        // Warm landing (no bounce), BACK later reveals vendor launcher -> Home, not redirect.
        VodRoute w=new VodRoute();w.begin(3,0);
        eq(0,w.window(P,CAT,500),"warm cat");eq(0,w.window(P,LOAD,800),"warm page");
        eq(VodRoute.HOME,w.window(P,L,9000),"warm back -> Home");
        // Launcher with no prior content event (first window) is a bounce.
        VodRoute f=new VodRoute();f.begin(2,0);
        eq(VodRoute.REDIRECT,f.window(P,L,2500),"first window launcher");
        // Expired route: Home, not redirect.
        VodRoute x=new VodRoute();x.begin(2,0);
        eq(0,x.window(P,CAT,44000),"late cat");
        eq(VodRoute.HOME,x.window(P,L,46000),"expired -> Home");
        // Another app ends the session silently.
        VodRoute o=new VodRoute();o.begin(2,0);
        eq(0,o.window("com.ktcp.video","x.MainActivity",1000),"other app");
        ok(!o.session(1001),"other app ended session");
        eq(0,o.window(P,L,1500),"after other app no action");
        // Only 电影/电视剧/综艺.
        VodRoute b=new VodRoute();b.begin(1,0);ok(!b.session(1),"history is not a category route");
        b.begin(5,0);ok(!b.session(1),"live is not a category route");
        // Session timeout.
        VodRoute s=new VodRoute();s.begin(2,0);ok(!s.session(VodRoute.SESSION_MS),"session expires");
        // Vendor class names: plugin launcher + dialogs over it.
        VodRoute d=new VodRoute();d.begin(3,0);
        eq(0,d.window(P,"android.widget.FrameLayout",3000),"frame neutral");
        eq(0,d.window(P,CAT,3500),"cat");
        eq(VodRoute.REDIRECT,d.window(P,VodRoute.LAUNCHER_IMPL,4600),"plugin launcher class is a bounce");
        eq(0,d.window(P,"android.app.Dialog",5000),"vendor dialog neutral");
        eq(0,d.window(P,"com.ju.component.common.filterpage.filter.FilterPageActivity",5600),"target page");
        eq(VodRoute.HOME,d.window(P,VodRoute.LAUNCHER_IMPL,14000),"BACK to plugin launcher -> Home");
        // Duplicate launcher events of one appearance redirect only once.
        VodRoute u=new VodRoute();u.begin(2,0);
        eq(0,u.window(P,CAT,1000),"cat");
        eq(VodRoute.REDIRECT,u.window(P,VodRoute.LAUNCHER_IMPL,2000),"first event");
        eq(0,u.window(P,VodRoute.LAUNCHER_IMPL,2160),"same appearance");
        eq(0,u.window(P,"android.app.Dialog",2360),"dialog");
        eq(0,u.window(P,VodRoute.LAUNCHER_IMPL,3040),"same appearance again");
        eq(1,u.redirects(),"one redirect");
        // Explicit end (our Home resumed).
        VodRoute e=new VodRoute();e.begin(2,0);e.end();eq(0,e.window(P,L,100),"ended by Home");
        System.out.println("VodRouteTest "+n+" checks ok");
    }
}
