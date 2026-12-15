package tv.c3s.guide.home;

/**
 * Main-looper input state. Worker checks only the volatile attempt and deadlines.
 * Never consumes a key. A new physical key (even another BACK) revokes the attempt.
 */
final class ExitGate {
    static final long HOLD=620, FRESH=250, LIMIT=1150, SHEET_LIMIT=2750;
    static final class Request {
        final String pkg;
        final int window;
        final long until;
        final boolean dialog,named;
        Request(String p,int id,long end,boolean modal,boolean exit){
            pkg=p;window=id;until=end;dialog=modal;named=exit;
        }
    }
    private String owner="", launching="";
    private long down=-1,up=-1,launchAt=-1;
    private int device=-1,front=-1,observed=-1;
    private boolean modal,named,blocked;
    private volatile Request ticket;
    boolean listening(){return !owner.isEmpty();}
    boolean waiting(){return down>=0;}
    void release(){
        ticket=null;down=up=-1;device=observed=-1;modal=named=false;
    }
    void clear(){
        release();owner=launching="";front=-1;launchAt=-1;blocked=false;
    }
    void launch(String p,long now){
        clear();
        if(ExitPolicy.supports(p)){launching=p;launchAt=now;}
    }
    private static boolean home(String name){
        return name.endsWith("HomeSingleTaskActivity") || name.endsWith("HomeActivity") ||
            name.endsWith("MainActivity") || name.endsWith("MainPageActivity") ||
            name.endsWith("MainFragmentActivity") || name.endsWith("TabActivity") ||
            name.endsWith("BrowseActivity") || name.endsWith("MainScreenActivity") ||
            name.endsWith("HomePageActivity") || name.endsWith("LauncherActivity") ||
            name.endsWith("MainTabActivity") || name.endsWith("RootActivity");
    }
    private long limit(){return GuardRule.kind(owner)==0?LIMIT:SHEET_LIMIT;}
    // The two TV clients change tabs, overlays and window ids during a BACK.
    // Only their real root activities can arm the filter. A sheet has to prove
    // both button identities independently, and cannot enter the generic reader.
    private boolean tv(String pkg,String cls,boolean change,int id,long when){
        if(!change)return waiting() && pkg.equals(owner) && id==observed && when>=down;
        if(GuardRule.entry(pkg,cls)){
            if(!pkg.equals(owner) || front!=id || observed>=0)release();
            owner=pkg;front=id;blocked=false;launching="";launchAt=-1;
            return false;
        }
        if(!pkg.equals(owner)){clear();return false;}
        // A new player *exit* dialog is allowed, never a general player or a
        // payment dialog. The exact pair of controls is independently verified.
        if(GuardRule.sheet(pkg,cls)){
            if(!waiting() || when<down || id==front)return false;
            if(observed>=0 && id!=observed){release();return false;}
            observed=id;modal=named=true;return true;
        }
        if(cls.endsWith("Activity") || ExitPolicy.unsafeId(cls)){clear();return false;}
        if(observed>=0 && id!=observed)release();
        return false;
    }
    /** True only in the short interval reserved for this return gesture. */
    boolean event(String pkg,String cls,boolean change,int id,long when,long now){
        if(when<=0 || now<when || now-when>620){
            if(change)clear();
            return false;
        }
        if(!ExitPolicy.supports(pkg)||id<0){
            if(change||waiting())clear();
            return false;
        }
        if(waiting() && ((up<0 && now-down>HOLD+FRESH) || (up>=0 && now-up>limit())))release();
        if(GuardRule.kind(pkg)>0)return tv(pkg,cls,change,id,when);
        if(change){
            if(ExitPolicy.unsafeId(cls)){
                clear();blocked=true;return false;
            }
            boolean isHome=home(cls),isDialog=ExitPolicy.dialog(cls);
            boolean isFloating=isDialog || cls.startsWith("android.widget.") || cls.startsWith("android.view.");
            boolean fromLauncher=pkg.equals(launching) && now-launchAt>=0 && now-launchAt<18000;
            if(isHome || (!blocked && fromLauncher && !isDialog &&
                (cls.endsWith("Activity") || cls.equals("android.widget.FrameLayout")))){
                // A navigation back to another page is not the exit confirmation.
                if(!pkg.equals(owner) || isHome || !isFloating || !waiting()){
                    if(!(waiting() && pkg.equals(owner) && front==id && isHome && when>=down))release();
                    owner=pkg;front=id;blocked=false;
                    if(isHome){launching="";launchAt=-1;}
                }
            }else if(!pkg.equals(owner) || !isFloating){
                clear();return false;
            }
            if(!waiting()){front=id;return false;}
            if(when<down){release();return false;}
            // An existing answer is valid only for that same window, never for a successor.
            if(ticket!=null && id!=ticket.window){
                if(ticket.window==front && isDialog && now-up<=550)ticket=null;
                else{clear();return false;}
            }
            if(observed>=0 && id!=observed && observed!=front){clear();return false;}
            if(observed!=id && observed==front){ticket=null;}
            modal|=isDialog || id!=front;
            named|=isDialog && ExitPolicy.exitSurface(cls);
            observed=id;
        }
        if(!waiting())return false;
        if(!pkg.equals(owner)){clear();return false;}
        if(when<down)return false;
        if(!change){
            if(id!=front && id!=observed)return false;
            if(observed<0)observed=id;
        }
        return true;
    }
    boolean press(long keyDown,long when,long now,int source,boolean clean){
        release();
        if(!clean || source<=0 || !listening() || front<0 || keyDown<=0 || keyDown!=when ||
            now<when || now-when>FRESH)return false;
        down=keyDown;device=source;return true;
    }
    void lift(long keyDown,long when,long now,int source,boolean clean){
        if(!clean || down<0 || up>=0 || keyDown!=down || device!=source ||
            when<down || when-down>HOLD || now<when || now-when>FRESH){
            release();return;
        }
        up=when;
    }
    Request issue(long now){
        if(down<0||up<0||observed<0||ticket!=null||now<up||now-up>limit())return null;
        ticket=new Request(owner,observed,up+limit(),modal,named);
        return ticket;
    }
    boolean valid(Request r,long now){
        return r!=null && ticket==r && now<=r.until && now>=r.until-(GuardRule.kind(r.pkg)==0?LIMIT:SHEET_LIMIT);
    }
    void finish(Request r){if(ticket==r)release();}
}
