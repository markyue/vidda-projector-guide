package tv.c3s.guide.home;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.HandlerThread;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;
import java.io.FileDescriptor;
import java.io.PrintWriter;

public final class SkipService extends AccessibilityService {
    static volatile SkipService running;
    // 聚好看 category routing (see VodRoute). Main-looper only.
    static final VodRoute route=new VodRoute();
    private volatile int routeEvents,routeRedirects,routeHomes;
    private final Handler routeUi=new Handler(android.os.Looper.getMainLooper());
    private volatile int routeWindow=-1;
    private volatile int routeSignal;
    static void beginRoute(int item){
        SkipService svc=running;
        if(svc!=null && !svc.active()){endRoute();return;}
        route.begin(item,SystemClock.uptimeMillis());
    }
    static void endRoute(){
        route.end();
        SkipService svc=running;
        if(svc!=null)svc.dropWindow();
    }
    private void dropWindow(){routeWindow=-1;routeSignal++;}
    private void vodWindow(String cls,int win,long eventTime){
        if(!VodRoute.launcher(cls) || routeWindow!=win)dropWindow();
        if(!route.accepts(eventTime))return;
        routeEvents++;
        long at=SystemClock.uptimeMillis();
        int decision=route.window(VodRoute.PKG,cls,at);
        final int action=decision==VodRoute.NONE && VodRoute.launcher(cls) && route.awaiting(at)
                ?VodRoute.REDIRECT:decision;
        if(action==VodRoute.NONE || win<0)return;
        // HOME consumes its session. The generation captured *after* the decision
        // still lets Home, a pause, or another launch invalidate a queued result.
        final int token=route.generation(), item=route.item(), signal=++routeSignal;
        routeWindow=win;
        Lane.work.postDelayed(()->{
            if(!validRoute(token,signal,win,at))return;
            try{
                android.app.role.RoleManager roles=getSystemService(android.app.role.RoleManager.class);
                android.os.PowerManager power=getSystemService(android.os.PowerManager.class);
                android.app.KeyguardManager lock=getSystemService(android.app.KeyguardManager.class);
                if(roles==null || !roles.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
                        || power==null || !power.isInteractive() || lock==null || lock.isKeyguardLocked())return;
                // Only the root identity, never text, children, screenshots or keys.
                AccessibilityNodeInfo top=getRootInActiveWindow(0);
                if(top==null || !VodRoute.sameWindow(win,top.getWindowId(),top.getPackageName()))return;
                routeUi.post(()->{
                    if(!validRoute(token,signal,win,at))return;
                    dropWindow();
                    if(action==VodRoute.REDIRECT){
                        if(route.item()!=item || !route.claim(SystemClock.uptimeMillis()))return;
                        routeRedirects++;
                        if(Home.redirect(item))return;
                        android.content.Intent t=WatchHub.categoryIntent(item);
                        if(t!=null)try{startActivity(t.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|
                            android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION));}catch(RuntimeException ignored){}
                    }else if(action==VodRoute.HOME){
                        try{
                            android.content.Intent home=new android.content.Intent(android.content.Intent.ACTION_MAIN)
                                .addCategory(android.content.Intent.CATEGORY_HOME).setClass(this,Home.class)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    |android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP|android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION);
                            startActivity(home);routeHomes++;
                        }catch(RuntimeException ignored){}
                    }
                });
            }catch(RuntimeException moved){/* Missing permission or window. Leave the current app alone. */}
        },VodRoute.SETTLE_MS);
    }
    private boolean validRoute(int token,int signal,int win,long at){
        return running==this && routeSignal==signal && routeWindow==win && route.generation()==token
            && SystemClock.uptimeMillis()-at<=650 && active();
    }
    static final String PREF="choice";
    // A single serial lane shared by service instances. It has no idle polling
    // or service reference. Keep it available for late GPU/HardwareBuffer cleanup.
    private static final class Lane {
        static final Handler work=create();
        static final Executor completion=task->work.post(task);
        private static Handler create(){
            HandlerThread t=new HandlerThread("OpeningHints",android.os.Process.THREAD_PRIORITY_BACKGROUND);
            t.start();
            return new Handler(t.getLooper());
        }
    }
    // This separate Handler is only for disposable inspection and promo timers.
    private final Handler timers=new Handler(Lane.work.getLooper());
    private final ExitAgent exits=new ExitAgent(this,Lane.work.getLooper());
    private final AtomicInteger generation=new AtomicInteger();
    // Requests and window changes can start a scan asynchronously. Do not drop
    // content that arrived while one of these is waiting on the worker.
    private final AtomicInteger pendingStarts=new AtomicInteger();
    private volatile int idleContent;
    private void enqueueStart(Runnable action){
        pendingStarts.incrementAndGet();
        if(!Lane.work.post(()->{
            try{action.run();}finally{pendingStarts.decrementAndGet();}
        }))pendingStarts.decrementAndGet();
    }
    private volatile int owner,windowSignals;
    private volatile long ignoreBefore;
    private int seenWindow;
    private volatile long maxRootMs,maxChildMs,maxRefreshMs;
    private volatile int slowReads;
    private volatile boolean cacheOff;
    private volatile SharedPreferences prefs;
    private String pkg="";
    private volatile long prepared;
    private long started,lastCheck,lastPress;
    private volatile int session,events,checks,snapshots,requests,matches,stage,frames,error,top,bottom,score,kind;
    private int window=-1,lastEventWindow=-1;
    private final Repeat visual=new Repeat(), semantic=new Repeat();
    private boolean pending,armed;
    private final CapturePace pace=new CapturePace();
    private volatile int rateErrors,held,firstHintMs=-1,actionMs=-1;
    private long readDeadline;
    private long mangoSkip;
    private volatile int promo,missedCrop;
    // Aggregate local diagnostics only. No screen contents or app identities.
    private volatile int begins,noRoot,otherRoot,blocked,badWindow,homeStops;
    private boolean promoPending;
    private int[] upper,lower,other;
    private final WindowTracking tracking=new WindowTracking(this);
    private final Rect windowBounds=new Rect(), panelBounds=new Rect();
    private int displayW,displayH,noticeId=-1,noticeSamples;
    private long noticeStart;
    private final Repeat notice=new Repeat();
    private PromptFrame lastFrame,pressedFrame;
    private int pressedWindow=-1;
    private volatile int afterRight,stillVisible;
    private volatile int acceptedFrames,rootMiss,discarded,partial,foundControl,noticeHits,source,actionKey,readable;
    private int seenId=-1;
    private String seenState="";
    private static long clock(){return SystemClock.elapsedRealtime();}
    // Only the main looper accesses this short-lived handoff. Never delay an app launch.
    private static String latest;
    private static long issued;
    static void forgetLaunch(){latest=null;issued=0;}
    // Leaving the launch path must also stop retries before a first root was available.
    static void stopWatching(){
        forgetLaunch();
        SkipService svc=running;
        if(svc!=null){if(!svc.active())endRoute();svc.abort();}
    }
    // Invalidate before posting. A stuck remote call must never block Home,
    // and its eventual result cannot act on the next window.
    private void abort(){
        exits.stop();
        abortOpening();
    }
    private void abortOpening(){
        ignoreBefore=SystemClock.uptimeMillis();
        int next=generation.incrementAndGet();
        Lane.work.post(()->{
            if(prepared!=0 || mangoSkip!=0 || promoPending)homeStops++;
            mangoSkip=0;
            if(prepared!=0 || promoPending)cancelChecks();
            owner=next;
        });
    }
    private boolean current(){
        return running==this && owner==generation.get() && active();
    }
    private boolean authorized(long since,long limit){
        return current() && seenWindow==windowSignals && clock()-since<=limit;
    }
    private void request(String target){
        ignoreBefore=SystemClock.uptimeMillis();
        int next=generation.incrementAndGet(),signal=windowSignals;
        long issuedAt=clock();
        enqueueStart(()->{
            if(next!=generation.get())return;
            if(!active() || running!=this || clock()-issuedAt>2250){
                mangoSkip=0;cancelChecks();owner=next;return;
            }
            cancelChecks();mangoSkip=0;
            owner=next;seenWindow=signal;
            begin(target,true,-1);
        });
    }
    private AccessibilityNodeInfo root(){
        if(!current())return null;
        long t=clock();
        try{return getRootInActiveWindow(0);}
        finally{
            long d=clock()-t;
            if(d>=650)slowReads++;
            if(d>maxRootMs)maxRootMs=d;
        }
    }
    private boolean refresh(AccessibilityNodeInfo node){
        long t=clock();
        try{return node.refresh();}
        finally{
            long d=clock()-t;
            if(d>=650)slowReads++;
            if(d>maxRefreshMs)maxRefreshMs=d;
        }
    }
    @Override protected void onServiceConnected(){
        // The framework can synchronously refresh a cached node on the main
        // looper when a remote TV window exits. Avoid that implicit lookup.
        // This is our service's cache only. Never change global user settings.
        try{cacheOff=setCacheEnabled(false) && !isCacheEnabled();}
        catch(RuntimeException unsupported){cacheOff=false;}
        prefs=getSharedPreferences(PREF,0);running=this;
        endRoute(); // Never replay a category requested before connection.
        String target=latest;long age=clock()-issued;
        forgetLaunch();
        if(target!=null && age>=0 && age<=2250 && active()){
            exits.launch(target);
            if(Targets.accepts(target))request(target);
        }
    }
    private boolean active(){return prefs!=null && prefs.getBoolean("active",true);}
    boolean exitEnabled(){return running==this && active() && prefs.getBoolean(ExitAgent.OPT,false);}
    void recordExit(){
        if(prefs!=null)prefs.edit().putInt(ExitAgent.COUNT,prefs.getInt(ExitAgent.COUNT,0)+1).apply();
    }
    @Override protected boolean onKeyEvent(android.view.KeyEvent event){
        // BACK is observed, never swallowed. A real BACK also invalidates an old ad action.
        if(exits.key(event))abortOpening();
        return false;
    }
    // Called from the user's actual launch on our own home screen.
    static void prepare(String target){
        SkipService svc=running;
        forgetLaunch();
        if(!Targets.accepts(target) && !ExitPolicy.supports(target)){stopWatching();return;}
        if(svc==null){latest=target;issued=clock();}
        else if(svc.active()){
            svc.exits.launch(target);
            if(Targets.accepts(target))svc.request(target);else svc.abortOpening();
        }
    }
    static boolean canSelectTab(){
        SkipService svc=running;
        return svc!=null && svc.active();
    }
    static void selectFavorite(){
        SkipService svc=running;
        if(svc!=null && svc.active())svc.startTab();
    }
    private volatile int tabReads,tabRoots,tabHits,tabFocused,tabDone;
    private void startTab(){
        int ticket=generation.get();
        long until=SystemClock.uptimeMillis()+2600;
        Lane.work.postDelayed(new Runnable(){
            private boolean valid(){
                return running==SkipService.this && ticket==generation.get() && active() && SystemClock.uptimeMillis()<until;
            }
            private boolean moved,entered;
            private int tries;
            public void run(){
                if(!valid())return;
                try{
                    tries++;tabReads++;
                    AccessibilityNodeInfo root=getRootInActiveWindow(0);
                    if(root!=null && Library.STOCK.contentEquals(String.valueOf(root.getPackageName())) && valid()){
                        entered=true;tabRoots++;
                        AccessibilityNodeInfo b=FavoriteTab.find(root,Math.min(until,SystemClock.uptimeMillis()+330));
                        if(b!=null && valid()){
                            tabHits++;
                            if(b.isFocused() || b.isSelected()){tabDone++;return;}
                            if(!moved && b.performAction(AccessibilityNodeInfo.ACTION_FOCUS)){
                                moved=true;tabFocused++;
                            }
                        }
                    }else if(entered && root!=null)return;
                }catch(RuntimeException ignored){return;}
                if(valid() && tries<9)Lane.work.postDelayed(this,tries<=3?125:240);
            }
        },190);
    }
    private void begin(String target,boolean byHome,int id){
        if(!current())return;
        begins++;if(!byHome)cancelChecks();mangoSkip=0;pkg=target;armed=byHome;kind=Targets.visual(target);prepared=clock();
        started=0;lastEventWindow=id;lastCheck=0;lastPress=0;visual.clear();semantic.clear();
        window=-1;requests=0;stage=0;frames=0;error=0;top=0;bottom=0;score=0;
        firstHintMs=-1;actionMs=-1;
        seenId=-1;seenState="";lastFrame=pressedFrame=null;pressedWindow=-1;afterRight=stillVisible=0;
        acceptedFrames=rootMiss=discarded=partial=foundControl=noticeHits=source=actionKey=readable=0;
        // Some TV clients emit only one startup event. Ask the system to track
        // its active window until this bounded inspection ends. No enumeration.
        tracking.set(kind==1);
        timers.postDelayed(tick,235);
    }
    private boolean entry(String cls){
        return cls.endsWith(".HomeSingleTaskActivity") || cls.endsWith(".MainActivity") ||
            cls.endsWith(".SplashActivity") || cls.endsWith(".WelcomeActivity") ||
            cls.endsWith(".HomeActivity") || cls.endsWith(".ChannelHomeActivity") ||
            cls.endsWith(".LoadingActivity") || cls.endsWith(".EmptyActivity") ||
            cls.endsWith(".CommentCalenderActivity") || cls.endsWith(".BrowserStandardActivity");
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        // 聚好看 events are only used for category routing; nothing else sees them.
        if(e.getPackageName()!=null && VodRoute.PKG.contentEquals(e.getPackageName())){
            if(e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && running==this){
                if(active())vodWindow(String.valueOf(e.getClassName()),e.getWindowId(),e.getEventTime());
                else endRoute();
            }
            return;
        }
        if(running==this && e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && (routeWindow>=0 || route.item()>=0))endRoute();
        if(!active()||e.getPackageName()==null)return;
        String who=e.getPackageName().toString();
        boolean change=e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        String cls=String.valueOf(e.getClassName());
        if(exits.observe(who,cls,change,e.getWindowId(),e.getEventTime()))return;
        if(e.getEventTime()>0 && e.getEventTime()<ignoreBefore)return;
        if(!Targets.accepts(who))return;
        // The exit handler above must see content changes even when idle.
        if(!change && pendingStarts.get()==0 && prepared==0){idleContent++;return;}
        int id=e.getWindowId(),ticket=generation.get();
        int signal=change?++windowSignals:windowSignals;
        long time=clock();
        // No event, view, window text or node is retained by the handoff.
        Runnable task=()->{
            if(ticket!=generation.get() || !current())return;
            if(time+1200<clock()){
                if(change){mangoSkip=0;cancelChecks();}
                return;
            }
            if(change){
                seenWindow=signal;
                if(id<0 || id!=seenId || !cls.equals(seenState) || !who.equals(pkg)){
                    visual.clear();semantic.clear();
                }
                seenId=id;seenState=cls;
            }
            receive(who,cls,change,id,time);
        };
        if(change)enqueueStart(task);else Lane.work.post(task);
    }
    private void receive(String who,String cls,boolean change,int eventId,long now){
        events++;
        if(promoPending){
            if(!change)return;
            if(eventId==noticeId && Overlay.MANGO.equals(who) &&
                (Overlay.NOTICE.equals(cls)||cls.equals("android.widget.FrameLayout")))return;
            cancelChecks();
        }
        if(change){
            boolean fromLaunch=armed && kind==2 && prepared!=0 && Overlay.MANGO.equals(pkg);
            long age=fromLaunch?now-prepared:-1;
            long since=mangoSkip>0?now-mangoSkip:-1;
            if(eventId>=0 && Overlay.targeted(who,cls,fromLaunch || mangoSkip!=0,age,since)){
                cancelChecks();mangoSkip=0;
                noticeId=eventId;noticeStart=now;noticeSamples=0;notice.clear();
                promoPending=true;
                timers.postDelayed(verifyNotice,145);
                return;
            }
            if(mangoSkip!=0 && (!Overlay.MANGO.equals(who)||since<0||since>=3500 ||
                (cls.endsWith("Activity")&&!cls.endsWith(".ChannelHomeActivity"))))mangoSkip=0;
        }
        if(!who.equals(pkg)||prepared==0){
            // Outside our launcher, accept named launch screens only, or Tencent's
            // known initial window when it is the first event after connecting.
            if(!change || !(entry(cls) || (Targets.visual(who)==1&&cls.equals("android.widget.FrameLayout")&&session==0)))return;
            if(who.equals(lastPkg) && (eventId==lastEventWindow || now-lastStop<16000))return;
            begin(who,false,eventId);
        }
        if(change && cls.endsWith("Activity") && !entry(cls)){
            if(!armed || kind!=0 || cls.matches(".*(Player|PlayVideo|Pay|Login|Order|Account|Purchase|Consent|Agreement|Settings|Detail|Search)Activity$")){
                blocked++;cancelChecks();return;
            }
        }
        if(change && lastEventWindow<0)lastEventWindow=eventId;
        if(!timers.hasCallbacks(inspect))timers.postDelayed(inspect,Math.max(80,380-(now-lastCheck)));
    }
    // A promotion can be a separate Activity even when no full-screen ad
    // preceded it. Verify its own back control twice. Repeated identical
    // window events do not consume the first observation or extend the timer.
    private final Runnable verifyNotice=new Runnable(){
        @Override public void run(){
            if(!promoPending || !current())return;
            final long t=clock();
            if(noticeId<0 || t<noticeStart || t-noticeStart>2750 || ++noticeSamples>6){cancelChecks();return;}
            try{
                AccessibilityNodeInfo r=root();
                boolean visible=authorized(t,550) &&
                    OverlayReader.notice(r,noticeId,t+455)==Rules.RETURN && authorized(t,550);
                if(visible){
                    noticeHits++;
                    if(notice.confirm(noticeId,Rules.RETURN,t)){
                        AccessibilityNodeInfo fresh=root();
                        if(fresh!=null && fresh.getWindowId()==noticeId &&
                            Overlay.MANGO.contentEquals(String.valueOf(fresh.getPackageName())) &&
                            authorized(t,630) && clock()-noticeStart<=2900 &&
                            performGlobalAction(GLOBAL_ACTION_BACK)){
                            promo++;matches++;source=4;actionKey=Rules.RETURN;saveAction();
                        }
                        cancelChecks();return;
                    }
                }else notice.clear();
                timers.postDelayed(this,335);
            }catch(RuntimeException e){error=-8;cancelChecks();}
        }
    };
    private final Runnable inspect=this::inspectNow;
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(!current() || prepared==0)return;
            inspectNow();
            if(current() && prepared!=0)timers.postDelayed(this,started==0?(clock()-prepared<5000?420:950):(clock()-started<6600?720:1200));
        }
    };
    private void inspectNow(){
        try{inspectWindow();}
        catch(RuntimeException unavailable){error=-7;cancelChecks();}
    }
    private void inspectWindow(){
        long now=clock();
        if(!current() || prepared==0)return;
        if(now-prepared>18500 || (started!=0 && now-started>=15000) || requests>=2){
            cancelChecks();return;
        }
        if(now-lastCheck<345 || pending || (lastPress!=0 && now-lastPress<1590))return;
        if(kind!=0 && frames>0 && frames<15 && pace.waitMs(now)>0){
            held++;retrySoon(pace.next(now,lastCheck));return;
        }
        lastCheck=now;
        AccessibilityNodeInfo root=root();
        if(!authorized(now,650))return;
        if(root==null){semantic.clear();visual.clear();noRoot++;rootMiss++;return;}
        if(!pkg.contentEquals(String.valueOf(root.getPackageName()))){
            otherRoot++;
            if(started!=0 || !armed && now-prepared>2300)cancelChecks();
            return;
        }
        int id=root.getWindowId();
        if(id<0){badWindow++;return;}
        if(started==0)started=now;
        if(window!=id && (window<0 || (now-started<4700 && requests==0) ||
            (kind==1 && armed && seenId==id && (entry(seenState)||seenState.equals("android.widget.FrameLayout"))))){
            window=id;semantic.clear();visual.clear();lastFrame=null;
        }
        if(id!=window){badWindow++;cancelChecks();return;}
        checks++;readable++;
        int w=getResources().getDisplayMetrics().widthPixels,h=getResources().getDisplayMetrics().heightPixels;
        displayW=w;displayH=h;root.getBoundsInScreen(windowBounds);
        if(!windowBounds.intersect(0,0,w,h))windowBounds.set(0,0,w,h);
        if(!visual.waiting(id,now))panelBounds.setEmpty();
        // Confirm a positive visual match against a fresh target window first.
        // A second tree walk may block on a busy client and outlive the prompt.
        if(kind!=0 && visual.waiting(id,now) && frames<15 && now-started<14600){
            captureHint(id,now);return;
        }
        readDeadline=now+(kind==0?635:kind==2?185:135);
        // Some launch overlays express the key as a drawable between short
        // TextViews. Match the dedicated control IDs, not the advertised item.
        if(kind==2 && armed && requests==0){
            int key=OverlayReader.launch(root,id,readDeadline);
            if(!authorized(now,650))return;
            if(key!=0){
                foundControl++;visual.clear();
                if(firstHintMs<0)firstHintMs=(int)(now-prepared);
                if(semantic.confirm(id,64+4*8+key,now))act(id,4,now,key,3);
                else retrySoon(390);
                return;
            }
        }
        List<Part> hints=new ArrayList<>();
        boolean[] hasAd={false};int[] n={0};
        collect(root,0,n,hints,w,h,hasAd);
        if(!authorized(now,650))return;
        for(Part t:hints){
            if(Rules.clickable(pkg,t.text,hasAd[0] && (t.centerY<h*.27f || t.centerY>h*.75f)) && t.node.isEnabled() && t.node.isClickable()){
                if(click(t.node,id,now,t.text,hasAd[0]))return;
            }
        }
        if(Rules.remoteType(pkg)!=0 && (kind==1 || armed)){
            int token=HintRows.token(pkg,hints,w,h,stage,now,started,lastPress);
            int instruction=token&7,area=token>>>3;
            if(instruction!=0){
                visual.clear();
                if(firstHintMs<0)firstHintMs=(int)(now-prepared);
                if(semantic.confirm(id,token,now))
                    act(id,area,now,instruction,1);
                else retrySoon(385);
                return;
            }
        }
        semantic.clear();
        if(kind!=0 && frames<15 && now-started<14600)captureHint(id,now);
    }
    private static int keyFor(int instruction){
        if(instruction==Rules.RIGHT)return GLOBAL_ACTION_DPAD_RIGHT;
        if(instruction==Rules.CONFIRM)return GLOBAL_ACTION_DPAD_CENTER;
        if(instruction==Rules.RETURN)return GLOBAL_ACTION_BACK;
        return -1;
    }
    private boolean safe(int id,long when){
        if(!authorized(when,650) || prepared==0 || started==0 || clock()-started>15100 || !Targets.accepts(pkg))return false;
        AccessibilityNodeInfo fresh=root();
        return authorized(when,650) && fresh!=null && id==window && fresh.getWindowId()==id && pkg.equals(String.valueOf(fresh.getPackageName()));
    }
    private boolean click(AccessibilityNodeInfo node,int id,long now,String expected,boolean adVisible){
        if(requests>0 || !safe(id,now) || !refresh(node) || !authorized(now,650) || node.getWindowId()!=id ||
            !pkg.contentEquals(String.valueOf(node.getPackageName())) || !node.isVisibleToUser())return false;
        String s=label(node);
        if(!expected.equals(s) || !node.isClickable() || !node.isEnabled() ||
            !Rules.clickable(pkg,s,adVisible) || !authorized(now,650))return false;
        matches++;requests++;
        if(authorized(now,650) && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)){source=5;saveAction();}
        cancelChecks();return true;
    }
    private void act(int id,int zone,long when,int instruction,int method){
        if((stage&zone)!=0 || requests>=2 || !safe(id,when))return;
        if(!Rules.supports(pkg,instruction))return;
        int action=keyFor(instruction);
        if(action<0)return;
        matches++;requests++;stage|=zone;lastPress=clock();
        if(authorized(when,650) && performGlobalAction(action)){
            source=method;actionKey=instruction;saveAction();
            if(method==2 && instruction==Rules.RIGHT && zone==2){
                pressedWindow=id;pressedFrame=lastFrame;
            }
            if(kind==2 && armed && action==GLOBAL_ACTION_DPAD_CENTER)mangoSkip=clock();
        }
        if(kind!=1 || zone==1 || requests>=2)cancelChecks();
    }
    private void saveAction(){
        if(prepared!=0 && actionMs<0)actionMs=(int)(clock()-prepared);
        prefs.edit().putInt("sent",prefs.getInt("sent",0)+1).apply();
    }
    private void retrySoon(long delay){
        if(!current() || prepared==0 || pending || requests>=2)return;
        timers.removeCallbacks(inspect);
        timers.postDelayed(inspect,Math.max(25,delay));
    }
    private void captureHint(int id,long scan){
        if(pending || kind==0 || frames>=15 || !authorized(scan,650))return;
        long t=clock();
        if(pace.waitMs(t)>0){
            held++;retrySoon(pace.next(t,lastCheck));return;
        }
        if(id<0 || id!=window || !authorized(scan,650))return;
        final Rect mainBounds=new Rect(windowBounds), region=new Rect(panelBounds);
        final int sw=displayW,sh=displayH;
        final long now=clock();
        if(now-started>=14600 || !authorized(scan,650))return;
        int sid=session,signal=seenWindow;frames++;pending=true;
        pace.sent(now);
        try{
            takeScreenshotOfWindow(id,Lane.completion,new TakeScreenshotCallback(){
                public void onFailure(int code){
                    if(sid!=session || !current())return;
                    pending=false;visual.clear();if(signal!=windowSignals)return;error=code;
                    if(code==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT){
                        rateErrors++;pace.limited(clock());
                        if(frames<15)retrySoon(pace.next(clock(),lastCheck));
                    }else if(code==ERROR_TAKE_SCREENSHOT_SECURE_WINDOW || code==ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS)cancelChecks();
                }
                public void onSuccess(ScreenshotResult result){
                    try(HardwareBuffer buf=result.getHardwareBuffer()){
                        if(sid!=session || !current())return;
                        if(signal!=windowSignals || id!=window || !authorized(now,460)){
                            pending=false;discarded++;visual.clear();return;
                        }
                        PromptFrame frame=PromptFrame.locate(buf.getWidth(),buf.getHeight(),sw,sh,
                            mainBounds.left,mainBounds.top,mainBounds.width(),mainBounds.height(),
                            region.left,region.top,region.width(),region.height());
                        if(frame==null){error=-2;cancelChecks();return;}
                        if(!frame.same(lastFrame))visual.clear();
                        lastFrame=frame;
                        if(frame.partial(sw,sh))partial++;
                        Bitmap hw=Bitmap.wrapHardwareBuffer(buf,result.getColorSpace());
                        if(hw==null){pending=false;visual.clear();return;}
                        try{new HintCrop(kind,frame,part->finishCrop(sid,signal,id,now,part)).draw(hw,Lane.completion);}
                        catch(RuntimeException ex){if(!hw.isRecycled())hw.recycle();throw ex;}
                    }catch(RuntimeException ex){if(sid==session){pending=false;visual.clear();error=-3;}}
                }
            });
            // Include any queueing time in the framework call itself.
            pace.sent(clock());
        }catch(RuntimeException ex){pending=false;visual.clear();error=-4;}
    }
    private void finishCrop(int sid,int signal,int id,long now,Bitmap copy){
        if(sid!=session || !current())return;
        pending=false;
        if(signal!=windowSignals){visual.clear();return;}
        try{analyze(id,now,copy);}
        catch(RuntimeException disconnected){error=-9;cancelChecks();}
    }
    private void analyze(int id,long now,Bitmap copy){
        if(copy==null){visual.clear();missedCrop++;error=-5;return;}
        if(id!=window || !authorized(now,600)){discarded++;visual.clear();return;}
        int zone=0;
        try{
            snapshots++;acceptedFrames++;
            if(kind==1){
                // Reuse at most two of the existing checks after a lower hint.
                // Observing its disappearance does not request another frame
                // or resend a key. A persistent hint must never count twice.
                boolean follow=pressedWindow==id && pressedFrame!=null && pressedFrame.same(lastFrame)
                    && afterRight+stillVisible<2;
                if((stage&2)==0 || follow){
                    if(lower==null)lower=new int[Match.w(2)*Match.h(2)];
                    int v=measure(copy,2,lower);bottom=Math.max(bottom,v);
                    if(follow){
                        if(Match.valid(v)){stillVisible++;visual.clear();return;}
                        afterRight++;
                    }else if(Match.valid(v))zone=2;
                }
                if(zone==0 && (stage&1)==0){
                    if(upper==null)upper=new int[Match.w(1)*Match.h(1)];
                    int v=measure(copy,1,upper);top=Math.max(top,v);
                    if(Match.valid(v))zone=1;
                }
            }else if(kind==2 || kind==3){
                if(other==null)other=new int[Match.w(3)*Match.h(3)];
                int v=measure(copy,3,other);score=Math.max(score,v);
                if(v>=84)zone=4;
            }
        }catch(RuntimeException ex){visual.clear();error=-6;return;}
        finally{
            if(upper!=null)Arrays.fill(upper,0);if(lower!=null)Arrays.fill(lower,0);if(other!=null)Arrays.fill(other,0);
        }
        if(zone==0)visual.clear();
        else {
            if(firstHintMs<0)firstHintMs=(int)(now-prepared);
            int instruction=Rules.remoteType(pkg);
            if(visual.confirm(id,zone*8+instruction,now))act(id,zone,now,instruction,2);
            else if(frames<15)retrySoon(pace.next(clock(),lastCheck));
        }
    }
    private int measure(Bitmap b,int zone,int[] pix){
        int w=Match.w(zone),h=Match.h(zone);
        b.getPixels(pix,0,w,0,zone==2?Match.h(1):0,w,h);
        if(zone==3)return Match.instruction(pix,kind);
        return lastFrame==null?0:Match.score(pix,zone,lastFrame.width,lastFrame.height);
    }
    private static final class Part extends HintRows.Part{
        final AccessibilityNodeInfo node;
        Part(String s,Rect r,AccessibilityNodeInfo n){
            super(s,r.left,r.right,r.centerY(),r.height());
            node=n;
        }
    }
    private static String label(AccessibilityNodeInfo n){
        String s=Rules.normalize(n.getText());return s.isEmpty()?Rules.normalize(n.getContentDescription()):s;
    }
    private void collect(AccessibilityNodeInfo n,int depth,int[] count,List<Part> list,int w,int h,boolean[] ad){
        if(clock()>readDeadline||!authorized(lastCheck,650)||n==null||n.getWindowId()!=window||depth>20||count[0]++>=168||list.size()>=30||!pkg.contentEquals(String.valueOf(n.getPackageName()))||n.isPassword()||n.isEditable())return;
        if(n.isVisibleToUser()){
            Rect r=new Rect();n.getBoundsInScreen(r);
            if(kind!=0 && armed && (panelBounds.isEmpty() || panelBounds.contains(r)) && r.width()>=w/3 && r.height()>=h/4 &&
               r.width()<=w && r.height()<=h && windowBounds.contains(r)){
                String view=n.getViewIdResourceName();
                if(view!=null && (view.equals(pkg+":id/boot_ad_layout") ||
                    view.equals(pkg+":id/boot_ad_container") || view.equals(pkg+":id/ad_float") ||
                    view.equals(pkg+":id/splash_ad_container") || view.equals(pkg+":id/ad_popup_layout")))
                    panelBounds.set(r);
            }
            boolean corner=(r.centerY()<h*.27f && r.centerX()>w*.56f) ||
                (r.centerY()>h*.75f && (r.centerX()<w*.40f||r.centerX()>w*.65f));
            // Retain the complete row in a verified launch panel, including
            // surrounding words that can turn a hint into an offer.
            boolean inline=armed && !panelBounds.isEmpty() && panelBounds.contains(r);
            if(n.isEnabled() && !r.isEmpty() && r.height()<=h/6 && r.width()<=w*.42f &&
               windowBounds.contains(r) && (corner || inline)){
                String s=label(n);
                if(!s.isEmpty() && s.length()<=32){
                    if(corner && s.matches("^广告[0-9]{0,2}(秒|s)?$"))ad[0]=true;
                    list.add(new Part(s,r,n));
                }
            }
        }
        for(int i=0;i<n.getChildCount() && count[0]<168 && list.size()<30;i++){
            if(clock()>readDeadline || !authorized(lastCheck,650))return;
            long t=clock();
            AccessibilityNodeInfo child=n.getChild(i,0);
            long d=clock()-t;
            if(d>=650)slowReads++;
            if(d>maxChildMs)maxChildMs=d;
            if(clock()>readDeadline || !authorized(lastCheck,650))return;
            collect(child,depth+1,count,list,w,h,ad);
        }
    }
    private String lastPkg="";
    private long lastStop;
    private void cancelChecks(){
        tracking.set(false);
        notice.clear();noticeId=-1;noticeStart=0;noticeSamples=0;
        lastFrame=pressedFrame=null;pressedWindow=-1;windowBounds.setEmpty();panelBounds.setEmpty();
        if(prepared>0){lastPkg=pkg;lastStop=clock();}
        timers.removeCallbacksAndMessages(null);promoPending=false;prepared=0;started=0;pkg="";pending=false;armed=false;session++;
        visual.clear();semantic.clear();
        upper=lower=other=null;
    }
    @Override public void onInterrupt(){if(running==this)endRoute();abort();}
    @Override public void onDestroy(){if(running==this){endRoute();running=null;}abort();super.onDestroy();}
    @Override protected void dump(FileDescriptor fd, PrintWriter w,String[] args){
        w.println("active="+active()+exits.stats()+" sidebar="+tabReads+"/"+tabRoots+"/"+tabHits+"/"+tabFocused+"/"+tabDone+" tracking="+tracking.active()+" trackingErrors="+tracking.failures()+
            " shots="+frames+" scanned="+acceptedFrames+" rootMiss="+rootMiss+" stale="+discarded+
            " afterRight="+afterRight+" stillVisible="+stillVisible+" partial="+partial+" controls="+foundControl+" noticeHits="+noticeHits+" source="+source+" keyType="+actionKey+" readable="+readable+" events="+events+" idleContent="+idleContent+" watching="+(current() && prepared!=0)+" frames="+snapshots+
            " maxRootMs="+maxRootMs+" maxChildMs="+maxChildMs+" maxRefreshMs="+maxRefreshMs+" slowReads="+slowReads+" cacheOff="+cacheOff+
            " intervalDenied="+rateErrors+" deferred="+held+" hintMs="+firstHintMs+" actionMs="+actionMs+
            " err="+error+" top="+top+" bottom="+bottom+" score="+score+" checks="+checks+
            " begins="+begins+" noRoot="+noRoot+" otherRoot="+otherRoot+" blocked="+blocked+
            " badWindow="+badWindow+" homeStops="+homeStops+" cropsFailed="+missedCrop+" promo="+promo+" matched="+matches+" keys="+(prefs==null?0:prefs.getInt("sent",0))+" route="+routeEvents+"/"+routeRedirects+"/"+routeHomes+"/"+route.item());
    }
}
