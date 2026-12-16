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
    // Custom main row. natural = launcher order from the package query; tiles =
    // natural rearranged by the user's pins (HomeApps). Pins are read once, off the UI
    // thread, with the first package query. Edits never re-query packages.
    private final List<Library.Tile> natural=new ArrayList<>();
    private volatile List<String> pins;
    private volatile boolean pinsRead;
    private AppMenu menu;
    private int moving=-1,edits;
    private final List<ToolButton> buttons=new ArrayList<>();
    private Library.Tile transfer;
    // Created only after the user is unlocked, together with the normal desktop.
    private Library.Origins origins;
    private static final int WATCH=-6;
    private static java.lang.ref.WeakReference<Home> self=new java.lang.ref.WeakReference<>(null);
    // Keep existing defaults on upgrade. Only an explicit pin fills the sixth slot.
    private static final int DEFAULT_PINS=5, GRID=6, PAGE=GRID*3;
    private static final int TOP=786, PITCH=226, OPEN_Y=-676;
    private static final int SLOT=294, DOCK_LEFT=960-HomeApps.MAX*SLOT/2;
    private final Set<String> dirty=new LinkedHashSet<>();
    private Card libraryCard;
    private int displayedPage=-1;
    private boolean libraryShortcut(){return firstCount==5 && lastPage()>0;}
    private final List<Card> cards=new ArrayList<>(PAGE);
    private final List<Card> favorites=new ArrayList<>(HomeApps.MAX), more=new ArrayList<>(PAGE);
    private FrameLayout root,favoriteLayer,moreLayer;
    private Atmosphere backdrop;
    private Aerial flight;
    private ToolButton controls;
    private long lastLift=-1000;
    private boolean toolsOpen;
    private TextView clock,day,subtitle;
    private ClockPanel clockPanel;
    private HeaderGlass header;
    private boolean laidOut,wallpaperStarted,expanded;
    // Direct Boot: while the user is still locked (credential storage unavailable),
    // onCreate builds only the LockedScreen. All desktop state stays inert until
    // ACTION_USER_UNLOCKED / onResume confirms isUserUnlocked().
    private boolean normal,resumed,unlocking;
    private Bundle pendingState;
    private LockedScreen lockedScreen;
    private static boolean bootSeen;
    private static final long BOOT_WINDOW_MS=90000, MIN_WELCOME_MS=640, MAX_WELCOME_MS=1650;
    private LockedScreen welcome;
    private long welcomeStart;
    private final Runnable reveal=()->dismissWelcome(true);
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
        if(!normal || n==0 || !awake || isFinishing() || !hasWindowFocus() || cards.isEmpty()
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
    private int focus=0,page,backFrom=0,drawerFrom=0,firstCount=0;
    private int fullQueries,packageQueries,decoded;

    private void packageChanged(String pkg){
        if(!normal || isDestroyed() || pkg==null || pkg.isEmpty() || getPackageName().equals(pkg))return;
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
            if(isUserUnlocked()){transitionToNormal();return;}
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
    private void updateLockedClock(){setClock(lockedScreen);}
    private static void setClock(LockedScreen view){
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
        bootSeen=true;
        lockedScreen=new LockedScreen(this);
        setContentView(lockedScreen);
        lockedScreen.startMotion();
        updateLockedClock();
    }
    // Some systems start HOME for the first time after the user is unlocked.
    // Only the default launcher responds, and only to an early, fresh HOME start.
    private boolean earlyHome(Intent intent){
        if(bootSeen || SystemClock.elapsedRealtime()>BOOT_WINDOW_MS || intent==null ||
                !Intent.ACTION_MAIN.equals(intent.getAction()) || !intent.hasCategory(Intent.CATEGORY_HOME))return false;
        try{
            android.app.role.RoleManager roles=getSystemService(android.app.role.RoleManager.class);
            return roles!=null && roles.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
                && Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,0)>0;
        }catch(RuntimeException unavailable){return false;}
    }
    private void showWelcome(){
        bootSeen=true;
        welcomeStart=SystemClock.uptimeMillis();
        // Avoid a second synchronous JPEG decode. The normal wallpaper worker
        // supplies the very same aurora still used by the desktop.
        Bitmap night=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
        night.eraseColor(0xff182d47);
        replaceWelcome(night);
        ui.postAtTime(reveal,welcomeStart+MAX_WELCOME_MS);
    }
    private void replaceWelcome(Bitmap still){
        LockedScreen next=new LockedScreen(this,still);
        setClock(next);
        ViewGroup content=findViewById(android.R.id.content);
        content.addView(next,new FrameLayout.LayoutParams(-1,-1));
        detach(welcome);
        welcome=next;
    }
    private void welcomeReady(){
        if(welcome==null || !laidOut || wallpaper==null)return;
        ui.removeCallbacks(reveal);
        ui.postAtTime(reveal,welcomeStart+MIN_WELCOME_MS);
    }
    private void dismissWelcome(boolean fade){
        if(welcome==null)return;
        ui.removeCallbacks(reveal);
        LockedScreen v=welcome;
        welcome=null;
        if(!fade){detach(v);return;}
        fadeLockedAway(v);
        // Do not strand a layer when a firmware animator stops mid-transition.
        ui.postDelayed(()->{if(lockedFade==v)clearLockedFade();},FADE_MS+100);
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
        setClock(v);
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
            // Show the built-in still while the local wallpaper is being decoded.
            if(overlay!=null && overlay.wallpaper()!=null && wallpaper==null){wallpaper=overlay.wallpaper();}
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
        t.setTypeface(medium?UiFont.medium(this):Typeface.SANS_SERIF);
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
        else if(state==null && earlyHome(getIntent()))showWelcome();
    }
    private void initializeNormal(Bundle state){
        normal=true;
        origins=new Library.Origins();
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::onBackPressed);
        // Package-manager work can overlap view creation. Only its result touches views.
        load(true);
        tileText.setTypeface(UiFont.medium(this));
        tileText.setTextSize(27);tileText.setTextAlign(Paint.Align.CENTER);
        tileText.setShadowLayer(7,0,2,0x66000000);
        scale=Math.min(getResources().getDisplayMetrics().widthPixels/1920f,getResources().getDisplayMetrics().heightPixels/1080f);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        root=new FrameLayout(this);root.setClipChildren(false);root.setClipToPadding(false);
        backdrop=new Atmosphere();root.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        weather=new WeatherView(this);
        header=new HeaderGlass(this,weather);root.addView(header,at(0,0,1088,244));
        clock=text(46,0xfffcfdff,false,Gravity.START);ClockPanel.applySaved(clock);
        clock.setLetterSpacing(-.036f);clock.setShadowLayer(px(8),0,px(2),0x94000000);
        root.addView(clock,at(86,48,135,64));
        day=text(25,0xe9f8faff,true,Gravity.START);day.setShadowLayer(px(6),0,px(2),0x94000000);
        root.addView(day,at(296,56,202,52));weather.bind(header,day);
        subtitle=text(23,0xf4eef5ff,false,Gravity.CENTER);root.addView(subtitle,at(610,1019,700,50));
        subtitle.setShadowLayer(px(7),0,px(2),0x99000000);
        weather.setOnClickListener(v->activate(-5));
        weather.setOnFocusChangeListener((v,on)->{
            if(on && laidOut){focus=-5;if(toolsOpen)toolbar(-5);}
            if(!on)collapseWeather();
            weather.refresh();
        });
        root.addView(weather,at(76,40,988,192));
        climate=new SkyClient(this,extras,(data,busy)->weather.update(data,busy,climate.selected(),climate.name()));
        favoriteLayer=layer();
        moreLayer=layer();
        FrameLayout stage=new FrameLayout(this);
        stage.addView(root,new FrameLayout.LayoutParams(-1,-1));
        flight=new Aerial(this,stage,root,backdrop,()->awake && normal && laidOut && !opening && !previewing && welcome==null &&
            page==0 && !expanded && !editingClock() && moving<0 && holding<0 && (menu==null || !menu.open)
            && !choosing && !SkipService.route.pending(SystemClock.uptimeMillis()));
        setContentView(stage);
        for(int n=0;n<5;n++){
            final int id=n==4?WATCH:n-4;
            final String name=new String[]{"更多应用","传应用","开屏助手","系统设置","影视直达"}[n];
            ToolButton t=new ToolButton(n);
            t.setFocusable(true);t.setClickable(true);t.setContentDescription(name);
            t.setOnClickListener(v->activate(id));
            TextView label=t.label;
            label.setShadowLayer(px(6),0,1,0xaa000000);label.setText(name);label.setAlpha(0);
            t.setOnFocusChangeListener((v,f)->{
                if(f && laidOut){focus=id;toolbar(id);}
                if(f)label.setText(id==-4&&page!=0?"返回常用":name);
                label.setAlpha(f?1:0);
                t.invalidate();
                float target=f?1.04f:1f;
                t.setScaleX(target);t.setScaleY(target);
            });
            buttons.add(t);
            root.addView(t,at(1417+109*(n==4?0:n),71,78,78));
            root.addView(label,at(1396+109*(n==4?0:n),155,120,40));
        }
        controls=new ToolButton(5);
        controls.setContentDescription("控制中心");
        controls.setOnClickListener(v->move(-4));
        root.addView(controls,at(1755,42,78,78));
        controls.setScaleX(.87f);controls.setScaleY(.87f);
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
        final Bitmap fallback=wallpaper;
        extras.execute(()->{
            Wallpaper scene=Wallpaper.load(this,fallback);
            Bitmap b=scene.still;
            if(b!=null)b.prepareToDraw();
            // One tiny color sample for the shelf. Never sample the screen or a video.
            Bitmap tint=b==null?null:Bitmap.createScaledBitmap(b,48,27,true);
            ui.post(()->{
                if(isDestroyed() || !normal || backdrop==null)return;
                wallpaper=b;backdrop.tint(tint);header.tint(backdrop.haze);backdrop.invalidate();
                flight.asset(scene.movie,scene.bundled);
                if(welcome!=null && b!=null){
                    replaceWelcome(b);
                    welcomeReady();
                }
            });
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
    private boolean editingClock(){return clockPanel!=null && clockPanel.isOpen();}
    private void editClock(){
        if(opening || !awake || !laidOut || focus!=-5 || !weather.isFocused())return;
        cancelHold();collapseWeather();
        if(clockPanel==null){
            clockPanel=new ClockPanel(this,clock,()->{if(flight!=null)flight.wake();});
            root.addView(clockPanel,new FrameLayout.LayoutParams(-1,-1));
        }
        clockPanel.bringToFront();clockPanel.show();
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
    @Override protected void onSaveInstanceState(Bundle out){
        if(normal){out.putInt("page",page);out.putInt("focus",focus);}
        super.onSaveInstanceState(out);
    }
    private void reload(){
        refreshAll=true;
        load();
    }
    private void load(){load(false);}
    private void load(boolean creating){
        if(!normal && !creating)return;
        if((!awake && !creating) || loading || (!refreshAll && dirty.isEmpty()))return;
        final List<Library.Tile> previous=new ArrayList<>(natural);
        final Set<String> delta=refreshAll?null:new LinkedHashSet<>(dirty);
        dirty.clear();refreshAll=false;loading=true;
        final Library.Origins next=delta==null?new Library.Origins():new Library.Origins(origins);
        if(delta==null)fullQueries++;else packageQueries+=delta.size();
        worker.execute(()->{
            List<Library.Tile> data;
            try{
                data=Library.list(this,previous,delta,next);
                if(!pinsRead){pins=readPins();pinsRead=true;}
            }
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
        watch.label.setVisibility(watch.getVisibility());
        int x=1755;
        place(buttons.get(3),x,78);
        place(buttons.get(2),x-=84,78);
        if(transfer!=null)place(send,x-=84,78);
        if(origins.any())place(watch,x-=84,78);
        place(apps,x-84,78);
        toolbar(focus);
    }
    // Only the movie shortcut and Control Center are visible at rest. Navigation
    // keeps the existing remote shortcuts and never moves or remeasures the row.
    private void toolbar(int id){
        boolean open=id>=-4 && id<=-1;
        toolsOpen=open;
        for(int i=0;i<4;i++){
            ToolButton b=buttons.get(i);
            b.setAlpha(open?1:0);b.setClickable(open);
            b.setImportantForAccessibility(open?View.IMPORTANT_FOR_ACCESSIBILITY_YES:View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        controls.setVisibility(open?View.GONE:View.VISIBLE);
        if(origins.any()){
            ToolButton w=buttons.get(4);
            int dx=open?0:px(transfer==null?96:180);
            w.setTranslationX(dx);w.label.setTranslationX(dx);
        }
    }
    private void place(ToolButton tool,int x,int width){
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)tool.getLayoutParams();
        if(lp.leftMargin==px(x) && lp.width==px(width))return;
        tool.setLayoutParams(at(x,42,width,78));
        tool.label.setLayoutParams(at(x+width/2-60,118,120,36));
    }
    private void applyTiles(List<Library.Tile> data,Library.Origins next){
        if(isDestroyed() || !normal || origins==null)return;
        loading=false;
        boolean changed=origins.any()!=next.any();origins=next;
        cancelHold();cancelMove(false);
        natural.clear();natural.addAll(data);
        arrange(changed,null);
        if(refreshAll || !dirty.isEmpty())load();
    }
    // Shared by package refreshes and user edits. Unchanged cards keep their pictures.
    // keepPkg: package to keep selected; "" keeps the current page and index; null follows the focused app.
    private void arrange(boolean changed,String keepPkg){
        List<Library.Tile> data=new ArrayList<>(natural);
        int pinned=HomeApps.arrange(data,t->t.pkg,pins);
        // Pinning the first drawer app (or unpinning the last favorite) may
        // change only the boundary, leaving the combined list identical.
        if(!tiles.equals(data) || !laidOut || changed || (pinned>=0 && pinned!=firstCount)){
            String keep=keepPkg!=null?(keepPkg.isEmpty()?null:keepPkg):focus>=0 && focus<cards.size() && cards.get(focus).item!=null?cards.get(focus).item.pkg:null;
            tiles.clear();tiles.addAll(data);firstCount=0;
            if(pinned>=0)firstCount=pinned;
            else {
                while(firstCount<DEFAULT_PINS && firstCount<tiles.size() && Library.index(tiles.get(firstCount).pkg)>=0)firstCount++;
                if(firstCount==0)firstCount=Math.min(DEFAULT_PINS,tiles.size());
            }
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
    }
    private List<String> readPins(){
        try{return HomeApps.decode(getSharedPreferences(HomeApps.FILE,0).getString(HomeApps.KEY,null));}
        catch(RuntimeException e){return null;}
    }
    private List<String> visiblePins(){
        List<String> out=new ArrayList<>(HomeApps.MAX);
        for(int i=0;i<firstCount && i<tiles.size();i++)out.add(tiles.get(i).pkg);
        return out;
    }
    private void savePins(List<String> next){
        pins=new ArrayList<>(next);
        // The file was already loaded by the first package query; apply() writes off the UI thread.
        getSharedPreferences(HomeApps.FILE,0).edit().putString(HomeApps.KEY,HomeApps.encode(next)).apply();
    }
    private String title(){
        if(moving>=0)return "← →  移动        确定  放下        返回  取消";
        if(page==0)return "";
        return (lastPage()>1?"更多应用     "+page+" / "+lastPage()+"      ":"")+"菜单键  添加到主界面";
    }
    private void openMenu(int item){
        if(!normal || !awake || opening || !laidOut || item<0 || item>=cards.size())return;
        Library.Tile t=cards.get(item).item;
        if(t==null)return;
        if(menu==null){menu=new AppMenu();root.addView(menu,new FrameLayout.LayoutParams(-1,-1));}
        boolean home=page==0;
        if(home)menu.show(t,item,true,new String[]{"从主界面移除","读取自选图标","恢复应用图标","取消"},"长按确定键可拿起并移动");
        else menu.show(t,item,false,new String[]{"添加到主界面","读取自选图标","恢复应用图标","取消"},"主界面已有 "+firstCount+" / "+HomeApps.MAX+" 个");
    }
    private void choose(int option){
        if(menu==null || !menu.open)return;
        Library.Tile t=menu.tile;int item=menu.item;boolean home=menu.home;
        menu.close();
        // A package refresh may have changed the grid while the menu was open.
        if(t==null || item>=cards.size() || cards.get(item).item!=t || home!=(page==0))return;
        if(option==1 || option==2){
            LocalTile.preferOriginal(this,t.pkg,option==2);
            cards.get(item).releaseArt();fill();
            toast(option==2?"已恢复应用图标":"如未找到有效图片，将使用应用图标");
            return;
        }
        List<String> next=visiblePins();
        if(home){
            if(option==0){
                next.remove(t.pkg);
                String keep=item+1<firstCount?tiles.get(item+1).pkg:item>0?tiles.get(item-1).pkg:"";
                savePins(next);edits++;arrange(false,keep);
                toast("已从主界面移除："+t.name);
            }
        }else if(option==0){
            if(!HomeApps.add(next,t.pkg)){toast("主界面最多 "+HomeApps.MAX+" 个应用，请先在主界面移除一个");return;}
            int i=tiles.indexOf(t);
            String keep=i+1<tiles.size()?tiles.get(i+1).pkg:i-1>=firstCount?tiles.get(i-1).pkg:"";
            savePins(next);edits++;arrange(false,keep);
            toast("已添加到主界面："+t.name);
        }
    }
    private void menuKey(KeyEvent e){
        if(e.getAction()!=KeyEvent.ACTION_DOWN)return;
        int key=e.getKeyCode();
        if(key==KeyEvent.KEYCODE_DPAD_UP)menu.step(-1);
        else if(key==KeyEvent.KEYCODE_DPAD_DOWN)menu.step(1);
        else if(e.getRepeatCount()!=0)return;
        else if(key==KeyEvent.KEYCODE_DPAD_CENTER || key==KeyEvent.KEYCODE_ENTER || key==KeyEvent.KEYCODE_NUMPAD_ENTER)choose(menu.selected);
        else if(key==KeyEvent.KEYCODE_BACK || key==KeyEvent.KEYCODE_MENU)menu.close();
    }
    // Apple TV style pick-up: hold OK ~650 ms on a main-row app to lift it, LEFT/RIGHT carries
    // it while the neighbours glide aside, OK drops it (saved), BACK/MENU puts everything back.
    // Cards keep fixed positions; contents move between them and property animations
    // (translation/scale/alpha, 200 ms, accelerate-decelerate) show the glide.
    // No query, no decode, no layout pass.
    static final long HOLD_MS=650,GLIDE_MS=200;
    static final float LIFT=1.055f,DIM=.55f;
    private static final android.view.animation.Interpolator EASE=new android.view.animation.AccelerateDecelerateInterpolator();
    private int holding=-1;
    private List<Library.Tile> before;
    private final Runnable pickUp=()->{
        int at=holding;holding=-1;
        if(at>=0 && at==focus && normal && awake && !opening && laidOut && page==0 && at<cards.size()
           && (menu==null || !menu.open))startMove(at);
    };
    private void cancelHold(){holding=-1;ui.removeCallbacks(pickUp);}
    private void startMove(int at){
        before=new ArrayList<>(tiles.subList(0,firstCount));
        moving=at;
        for(int i=0;i<firstCount && i<favorites.size();i++)favorites.get(i).pose(i==at,i!=at,Float.NaN);
        move(at);
        subtitle.setText(title());
    }
    private boolean editKey(KeyEvent e){
        int key=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(key==KeyEvent.KEYCODE_DPAD_LEFT || key==KeyEvent.KEYCODE_DPAD_RIGHT){
            if(down)shift(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_UP || key==KeyEvent.KEYCODE_DPAD_DOWN)return true;
        // The press that lifted the app is still held: its repeats and release are ignored.
        if(key==KeyEvent.KEYCODE_DPAD_CENTER || key==KeyEvent.KEYCODE_ENTER || key==KeyEvent.KEYCODE_NUMPAD_ENTER){
            if(down && e.getRepeatCount()==0)endMove();
            return true;
        }
        if(key==KeyEvent.KEYCODE_BACK || key==KeyEvent.KEYCODE_MENU){
            if(down && e.getRepeatCount()==0)cancelMove(true);
            return true;
        }
        return false;
    }
    // Put target into the main-row cards; a card whose content changed slides in from
    // where that content was drawn. Returns per-slot start offsets (NaN = unchanged).
    private float[] reflow(List<Library.Tile> target){
        int n=Math.min(firstCount,favorites.size());
        float[] dx=new float[n];
        Card[] from=new Card[n];Object[][] was=new Object[n][];
        for(int i=0;i<n;i++){from[i]=favorites.get(i);was[i]=from[i].save();}
        for(int i=0;i<n;i++){
            dx[i]=Float.NaN;
            Library.Tile want=target.get(i);
            if(was[i][0]==want)continue;
            for(int k=0;k<n;k++)if(was[k][0]==want){
                from[i].restore(was[k]);tiles.set(i,want);
                dx[i]=from[k].getTranslationX()+px(DOCK_LEFT+k*SLOT)-px(DOCK_LEFT+i*SLOT);
                break;
            }
        }
        return dx;
    }
    private void shift(int d){
        int to=moving+d;
        if(page!=0 || moving<0 || to<0 || to>=firstCount || to>=cards.size())return;
        List<Library.Tile> target=new ArrayList<>(tiles.subList(0,firstCount));
        Library.Tile t=target.get(moving);target.set(moving,target.get(to));target.set(to,t);
        float[] dx=reflow(target);
        moving=to;edits++;
        for(int i=0;i<dx.length;i++)favorites.get(i).pose(i==to,i!=to,dx[i]);
        move(to);
    }
    private void endMove(){
        if(moving<0)return;
        int at=moving;moving=-1;
        boolean changed=before==null || !before.equals(tiles.subList(0,firstCount));
        before=null;
        if(changed)savePins(visiblePins());
        settle(null);
        if(at<cards.size())move(at);
        if(subtitle!=null)subtitle.setText(title());
    }
    // BACK/MENU, leaving Home or a package refresh: nothing is saved.
    private void cancelMove(boolean animate){
        if(moving<0)return;
        Library.Tile picked=moving<tiles.size()?tiles.get(moving):null;
        moving=-1;
        float[] dx=before!=null && before.size()==firstCount?reflow(before):null;
        before=null;
        settle(animate?dx:new float[0]);
        int back=picked==null?-1:tiles.indexOf(picked);
        if(back>=0 && back<cards.size())move(back);
        if(subtitle!=null)subtitle.setText(title());
    }
    private void settle(float[] dx){
        for(int i=0;i<favorites.size();i++){
            Card c=favorites.get(i);
            if(dx!=null && dx.length==0)c.rest();
            else c.pose(false,false,dx!=null && i<dx.length?dx[i]:Float.NaN);
        }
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
            layer.addView(card,at(DOCK_LEFT+SLOT*(i%GRID),TOP+(main?0:PITCH*(1+i/GRID)),SLOT,230));
        }
    }
    private void bind(List<Card> pool,int p){
        int n=count(p),start=offset(p);
        grow(pool,n);
        if(p==0){
            // Shift the single layer instead of relaying out individual cards.
            int shown=libraryShortcut()?GRID:n;
            favoriteLayer.setTranslationX(px((HomeApps.MAX-shown)*SLOT/2));
            backdrop.dockCount(shown);
            if(libraryShortcut() && libraryCard==null){
                libraryCard=new Card(5,true);
                libraryCard.setContentDescription("应用库");
                libraryCard.label="应用库";
                libraryCard.setOnLongClickListener(null);
                favoriteLayer.addView(libraryCard,at(DOCK_LEFT+5*SLOT,TOP,SLOT,230));
            }
            if(libraryCard!=null)libraryCard.setVisibility(libraryShortcut()?View.VISIBLE:View.GONE);
        }
        for(int i=0;i<pool.size();i++)pool.get(i).bind(i<n?tiles.get(start+i):null);
    }
    private void rebuild(int wanted){
        boolean wasHome=displayedPage==0;
        boolean slide=displayedPage>=0 && Math.abs(displayedPage-page)==1 && (wasHome || page==0);
        displayedPage=page;
        boolean home=page==0;
        laidOut=false;
        List<Card> pool=home?favorites:more;
        bind(pool,page);
        cards.clear();
        cards.addAll(pool.subList(0,count(page)));
        // Park the entire grid below the screen while the first row has focus.
        // It cannot take touch or accessibility focus until Down or Library.
        if(home)bind(more,1);
        favoriteLayer.setVisibility(page<=1?View.VISIBLE:View.INVISIBLE);
        moreLayer.setVisibility(lastPage()>0?View.VISIBLE:View.INVISIBLE);
        for(Card c:more){c.setClickable(!home);c.setLongClickable(!home);}
        for(Card c:favorites){c.setClickable(home);c.setLongClickable(home);}
        if(libraryCard!=null)libraryCard.setClickable(home);
        position(favoriteLayer,home?0:OPEN_Y,home,slide);
        position(moreLayer,home?1080-TOP-PITCH+40:page==1?OPEN_Y:OPEN_Y-107,!home,slide);
        if(wasHome!=home)backdrop.invalidate();
        String title=title();
        if(!title.contentEquals(subtitle.getText()))subtitle.setText(title);
        move(cards.isEmpty()?-4:wanted);
        toolbar(focus);
        laidOut=true;
        welcomeReady();
        if(awake)fill();
    }
    private void position(FrameLayout layer,int y,boolean active,boolean animate){
        layer.setDescendantFocusability(active?ViewGroup.FOCUS_AFTER_DESCENDANTS:ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        layer.setImportantForAccessibility(active?View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        layer.animate().cancel();
        if(animate)layer.animate().translationY(px(y)).setDuration(265)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                .withEndAction(()->{
                    if(layer==moreLayer && page==0 && !active)layer.setVisibility(View.INVISIBLE);
                }).start();
        else{
            layer.setTranslationY(px(y));
            if(layer==moreLayer && !active)layer.setVisibility(View.INVISIBLE);
        }
    }
    // A single page owns at most six favorite and eighteen drawer pictures.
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
        if(!normal || !awake || page!=0 || lastPage()<1)return;
        long remaining=quietAfter-SystemClock.uptimeMillis();
        if(remaining>0){ui.postDelayed(prime,remaining);return;}
        // Prepare the next page in rows, after the main screen is interactive.
        int n=count(1);
        grow(more,Math.min(n,more.size()+GRID));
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
                    if(isDestroyed() || artGeneration!=seq)return;
                    // A reorder may have moved the app while its icon was decoding.
                    Card target=card;
                    if(target.item!=tile && card.main)
                        for(Card other:favorites)if(other.item==tile){target=other;break;}
                    if(target.item!=tile)return;
                    decoded++;
                    target.picture(picture);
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
        if(to==5 && page==0 && libraryShortcut()){
            if(directFocus(libraryCard))focus=5;
        }else if(to==WATCH){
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
        if(page==0 && to==1)drawerFrom=Math.max(0,focus);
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
            if(code==20)move(focus==-5?0:backFrom);
            return;
        }
        if(page==0){
            if(code==19){
                backFrom=focus;
                // Weather, apps, video (if available), transfer, helper, settings.
                if(focus==2 && origins.any())move(WATCH);
                else if((firstCount==6 || focus==5) && focus>=3)move(focus-6);
                else move(focus-5);
            }else if(code==20)change(1,Math.min(focus,GRID-1));
            else if(code==21 && focus>0)move(focus-1);
            else if(code==22 && focus+1<(libraryShortcut()?GRID:cards.size()))move(focus+1);
            return;
        }
        int col=focus%GRID;
        if(code==19){
            if(focus>=GRID)move(focus-GRID);
            else if(page>1)change(page-1,PAGE-GRID+col);
            else {
                // A short last row clamps the column. Up still restores the starting app.
                int entry=Math.min(drawerFrom,Math.min(GRID,cards.size())-1);
                change(0,col==entry?drawerFrom:col);
            }
        }else if(code==20){
            if((focus/GRID+1)*GRID<cards.size())move(focus+GRID);
            else if(page<lastPage())change(page+1,col);
        }else if(code==21 && col>0)move(focus-1);
        else if(code==22 && col<GRID-1 && focus+1<cards.size())move(focus+1);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN)dismissWelcome(false);
        if(normal && flight!=null && flight.touch(e))return true;
        return super.dispatchTouchEvent(e);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(!normal)return super.dispatchKeyEvent(e);
        // Handle the whole Back gesture here. Its repeats and release must
        // never wake the saver that the first down just opened.
        if(e.getKeyCode()==KeyEvent.KEYCODE_BACK){
            if(e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0)back(e.getDownTime());
            return true;
        }
        if(e.getAction()==KeyEvent.ACTION_DOWN)dismissWelcome(false);
        if(flight!=null && flight.key(e))return true;
        // Any key ends the preview right away; the desktop underneath is already live.
        if(previewing){if(e.getAction()==KeyEvent.ACTION_DOWN)finishPreview();return true;}
        if(editingClock() && clockPanel.key(e))return true;
        if(menu!=null && menu.open){menuKey(e);return true;}
        if(moving>=0 && editKey(e))return true;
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
        if(key>=19 && key<=22){
            if(down){
                cancelHold();
                if(key==KeyEvent.KEYCODE_DPAD_LEFT && focus==-5){
                    if(e.getRepeatCount()==0)editClock();
                    return true;
                }
                if(key==KeyEvent.KEYCODE_DPAD_UP && focus<0 && e.getRepeatCount()==0 && flight.preview())return true;
                arrow(key);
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
            if(down && e.getRepeatCount()==0){
                // MENU on an app card edits the main row; elsewhere it still opens 开屏助手.
                if(key==KeyEvent.KEYCODE_MENU && page==0 && focus==5 && libraryShortcut())activate(5);
                else if(key==KeyEvent.KEYCODE_MENU && focus>=0 && focus<cards.size() && laidOut)openMenu(focus);
                else activate(key==KeyEvent.KEYCODE_MENU?-2:-1);
            }
            return true;
        }
        if(confirm){
            // Main-row apps open on release (hold = pick up); everything else on press.
            if(!down){
                if(holding>=0){int at=holding;cancelHold();if(at==focus)activate(at);}
            }else if(e.getRepeatCount()>0){
                // The framework flags the repeat at its long-press timeout: lift right away.
                if(holding>=0 && e.isLongPress()){ui.removeCallbacks(pickUp);pickUp.run();}
            }else{
                if(page==0 && focus>=0 && focus<cards.size() && !opening){
                    holding=focus;ui.removeCallbacks(pickUp);ui.postDelayed(pickUp,HOLD_MS);
                }else if(focus<0 || !cards.isEmpty())activate(focus);
            }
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
    private long focusedSince;
    @Override public void onBackPressed(){back(0);}
    private void back(long downTime){
        if(!normal)return;
        if(welcome!=null){dismissWelcome(false);return;}
        if(previewing){finishPreview();return;}
        if(editingClock()){clockPanel.cancel();return;}
        if(flight!=null && flight.showing()){flight.wake();return;}
        boolean pending=choosing || holding>=0 || pendingCount>0;
        discardEarly();cancelHold();
        long now=SystemClock.uptimeMillis();
        quietAfter=now+950;
        if(climate!=null)climate.input();
        if(menu!=null && menu.open)menu.close();
        else if(moving>=0)cancelMove(true);
        else if(expanded)collapseWeather();
        else if(opening)cancelOpen();
        else if(page>0)change(0,0);
        else if(focus<0)move(0);
        else if(!pending && laidOut && !cards.isEmpty() && awake && hasWindowFocus()
                && (downTime<=0 || downTime>=focusedSince) && now-focusedSince>=350
                && flight!=null && flight.preview())return;
        if(flight!=null)flight.wake();
    }
    private void activate(int item){
        if(!normal || !awake || opening)return;
        if(item==5 && page==0 && libraryShortcut()){change(1,0);return;}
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
        dismissWelcome(false);
        if(editingClock())clockPanel.cancel();
        if(flight!=null)flight.wake();
        focusedSince=SystemClock.uptimeMillis();
        super.onNewIntent(i);setIntent(i);discardEarly();cancelOpen();collapseWeather();SkipService.stopWatching();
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
        if(hasWindowFocus())resumeFlight();
    }
    private void resumeFlight(){
        if(flight!=null)flight.resume(getSharedPreferences(SkipService.PREF,0).getBoolean(Aerial.PREF,true));
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!normal)return;
        if(focused)focusedSince=SystemClock.uptimeMillis();
        if(focused && awake)resumeFlight();
        else{
            if(flight!=null)flight.pause();
            discardEarly();cancelHold();
        }
    }
    @Override protected void onPause(){
        resumed=false;
        if(!normal){
            ui.removeCallbacks(lockedTick);
            super.onPause();
            return;
        }
        dismissWelcome(false);
        if(previewing)finishPreview();
        if(flight!=null)flight.pause();
        if(editingClock())clockPanel.cancel();
        if(menu!=null)menu.close();
        cancelHold();cancelMove(false);
        awake=false;discardEarly();cancelOpen();artGeneration++;
        climate.pause();collapseWeather();
        ui.removeCallbacks(updateTime);ui.removeCallbacks(update);ui.removeCallbacks(prime);
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(flight!=null)flight.pause();
        if(self.get()==this)self.clear();
        unregisterUnlockReceiver();
        ui.removeCallbacks(lockedTick);
        dismissWelcome(false);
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
        if(flight!=null)out.println(flight.state());
        out.println("C3S-PANEL clock="+(editingClock()?1:0)+" weight="+clock.getTypeface().getWeight()+" forecast="+(expanded?1:0));
        out.println("C3S-LOCKEDUI fades="+lockedFades+" fading="+(lockedFade!=null?1:0)+" preview="+(previewing?1:0)
            +" welcome="+(welcome!=null?1:0));
        out.println("C3S-PINS pins="+(pins==null?"default":Integer.toString(pins.size()))+" first="+firstCount+
            " moving="+moving+" edits="+edits+" menu="+(menu!=null && menu.open?1:0));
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
            setOnClickListener(v->{if(main==(page==0))activate(id);});
            setOnLongClickListener(v->{if(main!=(page==0))return false;openMenu(id);return true;});
            setOnFocusChangeListener((v,on)->{
                if(on && laidOut){focus=id;if(toolsOpen)toolbar(id);}
                // Run focus lift on the compositor. Do not allocate new bitmaps or animate the scene.
                if(moving<0 && laidOut && getTranslationX()==0f && getTranslationZ()==0f && getAlpha()==1f){
                    animate().cancel();
                    setPivotX(px(SLOT/2));setPivotY(px(96));
                    long now=SystemClock.uptimeMillis();
                    boolean lift=on && now-lastLift>=80;
                    if(on)lastLift=now;
                    if(lift){
                        setScaleX(.89f);setScaleY(.89f);
                        animate().scaleX(1).scaleY(1).setDuration(155)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator(1.7f)).start();
                    }else{setScaleX(1);setScaleY(1);}
                }
                invalidate();
            });
        }
        Object[] save(){return new Object[]{item,image,loaded,label,getContentDescription()};}
        void restore(Object[] v){
            item=(Library.Tile)v[0];image=(BitmapShader)v[1];loaded=(Boolean)v[2];label=(String)v[3];
            setContentDescription((CharSequence)v[4]);invalidate();
        }
        // dx: start offset for a glide into place, NaN keeps the current translation.
        void pose(boolean lifted,boolean dim,float dx){
            if(!Float.isNaN(dx))setTranslationX(dx);
            setPivotX(px(SLOT/2));setPivotY(px(95));
            // During a swap the lifted app must pass above its neighbour in
            // either direction, independently of the original child order.
            setTranslationZ(lifted?1f:0f);
            animate().translationX(0).scaleX(lifted?LIFT:1).scaleY(lifted?LIFT:1).alpha(dim?DIM:1)
                .setDuration(GLIDE_MS).setInterpolator(EASE).start();
            invalidate();
        }
        void rest(){animate().cancel();setTranslationX(0);setTranslationZ(0);setScaleX(1);setScaleY(1);setAlpha(1);invalidate();}
        void bind(Library.Tile t){
            if(t==item)return;
            item=t;
            releaseArt();
            String name=t==null?"":t.name;
            setContentDescription(name);
            label=TextUtils.ellipsize(name,tileText,main?SLOT-18:328,TextUtils.TruncateAt.END).toString();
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
                m.setScale(252f/bitmap.getWidth(),148f/bitmap.getHeight());
                image.setLocalMatrix(m);
            }
            invalidate();
        }
        @Override protected void onDraw(Canvas c){
            boolean on=isFocused(),lifted=main && moving>=0 && moving<favorites.size() && favorites.get(moving)==this;
            boolean large=on || lifted;
            Paint p=tilePaint;
            c.save();c.scale(scale,scale);
            c.save();c.translate(147,96);
            if(large)c.scale(1.12f,1.12f);
            // Preserve the native aspect ratio of the 16:9 TV banners.
            c.scale(1f,252f*9/(16*148f));
            c.translate(-126,-74);
            p.setStyle(Paint.Style.FILL);p.setShader(null);
            if(large){
                // Taper the shadow in a few fixed contours on the tile alone.
                for(int i=6;i>=0;i--){
                    float d=i*.74f;
                    p.setColor(0x10000612);
                    c.drawRoundRect(-d,7-d,252+d,156+d,23+d,23+d,p);
                }
            }
            p.setColor(0xffffffff);p.setShader(this==libraryCard?art.library:image!=null?image:art.slate);
            c.drawRoundRect(0,0,252,148,23,23,p);
            p.setShader(null);
            if(this==libraryCard){
                art.drawLibrary(c,p,large);
            }else if(image==null && loaded && !label.isEmpty()){
                tileText.setColor(0xfff4f6fb);
                c.drawText(label,0,Character.charCount(label.codePointAt(0)),126,84,tileText);
            }
            if(image==null){
                p.setColor(0xffffffff);p.setShader(large?art.light:art.soft);
                c.drawRoundRect(0,0,252,148,23,23,p);
            }
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(large?2.2f:1.1f);
            p.setShader(large?art.edge:art.rim);
            c.drawRoundRect(1,1,251,147,22,22,p);
            p.setShader(null);
            if(large){
                p.setStrokeWidth(3.5f);p.setColor(0x980e1625);
                c.drawRoundRect(-1.5f,-1.5f,253.5f,149.5f,24.5f,24.5f,p);
                p.setStrokeWidth(2.9f);p.setColor(0xf7ffffff);
                c.drawRoundRect(-4.5f,-4.5f,256.5f,152.5f,27.5f,27.5f,p);
            }
            p.setStyle(Paint.Style.FILL);
            c.restore();
            if(on && moving<0){
                tileText.setColor(0xfffafbff);
                c.drawText(label,SLOT/2,215,tileText);
            }
            c.restore();
        }
    }
    private final TileArt art=new TileArt();
    private static final class TileArt{
        final Shader light=new RadialGradient(53,-44,206,new int[]{0x8cffffff,0x37ffffff,0x08ffffff,0x00ffffff},
            new float[]{0,.38f,.73f,1},Shader.TileMode.CLAMP);
        final Shader soft=new LinearGradient(15,0,48,148,0x1effffff,0x00000000,Shader.TileMode.CLAMP);
        final Shader edge=new LinearGradient(0,0,86,151,new int[]{0xf0ffffff,0x98ffffff,0x24ffffff,0x59ffffff},
            new float[]{0,.33f,.8f,1},Shader.TileMode.CLAMP);
        final Shader rim=new LinearGradient(0,0,0,148,0x55ffffff,0x14ffffff,Shader.TileMode.CLAMP);
        final Shader slate=new LinearGradient(45,0,115,148,0xdb343a42,0xf2161a21,Shader.TileMode.CLAMP);
        final Shader library=new LinearGradient(25,0,155,150,new int[]{0xff89b8ec,0xff4769a5,0xff182f61},null,Shader.TileMode.CLAMP);
        final Shader pane=new LinearGradient(90,40,105,119,0xffffffff,0xffdaedff,Shader.TileMode.CLAMP);
        void drawLibrary(Canvas c,Paint p,boolean on){
            // A single stack of translucent panes at three depths.
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x70c3dfff);c.drawRoundRect(96,29,156,68,9,9,p);
            p.setColor(0x45233b62);c.drawRoundRect(89,38,163,81,10,10,p);
            p.setColor(0xc2cee7ff);c.drawRoundRect(89,40,163,83,10,10,p);
            p.setColor(0x39203359);c.drawRoundRect(81,55,171,120,12,12,p);
            p.setColor(Color.WHITE);p.setShader(pane);c.drawRoundRect(81,53,171,115,12,12,p);p.setShader(null);
            p.setColor(0xff44679e);
            for(int i=0;i<4;i++){
                int x=108+20*(i%2),y=66+20*(i/2);
                c.drawRoundRect(x,y,x+16,y+16,4,4,p);
            }
        }
    }

    // Built on first use only. One view, drawn in a single pass; driven by the D-pad.
    private final class AppMenu extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final TextPaint ink=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        boolean open,home;
        Library.Tile tile;
        int item,selected;
        String[] options={};
        String heading="",note="";
        AppMenu(){
            super(Home.this);setVisibility(GONE);
            ink.setTextAlign(Paint.Align.CENTER);ink.setTypeface(UiFont.medium(Home.this));
        }
        void show(Library.Tile t,int at,boolean h,String[] o,String n){
            tile=t;item=at;home=h;options=o;note=n;selected=0;open=true;
            ink.setTextSize(34);
            heading=TextUtils.ellipsize(t.name,ink,480,TextUtils.TruncateAt.END).toString();
            setContentDescription(heading+"，"+options[0]);
            setVisibility(VISIBLE);invalidate();
        }
        void close(){if(!open)return;open=false;tile=null;setVisibility(GONE);}
        void step(int d){
            int s=Math.max(0,Math.min(options.length-1,selected+d));
            if(s!=selected){selected=s;setContentDescription(options[s]);invalidate();}
        }
        float top(){return 540-(150+76*options.length)/2f;}
        @Override protected void onDraw(Canvas c){
            c.drawColor(0x99030a16);
            c.save();c.scale(scale,scale);
            float x=680,w=560,y=top(),h=150+76*options.length;
            p.setStyle(Paint.Style.FILL);p.setColor(0xf2142338);c.drawRoundRect(x,y,x+w,y+h,28,28,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(0x33ffffff);c.drawRoundRect(x+1,y+1,x+w-1,y+h-1,27,27,p);
            p.setStyle(Paint.Style.FILL);p.setColor(0xff7de4c1);c.drawRoundRect(936,y+80,984,y+84,2,2,p);
            ink.setTextSize(34);ink.setColor(0xfff8faff);c.drawText(heading,960,y+60,ink);
            ink.setTextSize(22);ink.setColor(0xffaab6c8);c.drawText(note,960,y+114,ink);
            ink.setTextSize(28);
            for(int i=0;i<options.length;i++){
                float oy=y+130+76*i;
                if(i==selected){p.setColor(0xfff6faff);c.drawRoundRect(x+28,oy,x+w-28,oy+62,31,31,p);}
                ink.setColor(i==selected?0xff1b293c:0xffe8eef7);
                c.drawText(options[i],960,oy+41,ink);
            }
            c.restore();
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getAction()!=MotionEvent.ACTION_UP)return true;
            float xx=e.getX()/scale,yy=e.getY()/scale,y=top();
            int i=(int)Math.floor((yy-y-130)/76);
            if(xx<680 || xx>1240 || i<0 || i>=options.length){if(xx<680 || xx>1240 || yy<y || yy>y+150+76*options.length)close();return true;}
            selected=i;choose(i);return true;
        }
    }
    private final class ToolButton extends View{
        final int glyph; final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path symbol=new Path();
        final android.graphics.CornerPathEffect rounded=new android.graphics.CornerPathEffect(3f);
        final TextView label=text(22,0xffffffff,true,Gravity.CENTER);
        ToolButton(int n){
            super(Home.this);glyph=n;setDefaultFocusHighlightEnabled(false);
            if(n==4){
                symbol.moveTo(34,29);symbol.lineTo(49,38);symbol.lineTo(34,47);symbol.close();
            }
            else if(n==1){
                symbol.moveTo(21,44);symbol.lineTo(21,51);symbol.quadTo(21,57,27,57);
                symbol.lineTo(51,57);symbol.quadTo(57,57,57,51);symbol.lineTo(57,44);
            }else if(n==2){symbol.moveTo(24,24);symbol.lineTo(46,39);symbol.lineTo(24,54);symbol.close();}
        }
        @Override protected void onDraw(Canvas c){
            c.save();boolean on=isFocused();
            c.scale(getWidth()/78f,getHeight()/78f);
            p.clearShadowLayer();p.setStyle(Paint.Style.FILL);
            if(on){p.setColor(0xfff6f8fc);c.drawRoundRect(5,10,73,68,12,12,p);}
            else p.setShadowLayer(5f,0,1.5f,0x58000000);
            p.setStrokeWidth(3.3f);p.setStyle(Paint.Style.STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(on?0xff171c23:0xfaffffff);
            switch(glyph){
                case 4:
                    p.setStrokeWidth(3.4f);c.drawRoundRect(18,23,60,52,5,5,p);
                    c.drawLine(30,58,48,58,p);
                    p.setStyle(Paint.Style.FILL);p.setPathEffect(rounded);
                    c.drawPath(symbol,p);p.setPathEffect(null);break;
                case 5:
                    p.setStrokeWidth(3.75f);
                    c.drawLine(16,26,26,26,p);c.drawLine(39,26,62,26,p);
                    c.drawLine(16,40,41,40,p);c.drawLine(54,40,62,40,p);
                    c.drawLine(16,54,24,54,p);c.drawLine(37,54,62,54,p);
                    c.drawRoundRect(27,22,36,30,3,3,p);
                    c.drawRoundRect(43,36,52,44,3,3,p);
                    c.drawRoundRect(26,50,35,58,3,3,p);
                    break;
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
    /** The first row lives on a static, tinted shelf. DPAD changes only redraw the
     * two affected cards. Shaders are built once, no animator or backdrop capture. */
    private final class Atmosphere extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG|Paint.FILTER_BITMAP_FLAG);
        final RectF bounds=new RectF();
        final Shader glass=new LinearGradient(0,775,0,986,
            new int[]{0x2e1c2235,0x46101a28,0x48091422},null,Shader.TileMode.CLAMP);
        final Shader rim=new LinearGradient(0,775,0,986,
            new int[]{0x39ffffff,0x0bffffff,0x12ffffff},null,Shader.TileMode.CLAMP);
        Shader shade,base,haze;
        int shelf;
        Atmosphere(){super(Home.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void dockCount(int n){if(n!=shelf){shelf=n;invalidate();}}
        void tint(Bitmap b){
            if(b==null){haze=null;return;}
            Matrix m=new Matrix();m.setScale(1920f/b.getWidth(),1080f/b.getHeight());
            haze=new BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
            haze.setLocalMatrix(m);
        }
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
            bounds.set(0,0,w,h);
            shade=new LinearGradient(0,0,0,h,new int[]{0x53030a16,0x0a030a16,0x00030a16,0x33030a16,0xa507101d},
                new float[]{0,.22f,.51f,.77f,1},Shader.TileMode.CLAMP);
            base=new LinearGradient(0,0,w,h,new int[]{0xff18314b,0xff0b1425,0xff101527},new float[]{0,.6f,1},Shader.TileMode.CLAMP);
        }
        private void shelf(Canvas c){
            float left=960-shelf*SLOT/2f-12,right=1920-left;
            if(haze!=null){
                p.setColor(0x80ffffff);p.setShader(haze);
                c.drawRoundRect(left,775,right,987,43,43,p);
            }
            p.setColor(0xffffffff);p.setShader(glass);
            c.drawRoundRect(left,775,right,987,43,43,p);
            p.setShader(rim);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.3f);
            c.drawRoundRect(left+1,776,right-1,986,42,42,p);
            p.setShader(null);p.setStyle(Paint.Style.FILL);
        }
        @Override protected void onDraw(Canvas c){
            p.setColor(0xffffffff);p.setShader(null);
            if(wallpaper!=null && (flight==null || !flight.motion))c.drawBitmap(wallpaper,null,bounds,p);
            p.setShader(wallpaper==null?base:shade);c.drawRect(bounds,p);p.setShader(null);
            if(page>0){c.drawColor(0x89060914);return;}
            c.save();c.scale(scale,scale);
            if(shelf>0)shelf(c);
            c.restore();
        }
    }
}
