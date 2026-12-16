package tv.c3s.guide.home;

import tv.c3s.guide.forecast.CityBook;

import android.app.Activity;
import android.os.*;
import android.content.*;
import android.content.pm.LauncherApps;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public final class Home extends Activity {
    // Visible icon decoding can overlap on a TV with at least four cores. Leave room for
    // input and RenderThread. Weather, wallpaper and hidden icons share one quiet worker.
    private static ExecutorService lane(String name,boolean background){
        int width=background || Runtime.getRuntime().availableProcessors()<4?1:2;
        java.util.concurrent.atomic.AtomicInteger next=new java.util.concurrent.atomic.AtomicInteger();
        ThreadPoolExecutor queue=new ThreadPoolExecutor(width,width,6,TimeUnit.SECONDS,new LinkedBlockingQueue<>(),
            r->new Thread(()->{
                if(background)android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                r.run();
            },name+"-"+next.incrementAndGet()));
        queue.allowCoreThreadTimeOut(true);
        return queue;
    }
    private final ExecutorService worker=lane("visible-tiles",false),extras=lane("home-extras",true);
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final List<Library.Tile> tiles=new ArrayList<>();
    private final List<ToolButton> buttons=new ArrayList<>();
    private Library.Tile transfer;
    // Created only after the user is unlocked, together with the normal desktop.
    private Library.Origins origins;
    private static final int WATCH=-6;
    private static java.lang.ref.WeakReference<Home> self=new java.lang.ref.WeakReference<>(null);
    private static final int ROW=5, PAGE=15;
    private final Set<String> dirty=new LinkedHashSet<>();
    private final List<Card> cards=new ArrayList<>(PAGE);
    private final List<Card> favorites=new ArrayList<>(ROW), more=new ArrayList<>(PAGE);
    private FrameLayout root,favoriteLayer,moreLayer;
    private Atmosphere backdrop;
    private TextView clock,day,subtitle;
    private boolean laidOut,wallpaperStarted,expanded;
    // Direct Boot: while the user is still locked (credential storage unavailable),
    // onCreate builds only the LockedScreen. All desktop state stays inert until
    // ACTION_USER_UNLOCKED / onResume confirms isUserUnlocked().
    private boolean normal,resumed,unlocking;
    private Bundle pendingState;
    private LockedScreen lockedScreen;
    // The locked screen fades out over the freshly built desktop once, after unlock.
    private View lockedFade;
    private int lockedFades;
    // Preview of the locked screen on an unlocked device (never during a real lock).
    private LockedScreen previewScreen;
    private boolean previewing;
    static final String PREVIEW_LOCKED="tv.c3s.guide.home.preview_locked";
    static final long PREVIEW_MS=8000,FADE_MS=320;
    private final Runnable endPreview=this::finishPreview;
    private BroadcastReceiver unlockReceiver;
    private boolean unlockReceiverRegistered;
    private WeatherView weather;
    private SkyClient climate;
    private static final String[] DAYS={"周一","周二","周三","周四","周五","周六","周日"};
    private static String digits(int n){return n<10?"0"+n:Integer.toString(n);}
    private final TextPaint tileText=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint tilePaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    // A press arriving between window focus and the initial asynchronous package query
    // should not disappear. Never carry one over to another window or a later visit.
    private final int[] pending=new int[8];
    private int pendingCount;
    private long pendingSince;
    private void discardEarly(){pendingCount=0;}
    private void early(int key,boolean ok){
        long now=SystemClock.uptimeMillis();
        if(now-pendingSince>450)discardEarly();
        if(pendingCount!=0 && pending[pendingCount-1]==KeyEvent.KEYCODE_DPAD_CENTER){
            if(ok)return;
            pendingCount--;
        }
        if(pendingCount==0)pendingSince=now;
        if(pendingCount==pending.length){discardEarly();return;}
        pending[pendingCount++]=ok?KeyEvent.KEYCODE_DPAD_CENTER:key;
    }
    private void deliverEarly(){
        int n=pendingCount;discardEarly();
        if(n==0 || !awake || isFinishing() || !hasWindowFocus() || cards.isEmpty()
           || !dirty.isEmpty() || refreshAll || SystemClock.uptimeMillis()-pendingSince>450)return;
        for(int i=0;i<n;i++){
            int k=pending[i];
            if(k==KeyEvent.KEYCODE_DPAD_CENTER){
                if(focus>=0 && focus<cards.size() && cards.get(focus).isFocused())activate(focus);
            }else arrow(k);
        }
    }
    private volatile long quietAfter;
    private boolean priming;
    private int hiddenSequence;
    private final Runnable releaseOpen=this::cancelOpen;
    private Bitmap wallpaper;
    private float scale;
    private boolean awake,opening,loading,refreshAll=true;
    private volatile int artGeneration;
    private int focus=0,page,backFrom=0,firstCount=0;
    private int fullQueries,packageQueries,decoded;

    private void packageChanged(String pkg){
        if(isDestroyed() || pkg==null || pkg.isEmpty() || getPackageName().equals(pkg))return;
        dirty.add(pkg);
        if(awake){ui.removeCallbacks(update);ui.postDelayed(update,320);}
    }
    private final BroadcastReceiver changedPackages=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(i.getData()==null)return;
            if(Intent.ACTION_PACKAGE_REMOVED.equals(i.getAction()) && i.getBooleanExtra(Intent.EXTRA_REPLACING,false))return;
            packageChanged(i.getData().getSchemeSpecificPart());
        }
    };
    // Android can defer context-registered broadcasts while the launcher is cached.
    // Merge launcher callbacks into the same package-scoped refresh on the UI thread.
    private LauncherApps launcherApps;
    private final LauncherApps.Callback changes=new LauncherApps.Callback(){
        private boolean own(UserHandle user){return android.os.Process.myUserHandle().equals(user);}
        @Override public void onPackageAdded(String p,UserHandle u){if(own(u))packageChanged(p);}
        @Override public void onPackageChanged(String p,UserHandle u){if(own(u))packageChanged(p);}
        @Override public void onPackageRemoved(String p,UserHandle u){if(own(u))packageChanged(p);}
        @Override public void onPackagesAvailable(String[] packages,UserHandle user,boolean replacing){
            if(own(user))for(String p:packages)packageChanged(p);
        }
        @Override public void onPackagesUnavailable(String[] packages,UserHandle user,boolean replacing){
            if(!replacing && own(user))for(String p:packages)packageChanged(p);
        }
        @Override public void onPackagesSuspended(String[] packages,UserHandle user){
            onPackagesUnavailable(packages,user,false);
        }
        @Override public void onPackagesUnsuspended(String[] packages,UserHandle user){
            onPackagesAvailable(packages,user,false);
        }
    };
    private final Runnable update=this::load;
    private final Runnable prime=this::primeMore;
    private final Runnable updateTime=new Runnable(){
        @Override public void run(){
            if(!awake)return;
            LocalDateTime now=LocalDateTime.now();
            String hh=digits(now.getHour())+":"+digits(now.getMinute());
            String dd=now.getMonthValue()+"月"+now.getDayOfMonth()+"日  "+DAYS[now.getDayOfWeek().getValue()-1];
            if(!hh.contentEquals(clock.getText()))clock.setText(hh);
            if(!dd.contentEquals(day.getText()))day.setText(dd);
            climate.pulse();
            ui.postDelayed(this,60200-(System.currentTimeMillis()%60000));
        }
    };
    private final Runnable lockedTick=new Runnable(){
        @Override public void run(){
            if(normal || !resumed || lockedScreen==null)return;
            updateLockedClock();
            ui.removeCallbacks(this);
            ui.postDelayed(this,lockedDelay());
        }
    };
    private static long lockedDelay(){
        return Math.max(1000L,30000L-(System.currentTimeMillis()%30000L));
    }
    // Robolectric can have no UserManager service. A missing service is treated
    // as locked; never fall through to the normal desktop on an uncertain state.
    static boolean isUserUnlocked(UserManager manager){
        if(manager==null)return false;
        try{return manager.isUserUnlocked();}
        catch(RuntimeException failed){return false;}
    }
    private boolean isUserUnlocked(){
        try{return isUserUnlocked(getSystemService(UserManager.class));}
        catch(RuntimeException failed){return false;}
    }
    private void updateLockedClock(){
        LockedScreen view=lockedScreen;
        if(view==null)return;
        LocalDateTime now=LocalDateTime.now();
        view.setTime(digits(now.getHour())+":"+digits(now.getMinute()),now.getMonthValue(),now.getDayOfMonth(),now.getDayOfWeek().getValue());
    }
    private void scheduleLockedClock(){
        if(normal || !resumed || lockedScreen==null)return;
        ui.removeCallbacks(lockedTick);
        updateLockedClock();
        ui.postDelayed(lockedTick,lockedDelay());
    }
    private void createLockedScreen(){
        lockedScreen=new LockedScreen(this);
        setContentView(lockedScreen);
        lockedScreen.startMotion();
        updateLockedClock();
    }
    private static void detach(View v){
        if(v!=null && v.getParent() instanceof ViewGroup)((ViewGroup)v.getParent()).removeView(v);
    }
    private void clearLockedFade(){
        View v=lockedFade;lockedFade=null;
        if(v==null)return;
        v.animate().cancel();
        detach(v);
    }
    /** Lay the locked screen over the freshly built desktop and fade it out once. */
    private void fadeLockedAway(View overlay){
        if(overlay==null)return;
        clearLockedFade();
        detach(overlay);
        if(overlay instanceof LockedScreen)((LockedScreen)overlay).stopMotion();
        ViewGroup content=findViewById(android.R.id.content);
        if(content==null || isFinishing() || isDestroyed())return;
        overlay.setAlpha(1f);
        overlay.setClickable(false);overlay.setFocusable(false);
        content.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        lockedFade=overlay;lockedFades++;
        overlay.animate().alpha(0f).setDuration(FADE_MS)
            .setInterpolator(new android.view.animation.DecelerateInterpolator())
            .withEndAction(()->{if(lockedFade==overlay){lockedFade=null;detach(overlay);}})
            .start();
    }
    // Preview is honored only for an explicit component start that carries the extra and
    // was launched by this package itself or by adb shell. Other apps cannot trigger it.
    static boolean previewAllowed(Intent i,String launchedFrom,String ownPackage,boolean debuggable){
        if(i==null || !i.getBooleanExtra(PREVIEW_LOCKED,false))return false;
        if(i.getComponent()==null)return false;
        if(debuggable)return true;
        if(launchedFrom==null)return false;
        return launchedFrom.equals(ownPackage) || launchedFrom.equals("com.android.shell");
    }
    private boolean previewRequested(Intent i){
        try{
            String from=null;
            try{from=getLaunchedFromPackage();}catch(RuntimeException ignored){}
            boolean debuggable=(getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0;
            return previewAllowed(i,from,getPackageName(),debuggable);
        }catch(RuntimeException failed){return false;}
    }
    private void startPreview(){
        if(!normal || previewing || isFinishing() || isDestroyed())return;
        ViewGroup content=findViewById(android.R.id.content);
        if(content==null)return;
        clearLockedFade();
        LockedScreen v=new LockedScreen(this,wallpaper);
        v.setPreview(true);
        LocalDateTime now=LocalDateTime.now();
        v.setTime(digits(now.getHour())+":"+digits(now.getMinute()),now.getMonthValue(),now.getDayOfMonth(),now.getDayOfWeek().getValue());
        v.setAlpha(0f);
        content.addView(v,new FrameLayout.LayoutParams(-1,-1));
        previewScreen=v;previewing=true;
        v.startMotion();
        v.animate().alpha(1f).setDuration(200).start();
        ui.removeCallbacks(endPreview);
        ui.postDelayed(endPreview,PREVIEW_MS);
    }
    private void finishPreview(){
        if(!previewing)return;
        previewing=false;
        ui.removeCallbacks(endPreview);
        LockedScreen v=previewScreen;previewScreen=null;
        if(v!=null){v.animate().cancel();fadeLockedAway(v);}
    }
    private void registerUnlockReceiver(){
        if(unlockReceiverRegistered || unlockReceiver!=null)return;
        BroadcastReceiver receiver=new BroadcastReceiver(){
            @Override public void onReceive(Context context,Intent intent){
                if(intent!=null && Intent.ACTION_USER_UNLOCKED.equals(intent.getAction()))
                    transitionToNormal();
            }
        };
        unlockReceiver=receiver;
        IntentFilter filter=new IntentFilter(Intent.ACTION_USER_UNLOCKED);
        try{
            registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
            unlockReceiverRegistered=true;
        }catch(RuntimeException failed){
            unlockReceiver=null;
        }
    }
    private void unregisterUnlockReceiver(){
        BroadcastReceiver receiver=unlockReceiver;
        unlockReceiver=null;
        unlockReceiverRegistered=false;
        if(receiver==null)return;
        try{unregisterReceiver(receiver);}catch(RuntimeException ignored){}
    }
    private void transitionToNormal(){
        if(normal || unlocking || isFinishing() || isDestroyed())return;
        if(!isUserUnlocked())return;
        unlocking=true;
        try{
            unregisterUnlockReceiver();
            ui.removeCallbacks(lockedTick);
            LockedScreen overlay=lockedScreen;
            lockedScreen=null;
            Bundle state=pendingState;
            pendingState=null;
            initializeNormal(state);
            // The locked screen already rendered the same landscape; reuse it so the
            // desktop shows its wallpaper immediately instead of rendering it twice.
            if(overlay!=null && overlay.wallpaper()!=null && wallpaper==null){wallpaper=overlay.wallpaper();wallpaperStarted=true;}
            if(resumed && normal)resumeNormal();
            fadeLockedAway(overlay);
        }finally{
            unlocking=false;
        }
    }
    private int px(float n){return Math.round(scale*n);}
    private FrameLayout.LayoutParams at(float x,float y,float w,float h){
        FrameLayout.LayoutParams a=new FrameLayout.LayoutParams(px(w),px(h));
        a.leftMargin=px(x);a.topMargin=px(y);return a;
    }
    private TextView text(int size,int color,boolean medium,int gravity){
        TextView t=new TextView(this);t.setTextSize(0,px(size));t.setTextColor(color);
        t.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL|gravity);t.setSingleLine(true);
        t.setIncludeFontPadding(false);t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        self=new java.lang.ref.WeakReference<>(this);
        if(!isUserUnlocked()){
            pendingState=state;
            createLockedScreen();
            registerUnlockReceiver();
            // Registration and the first check are not atomic. Re-check after
            // registering so an unlock in between cannot leave us locked forever.
            if(isUserUnlocked())transitionToNormal();
            return;
        }
        initializeNormal(state);
        if(previewRequested(getIntent()))startPreview();
    }
    private void initializeNormal(Bundle state){
        normal=true;
        origins=new Library.Origins();
        // Package-manager work can overlap view creation. Only its result touches views.
        load(true);
        tileText.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        tileText.setTextSize(26);tileText.setTextAlign(Paint.Align.CENTER);
        tileText.setShadowLayer(7,0,2,0x66000000);
        scale=Math.min(getResources().getDisplayMetrics().widthPixels/1920f,getResources().getDisplayMetrics().heightPixels/1080f);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        root=new FrameLayout(this);root.setClipChildren(false);root.setClipToPadding(false);
        backdrop=new Atmosphere();root.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        clock=text(94,0xfff8faff,false,Gravity.START);clock.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));clock.setLetterSpacing(-.045f);clock.setShadowLayer(px(12),0,px(2),0x36000000);root.addView(clock,at(99,47,344,122));
        day=text(28,0xeff4f7ff,false,Gravity.START);day.setShadowLayer(px(7),0,1,0x44000000);root.addView(day,at(105,157,400,50));
        subtitle=text(23,0xffcedae9,false,Gravity.CENTER);root.addView(subtitle,at(610,982,700,50));
        weather=new WeatherView(this);
        weather.setOnClickListener(v->activate(-5));
        weather.setOnFocusChangeListener((v,on)->{
            if(on && laidOut)focus=-5;
            if(!on)collapseWeather();
            weather.invalidate();
        });
        root.addView(weather,at(348,49,1036,218));
        climate=new SkyClient(this,extras,(data,busy)->weather.update(data,busy,climate.selected(),climate.name()));
        favoriteLayer=layer();
        moreLayer=layer();
        setContentView(root);
        for(int n=0;n<5;n++){
            final int id=n==4?WATCH:n-4;
            final String name=new String[]{"更多应用","传应用","开屏助手","系统设置","影视直达"}[n];
            ToolButton t=new ToolButton(n);
            t.setFocusable(true);t.setClickable(true);t.setContentDescription(name);
            t.setOnClickListener(v->activate(id));
            TextView label=t.label;
            label.setShadowLayer(px(6),0,1,0xaa000000);label.setText(name);label.setAlpha(0);
            t.setOnFocusChangeListener((v,f)->{
                if(f && laidOut)focus=id;
                if(f)label.setText(id==-4&&page!=0?"返回常用":name);
                label.setAlpha(f && id!=WATCH?1:0);
                t.invalidate();
                t.setScaleX(f?1.06f:1f);t.setScaleY(f?1.06f:1f);
            });
            buttons.add(t);
            root.addView(t,at(1417+109*(n==4?0:n),71,78,78));
            root.addView(label,at(1396+109*(n==4?0:n),155,120,40));
        }
        bindTransfer();
        IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_PACKAGE_ADDED);f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addDataScheme("package");
        registerReceiver(changedPackages,f,Context.RECEIVER_NOT_EXPORTED);
        try{
            launcherApps=getSystemService(LauncherApps.class);
            if(launcherApps!=null)launcherApps.registerCallback(changes,ui);
        }catch(RuntimeException unavailable){launcherApps=null;}
        if(state!=null){page=state.getInt("page");focus=state.getInt("focus");}
    }
    private void wallpaper(){
        if(!normal || wallpaperStarted)return;
        wallpaperStarted=true;
        extras.execute(()->{
            try{
                Bitmap b=Horizon.render();
                if(b!=null)b.prepareToDraw();
                ui.post(()->{if(!isDestroyed() && normal && backdrop!=null){wallpaper=b;backdrop.invalidate();}});
            }catch(RuntimeException ignored){}
        });
    }
    private static final int CITY_PICK=51;
    private boolean choosing;
    private void cityMenu(){
        if(choosing)return;
        choosing=true;
        collapseWeather();SkipService.stopWatching();
        try{startActivityForResult(new Intent(this,Cities.class).putExtra("current",climate.selected()),CITY_PICK);}
        catch(RuntimeException failure){choosing=false;toast("暂时无法打开城市列表");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==CITY_PICK){
            choosing=false;
            if(result==RESULT_OK && data!=null){
                climate.choose(data.getIntExtra("key",CityBook.ASK),data.getStringExtra("name"));
                move(-5);
            }
        }
    }
    private void toggleWeather(){
        expanded=!expanded;
        weather.expand(expanded);
        climate.details(expanded);
    }
    private void collapseWeather(){if(expanded)toggleWeather();}
    private FrameLayout layer(){
        FrameLayout pane=new FrameLayout(this);
        pane.setClipChildren(false);
        pane.setClipToPadding(false);
        pane.setVisibility(View.INVISIBLE);
        root.addView(pane,new FrameLayout.LayoutParams(-1,-1));
        return pane;
    }
    @Override protected void onSaveInstanceState(Bundle out){if(normal){out.putInt("page",page);out.putInt("focus",focus);}super.onSaveInstanceState(out);}
    private void reload(){
        refreshAll=true;
        load();
    }
    private void load(){load(false);}
    private void load(boolean creating){
        if(!normal)return;
        if((!awake && !creating) || loading || (!refreshAll && dirty.isEmpty()))return;
        final List<Library.Tile> previous=new ArrayList<>(tiles);
        final Set<String> delta=refreshAll?null:new LinkedHashSet<>(dirty);
        dirty.clear();refreshAll=false;loading=true;
        final Library.Origins next=delta==null?new Library.Origins():new Library.Origins(origins);
        if(delta==null)fullQueries++;else packageQueries+=delta.size();
        worker.execute(()->{
            List<Library.Tile> data;
            try{data=Library.list(this,previous,delta,next);}
            catch(RuntimeException e){
                ui.post(()->{
                    if(isDestroyed())return;
                    loading=false;discardEarly();refreshAll=true;
                    if(awake)toast("暂时无法读取应用，请按刷新键重试");
                });
                return;
            }
            ui.post(()->applyTiles(data,next));
        });
    }
    // The transfer action opens the installed market. Keep its shortcut and
    // the app grid in sync with the same background package query.
    private void bindTransfer(){
        transfer=null;
        for(Library.Tile t:tiles)if(Library.STORE.equals(t.pkg)){transfer=t;break;}
        ToolButton send=buttons.get(1),apps=buttons.get(0);
        int visible=transfer==null?View.GONE:View.VISIBLE;
        send.setVisibility(visible);send.label.setVisibility(visible);
        ToolButton watch=buttons.get(4);
        watch.setVisibility(origins.any()?View.VISIBLE:View.GONE);
        // The shortcut has a permanent name, even when another item has focus.
        watch.label.setVisibility(View.GONE);
        if(origins.any()){
            boolean five=transfer!=null;
            place(apps,1388,78);
            place(watch,1478,five?122:168);
            if(five)place(send,1612,78);
            place(buttons.get(2),five?1702:1660,78);
            place(buttons.get(3),five?1792:1752,78);
        }else{
            place(apps,transfer==null?1526:1417,78);
            if(transfer!=null)place(send,1526,78);
            place(buttons.get(2),1635,78);
            place(buttons.get(3),1744,78);
        }
    }
    private void place(ToolButton tool,int x,int width){
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)tool.getLayoutParams();
        if(lp.leftMargin==px(x) && lp.width==px(width))return;
        tool.setLayoutParams(at(x,71,width,78));
        tool.label.setLayoutParams(at(x+width/2-60,155,120,40));
    }
    private void applyTiles(List<Library.Tile> data,Library.Origins next){
        if(isDestroyed())return;
        loading=false;
        boolean changed=origins.any()!=next.any();origins=next;
        if(!tiles.equals(data) || !laidOut || changed){
            String keep=focus>=0 && focus<cards.size()?cards.get(focus).item.pkg:null;
            tiles.clear();tiles.addAll(data);firstCount=0;
            while(firstCount<ROW && firstCount<tiles.size() && Library.index(tiles.get(firstCount).pkg)>=0)firstCount++;
            if(firstCount==0)firstCount=Math.min(ROW,tiles.size());
            page=Math.max(0,Math.min(page,lastPage()));
            int wanted=focus;
            laidOut=false;
            bindTransfer();
            // A package added or removed before the selection can move it across
            // a page boundary, including the boundary between favorites and more.
            if(keep!=null)for(int i=0;i<tiles.size();i++){
                if(!keep.equals(tiles.get(i).pkg))continue;
                page=i<firstCount?0:1+(i-firstCount)/PAGE;
                wanted=i-offset(page);
                break;
            }
            if(page==0){
                for(Card c:more)if(c.item!=null && !tiles.contains(c.item))c.bind(null);
            }else bind(favorites,0);
            rebuild(wanted);
            deliverEarly();
        }
        if(refreshAll || !dirty.isEmpty())load();
    }
    private int lastPage(){return Math.max(0,(tiles.size()-firstCount+PAGE-1)/PAGE);}
    private int offset(int p){return p==0?0:firstCount+(p-1)*PAGE;}
    private int count(int p){return p==0?firstCount:Math.max(0,Math.min(PAGE,tiles.size()-offset(p)));}
    // Two small, fixed view pools. Hidden pages never accumulate as we navigate.
    private void grow(List<Card> pool,int n){
        boolean main=pool==favorites;
        FrameLayout layer=main?favoriteLayer:moreLayer;
        while(pool.size()<n){
            int i=pool.size();
            Card card=new Card(i,main);
            pool.add(card);
            layer.addView(card,at(75+354*(i%ROW),main?682:224+242*(i/ROW),354,main?258:242));
        }
    }
    private void bind(List<Card> pool,int p){
        int n=count(p),start=offset(p);
        grow(pool,n);
        for(int i=0;i<pool.size();i++){
            Card c=pool.get(i);
            c.bind(i<n?tiles.get(start+i):null);
            if(p==0)c.setTranslationX(px(177*(ROW-n)));
        }
    }
    private void rebuild(int wanted){
        boolean wasHome=favoriteLayer.getVisibility()==View.VISIBLE;
        boolean home=page==0;
        laidOut=false;
        List<Card> pool=home?favorites:more;
        bind(pool,page);
        cards.clear();
        cards.addAll(pool.subList(0,count(page)));
        favoriteLayer.setVisibility(home?View.VISIBLE:View.INVISIBLE);
        moreLayer.setVisibility(home?View.INVISIBLE:View.VISIBLE);
        if(wasHome!=home)backdrop.invalidate();
        String title=home?(lastPage()>0?"更多应用":""):lastPage()>1?"更多应用     "+page+" / "+lastPage():"";
        if(!title.contentEquals(subtitle.getText()))subtitle.setText(title);
        move(cards.isEmpty()?-4:wanted);
        laidOut=true;
        if(awake)fill();
    }
    // A single page owns at most 5 x 352x198 and 15 x 320x180 ARGB pictures.
    // Never keep a separate bitmap map or an ActivityInfo cache for old packages.
    private void fill(){
        ui.removeCallbacks(prime);
        int seq=++artGeneration;
        request(cards,seq);
        priming=page==0 && lastPage()>0 && !primed();
        if(priming)ui.postDelayed(prime,950);
    }
    private boolean primed(){
        int n=count(1);
        if(more.size()<n)return false;
        for(int i=0;i<n;i++){
            Card card=more.get(i);
            if(card.item!=tiles.get(firstCount+i)||!card.loaded)return false;
        }
        return true;
    }
    private void primeMore(){
        if(!awake || page!=0 || lastPage()<1)return;
        long remaining=quietAfter-SystemClock.uptimeMillis();
        if(remaining>0){ui.postDelayed(prime,remaining);return;}
        // Prepare the next page in rows, after the main screen is interactive.
        int n=count(1);
        grow(more,Math.min(n,more.size()+ROW));
        if(more.size()<n){ui.postDelayed(prime,65);return;}
        bind(more,1);
        priming=false;
        request(more,artGeneration);
    }
    private void request(List<Card> pool,int seq){
        for(Card card:pool){
            if(card.loaded || card.item==null)continue;
            final Library.Tile tile=card.item;
            final boolean hidden=page==0 && pool==more;
            final int sequence=hiddenSequence;
            (hidden?extras:worker).execute(()->{
                if(artGeneration!=seq || Thread.currentThread().isInterrupted())return;
                if(hidden && quietAfter>SystemClock.uptimeMillis()){
                    ui.post(()->{
                        if(!awake || isDestroyed() || page!=0 || artGeneration!=seq || sequence!=hiddenSequence || priming)return;
                        hiddenSequence++;priming=true;ui.postAtTime(prime,quietAfter);
                    });
                    return;
                }
                Bitmap b;
                try{
                    b=Library.art(this,tile,card.main);
                    if(!preparePicture(b,seq))return;
                }catch(RuntimeException ex){b=null;}
                final Bitmap picture=b;
                ui.post(()->{
                    if(isDestroyed() || artGeneration!=seq || card.item!=tile)return;
                    decoded++;
                    card.picture(picture);
                });
            });
        }
    }
    private boolean preparePicture(Bitmap bitmap,int seq){
        // Decoding may outlive the page. Do not queue an obsolete GPU upload.
        if(artGeneration!=seq || Thread.currentThread().isInterrupted())return false;
        if(bitmap!=null)bitmap.prepareToDraw();
        return artGeneration==seq;
    }
    private static boolean directFocus(View v){
        // Some TV remotes have a touchpad and can leave Home without a D-pad selection.
        if(v.isInTouchMode() && !v.isFocusableInTouchMode())v.setFocusableInTouchMode(true);
        return v.requestFocus();
    }
    private void move(int to){
        // Skip the absent shortcut from either direction. Up from column
        // three and a restored transfer selection both fall back to Apps.
        if(to==-3 && transfer==null)to=focus==-4?-2:-4;
        if(to==WATCH && !origins.any())to=-4;
        if(to==WATCH){
            if(directFocus(buttons.get(4)))focus=WATCH;
        }else if(to==-5){
            if(directFocus(weather))focus=-5;
        }else if(to<0){
            int at=Math.max(0,to+4);
            if(directFocus(buttons.get(at)))focus=at-4;
        }else if(!cards.isEmpty()){
            int at=Math.min(to,cards.size()-1);
            if(directFocus(cards.get(at)))focus=at;
        }
    }
    private void change(int to,int selected){
        if(to<0||to>lastPage())return;
        page=to;rebuild(selected);
    }
    private void arrow(int code){
        if(opening)return;
        if(focus<0){
            if(code==21){
                if(focus==WATCH)move(-4);
                else if(origins.any() && (focus==-3 || focus==-2 && transfer==null))move(WATCH);
                else move(Math.max(-5,focus-1));
            }
            if(code==22){
                if(focus==WATCH)move(transfer==null?-2:-3);
                else if(focus==-4 && origins.any())move(WATCH);
                else move(Math.min(-1,focus+1));
            }
            if(code==20)move(focus==-5?0:Math.max(0,Math.min(4,backFrom)));
            return;
        }
        int col=focus%ROW;
        if(code==19){
            if(page>0 && focus<ROW)change(page-1,(page==1?0:PAGE-ROW)+col);
            else if(focus<ROW){backFrom=col;move(col==2 && origins.any()?WATCH:col-ROW);}
            else move(focus-ROW);
        }else if(code==20){
            if((focus/5+1)*5<cards.size())move(focus+5);
            else if(page<lastPage())change(page+1,col);
        }else if(code==21 && col>0)move(focus-1);
        else if(code==22 && col<4 && focus+1<cards.size())move(focus+1);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(!normal)return super.dispatchKeyEvent(e);
        // Any key ends the preview right away; the desktop underneath is already live.
        if(previewing){if(e.getAction()==KeyEvent.ACTION_DOWN)finishPreview();return true;}
        int key=e.getKeyCode();
        boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        boolean confirm=key==KeyEvent.KEYCODE_DPAD_CENTER || key==KeyEvent.KEYCODE_ENTER || key==KeyEvent.KEYCODE_NUMPAD_ENTER;
        if(down){
            long now=SystemClock.uptimeMillis();
            quietAfter=now+950;
            climate.input();
        }
        if(down && awake && !laidOut && loading && (confirm || (key>=19 && key<=22))){
            if(!confirm || e.getRepeatCount()==0)early(key,confirm);
            return true;
        }
        if(down && key!=KeyEvent.KEYCODE_UNKNOWN)discardEarly();
        if(expanded && key==KeyEvent.KEYCODE_BACK){
            if(down && e.getRepeatCount()==0)collapseWeather();
            return true;
        }
        if(key>=19 && key<=22){
            if(down)arrow(key);
            return true;
        }
        if(key==KeyEvent.KEYCODE_BACK){
            if(down && e.getRepeatCount()==0){
                if(opening)cancelOpen();
                else if(page>0)change(0,0);
                else move(0);
            }
            return true;
        }
        if(key==KeyEvent.KEYCODE_REFRESH){
            if(down && e.getRepeatCount()==0)reload();
            return true;
        }
        if(key==KeyEvent.KEYCODE_MENU && focus==-5){
            if(down && e.getRepeatCount()==0)cityMenu();
            return true;
        }
        if(key==KeyEvent.KEYCODE_MENU || key==KeyEvent.KEYCODE_SETTINGS){
            if(down && e.getRepeatCount()==0)activate(key==KeyEvent.KEYCODE_MENU?-2:-1);
            return true;
        }
        if(confirm){
            if(down && e.getRepeatCount()==0 && (focus<0 || !cards.isEmpty()))activate(focus);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void show(Intent i){
        SkipService.stopWatching();
        if(i==null){toast("未找到该应用");return;}
        try{startActivity(i);}catch(RuntimeException ex){toast("无法打开此应用");}
    }
    @Override public void onBackPressed(){
        if(!normal)return;
        if(previewing){finishPreview();return;}
        if(expanded)collapseWeather();
        else if(opening)cancelOpen();
        else if(page>0)change(0,0);
        else move(0);
    }
    private void activate(int item){
        if(!normal || !awake || opening)return;
        if(item==WATCH){
            if(!origins.any())return;
            opening=true;discardEarly();ui.postDelayed(releaseOpen,500);
            WatchHub.background(wallpaper);
            show(new Intent(this,WatchHub.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));
            return;
        }
        if(item==-5){
            move(-5);
            if(expanded || !CityBook.enabled(climate.selected()) || !weather.hasData())cityMenu();
            else toggleWeather();
            return;
        }
        if(item==-4){if(page>0)change(0,0);else if(lastPage()>0)change(1,0);return;}
        if(item==-2){show(new Intent(this,Main.class));return;}
        if(item==-1){show(new Intent(Settings.ACTION_SETTINGS));return;}
        Library.Tile tile;
        if(item==-3)tile=transfer;
        else if(item>=0 && item<cards.size())tile=cards.get(item).item;
        else return;
        if(tile==null)return;
        final String pkg=tile.pkg;
        Intent original=!dirty.contains(pkg)?tile.launch():Library.original(this,pkg);
        if(original==null){unavailable(pkg);return;}
        // Back from the external task must target the current Home, even after
        // a previous task has brought a vendor content page to the foreground.
        if(GuardRule.kind(pkg)!=0 || Library.LIVE.equals(pkg))original.addFlags(Intent.FLAG_ACTIVITY_TASK_ON_HOME);
        opening=true;
        SkipService.prepare(pkg);
        try{
            startActivity(original);
            ui.postDelayed(releaseOpen,500);
        }catch(RuntimeException stale){
            SkipService.stopWatching();cancelOpen();unavailable(pkg);
        }
    }
    private void unavailable(String pkg){
        toast("该应用已不可用，正在刷新");dirty.add(pkg);load();
    }
    private long lastRefresh=-60000;
    private void retry(){
        if(!normal || SkipService.running!=null || SystemClock.uptimeMillis()-lastRefresh<30000)return;
        lastRefresh=SystemClock.uptimeMillis();
        Context app=getApplicationContext();
        extras.execute(()->{
            if(SkipService.running==null && app.getSharedPreferences(SkipService.PREF,0).getBoolean("active",true))
                Startup.refresh(app);
        });
    }
    private void cancelOpen(){opening=false;ui.removeCallbacks(releaseOpen);}
    // Called by SkipService when 聚好看's own launcher covers a pending category route.
    // One start: Home (clearing a stale vendor page above it in this task) plus the
    // category on top, so BACK from the category lands on this Home, not the vendor one.
    static boolean redirect(int item){
        Home h=self.get();
        Intent target=WatchHub.categoryIntent(item);
        if(h==null || target==null || !h.normal || h.isFinishing() || h.isDestroyed())return false;
        Intent home=new Intent(h,Home.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_NO_ANIMATION);
        target.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try{h.startActivities(new Intent[]{home,target});return true;}
        catch(RuntimeException unavailable){return false;}
    }
    @Override protected void onNewIntent(Intent i){
        if(!normal){
            super.onNewIntent(i);
            setIntent(i);
            return;
        }
        boolean late=i!=null && i.hasExtra("local.category.replay");
        int pendingCategory=-1;
        // A shell replay that lost the race with the in-app re-dispatch must not strand
        // the user on Home: re-open the same category once through WatchHub.
        if(late && SkipService.route.recentRedirect(SystemClock.uptimeMillis()))pendingCategory=SkipService.route.item();
        super.onNewIntent(i);setIntent(i);discardEarly();cancelOpen();collapseWeather();SkipService.stopWatching();
        if(pendingCategory>=2 && pendingCategory<=4){
            Intent target=WatchHub.categoryIntent(pendingCategory);
            if(target!=null)try{startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));}catch(RuntimeException ignored){}
        }
        if(previewRequested(i))startPreview();
        if(!tiles.isEmpty() && page!=0)change(0,0);
        else if(focus<0 && !cards.isEmpty())move(0);
    }
    @Override protected void onResume(){
        super.onResume();
        resumed=true;
        if(!normal){
            if(isUserUnlocked()){
                transitionToNormal();
                if(normal)return;
            }
            scheduleLockedClock();
            return;
        }
        resumeNormal();
    }
    private void resumeNormal(){
        if(!normal || climate==null)return;
        awake=true;SkipService.stopWatching();SkipService.endRoute();
        load();
        if(laidOut)fill();
        updateTime.run();
        wallpaper();climate.resume();retry();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!normal)return;
        if(!focused)discardEarly();
    }
    @Override protected void onPause(){
        resumed=false;
        if(!normal){
            ui.removeCallbacks(lockedTick);
            super.onPause();
            return;
        }
        if(previewing)finishPreview();
        awake=false;discardEarly();cancelOpen();artGeneration++;
        climate.pause();collapseWeather();
        ui.removeCallbacks(updateTime);ui.removeCallbacks(update);ui.removeCallbacks(prime);
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(self.get()==this)self.clear();
        unregisterUnlockReceiver();
        ui.removeCallbacks(lockedTick);
        ui.removeCallbacks(endPreview);
        previewing=false;previewScreen=null;
        clearLockedFade();
        artGeneration++;
        if(climate!=null)try{climate.close();}catch(RuntimeException ignored){}worker.shutdownNow();extras.shutdownNow();ui.removeCallbacksAndMessages(null);
        if(launcherApps!=null)try{launcherApps.unregisterCallback(changes);}catch(RuntimeException ignored){}
        if(normal)try{unregisterReceiver(changedPackages);}catch(RuntimeException ignored){}
        super.onDestroy();
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(!normal)return;
        if(level>=TRIM_MEMORY_BACKGROUND || (level>=TRIM_MEMORY_RUNNING_LOW && level<TRIM_MEMORY_UI_HIDDEN)){
            ui.removeCallbacks(prime);
            if(page==0 || !awake){
                artGeneration++;
                for(Card c:more)c.releaseArt();
                if(awake)request(cards,artGeneration);
            }
        }
    }
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter out,String[] args){
        super.dump(prefix,fd,out,args);
        if(!normal){
            out.println("C3S-HOME locked=1");
            return;
        }
        out.println("C3S-LOCKEDUI fades="+lockedFades+" fading="+(lockedFade!=null?1:0)+" preview="+(previewing?1:0));
        out.println("C3S-HOME page="+page+" apps="+tiles.size()+" fullQueries="+fullQueries+
            " packageQueries="+packageQueries+" decoded="+decoded+" cards="+(favorites.size()+more.size())+
            " focus="+focus+" transfer="+(transfer!=null?1:0));
    }
    // One focusable view per tile. The icon, outline and label share a display list.
    // No child layout, transient animation or bitmap allocation on a directional key.
    private final class Card extends View{
        Library.Tile item;
        final boolean main;
        boolean loaded;
        private BitmapShader image;
        private String label="";
        Card(int id,boolean primary){
            super(Home.this);main=primary;
            setFocusable(true);setClickable(true);setDefaultFocusHighlightEnabled(false);
            setVisibility(INVISIBLE);
            setOnClickListener(v->activate(id));
            setOnFocusChangeListener((v,on)->{
                if(on && laidOut)focus=id;
                invalidate();
            });
        }
        void bind(Library.Tile t){
            if(t==item)return;
            item=t;
            releaseArt();
            String name=t==null?"":t.name;
            setContentDescription(name);
            label=TextUtils.ellipsize(name,tileText,328,TextUtils.TruncateAt.END).toString();
            setVisibility(t==null?INVISIBLE:VISIBLE);
        }
        void releaseArt(){
            loaded=false;
            if(image!=null){image=null;invalidate();}
        }
        void picture(Bitmap bitmap){
            loaded=true;
            image=null;
            if(bitmap!=null){
                image=new BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                Matrix m=new Matrix();
                m.setScale(316f/bitmap.getWidth(),178f/bitmap.getHeight());
                image.setLocalMatrix(m);
            }
            invalidate();
        }
        @Override protected void onDraw(Canvas c){
            boolean on=isFocused();
            Paint p=tilePaint;
            c.save();c.scale(scale,scale);
            if(on){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);p.setColor(0xf3ffffff);
                c.drawRoundRect(2,2,352,204,32,32,p);
            }
            c.save();
            if(on){c.translate(9,9);c.scale(336f/316,188f/178);}
            else c.translate(19,18);
            p.setStyle(Paint.Style.FILL);p.setColor(image==null?0xff233349:0xffffffff);
            p.setShader(image);
            c.drawRoundRect(0,0,316,178,24,24,p);
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);
            p.setColor(0x1cffffff);c.drawRoundRect(.5f,.5f,315.5f,177.5f,23.5f,23.5f,p);
            c.restore();
            if(on || !main || image==null){
                tileText.setColor(on?0xffffffff:0xffbbc5d8);
                c.drawText(label,177,main?242:234,tileText);
            }
            c.restore();
        }
    }
    private final class ToolButton extends View{
        final int glyph; final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path symbol=new Path();
        final TextView label=text(22,0xffffffff,true,Gravity.CENTER);
        ToolButton(int n){
            super(Home.this);glyph=n;setDefaultFocusHighlightEnabled(false);
            if(n==4){
                symbol.moveTo(34,30);symbol.lineTo(44,37);symbol.lineTo(34,44);symbol.close();
                p.setTextAlign(Paint.Align.CENTER);p.setTextSize(24);
                p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            }
            else if(n==1){
                symbol.moveTo(21,44);symbol.lineTo(21,51);symbol.quadTo(21,57,27,57);
                symbol.lineTo(51,57);symbol.quadTo(57,57,57,51);symbol.lineTo(57,44);
            }else if(n==2){symbol.moveTo(24,24);symbol.lineTo(46,39);symbol.lineTo(24,54);symbol.close();}
        }
        @Override protected void onDraw(Canvas c){
            c.save();boolean on=isFocused();
            if(glyph==4){
                float width=getWidth()>getHeight()*1.8f?168:122;
                c.scale(getWidth()/width,getHeight()/78f);
                p.setStyle(Paint.Style.FILL);p.setColor(on?0xfff6faff:0x83101e36);
                c.drawRoundRect(1,1,width-1,77,38,38,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.35f);p.setColor(0x50ffffff);
                c.drawRoundRect(2,2,width-2,76,37,37,p);
                p.setColor(on?0xff1b293c:0xffffffff);
                if(width>122){
                    p.setStrokeWidth(2.8f);p.setStrokeCap(Paint.Cap.ROUND);
                    c.drawRoundRect(19,24,57,50,6,6,p);c.drawLine(31,56,45,56,p);
                    p.setStyle(Paint.Style.FILL);c.drawPath(symbol,p);
                }
                p.setStyle(Paint.Style.FILL);
                c.drawText("影视直达",width>122?112:61,39-(p.ascent()+p.descent())*.5f,p);
                c.restore();return;
            }
            c.scale(getWidth()/78f,getHeight()/78f);
            p.setStyle(Paint.Style.FILL);p.setColor(on?0xfff6faff:0x5c101e36);c.drawCircle(39,39,38,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.35f);p.setColor(0x40ffffff);c.drawCircle(39,39,37,p);
            p.setStrokeWidth(3.25f);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(on?0xff1b293c:0xf5ffffff);
            switch(glyph){
                case 0:
                    p.setStyle(Paint.Style.FILL);
                    for(int y=0;y<2;y++)for(int x=0;x<2;x++)c.drawRoundRect(22+x*20,22+y*20,36+x*20,36+y*20,4,4,p);
                    break;
                case 1:
                    c.drawLine(39,20,39,46,p);c.drawLine(29,36,39,46,p);c.drawLine(49,36,39,46,p);
                    c.drawPath(symbol,p);break;
                case 2:
                    c.drawPath(symbol,p);c.drawLine(53,24,53,54,p);break;
                default:
                    c.drawCircle(39,39,7,p);c.drawCircle(39,39,15,p);p.setStrokeWidth(5);
                    for(int i=0;i<8;i++){c.drawLine(39,20,39,23,p);c.rotate(45,39,39);}break;
            }
            c.restore();
        }
    }
    private final class Atmosphere extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
        final RectF bounds=new RectF();
        Shader shade,base;
        Atmosphere(){super(Home.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
            bounds.set(0,0,w,h);
            shade=new LinearGradient(0,0,0,h,new int[]{0x21030a16,0x00030a16,0x00030a16,0x9b030a16,0xda030a16},
                new float[]{0,.23f,.49f,.79f,1},Shader.TileMode.CLAMP);
            base=new LinearGradient(0,0,w,h,new int[]{0xff18314b,0xff0b1425,0xff101527},new float[]{0,.6f,1},Shader.TileMode.CLAMP);
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            if(wallpaper!=null){
                p.setShader(null);p.setFilterBitmap(true);p.setColor(0xffffffff);
                c.drawBitmap(wallpaper,null,bounds,p);
                if(page>0)c.drawColor(0xd5081426);
                else{
                    p.setShader(shade);
                    c.drawRect(0,0,w,h,p);
                    p.setShader(null);p.setColor(0xcce7f4ff);p.setStrokeWidth(px(3));p.setStrokeCap(Paint.Cap.ROUND);
                    c.drawLine(px(944),px(1033),px(960),px(1044),p);c.drawLine(px(960),px(1044),px(976),px(1033),p);
                }
                return;
            }
            p.setShader(base);c.drawRect(bounds,p);
        }
    }
}
