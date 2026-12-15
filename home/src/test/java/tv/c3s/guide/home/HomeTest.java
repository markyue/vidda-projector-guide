package tv.c3s.guide.home;

import android.app.Application;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.TimeUnit;
import tv.c3s.guide.forecast.Sky;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowPackageManager;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class HomeTest {
    Application ctx;
    Home a;View root;
    ActivityController<Home> controller;
    static final int UP=19,DOWN=20,LEFT=21,RIGHT=22,OK=23,BACK=4;
    static final int[] first={0xfff5f7ff,0xff08ca70,0xffff7696,0xffffa119,0xfffefeff};
    static final int[] second={0xffe4ebf7,0xff1787a8,0xffee4676,0xffec5417,0xffdeecff};
    static final int[] ink={0xff123a5b,0xffffffff,0xffffffff,0xffffffff,0xff1469bf};
    static Object value(Object o,String name)throws Exception{
        Field field=o.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(o);
    }
    static Sky demo(String name,int code,boolean day){
        return Sky.of(name,System.currentTimeMillis(),28800,day?21:14,code,day?1:0,
            new int[]{13,12,10},new int[]{24,19,22},new int[]{2,61,0});
    }
    private void app(String pkg,int index,String category){
        ShadowPackageManager pm=shadowOf(ctx.getPackageManager());
        ComponentName component=new ComponentName(pkg,pkg+".Splash");
        ActivityInfo entry=pm.addActivityIfNotPresent(component);
        entry.enabled=true;entry.applicationInfo.enabled=true;entry.exported=true;
        entry.nonLocalizedLabel=index>=0?Library.NAMES[index]:"应用 "+pkg.substring(pkg.lastIndexOf('.')+1);
        pm.addOrUpdateActivity(entry);
        IntentFilter f=new IntentFilter(Intent.ACTION_MAIN);f.addCategory(category);pm.addIntentFilterForActivity(component,f);
    }
    @Before public void prepare(){
        ctx=RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences(SkyClient.FILE,0).edit().clear().commit();
        for(int i=0;i<Library.PRIMARY.length;i++)app(Library.PRIMARY[i],i,i==1?Intent.CATEGORY_LEANBACK_LAUNCHER:Intent.CATEGORY_LAUNCHER);

        for(int i=1;i<=15;i++)app("sample.demo.a"+i,-1,Intent.CATEGORY_LAUNCHER);
    }
    private void waitForUI(int ms)throws Exception{
        for(int i=0;i<10;i++){
            shadowOf(Looper.getMainLooper()).idleFor(ms/10,TimeUnit.MILLISECONDS);
            Thread.sleep(12);
        }
    }
    private void open(Sky s)throws Exception{open(s,true);}
    private void open(Sky s,boolean market)throws Exception{
        // A never-installed market is the real test fixture. Removing one in
        // Robolectric leaves dangling intent filters, which break package queries.
        if(market)app(Library.STORE,-1,Intent.CATEGORY_LAUNCHER);
        if(s!=null)ctx.getSharedPreferences(SkyClient.FILE,0).edit().putInt("selection",-1).putString("data",s.encode())
            .putLong("fetched",System.currentTimeMillis()).commit();
        controller=Robolectric.buildActivity(Home.class).setup().windowFocusChanged(true);
        a=controller.get();root=a.findViewById(android.R.id.content);
        for(int i=0;i<8;i++){
            waitForUI(140);
            if((int)value(a,"decoded")>=5 && value(a,"wallpaper")!=null && (boolean)value(value(a,"climate"),"ready"))break;
        }
        assertEquals(5,value(a,"firstCount"));
        assertEquals(5,((List<?>)value(a,"cards")).size());
        assertEquals(1,value(a,"fullQueries"));
        assertNotNull(value(a,"wallpaper"));
        assertEquals(0,value(a,"focus"));
        assertEquals("腾讯视频",root.findFocus().getContentDescription());
    }
    @After public void shutdown(){if(controller!=null)controller.close();SkipService.forgetLaunch();}
    private void press(int code){
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code)));
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code)));
    }
    // Demo-only banners. Real installations rasterize banners from the installed packages.
    private void demoArt()throws Exception{
        List<?> cards=(List<?>)value(a,"favorites");
        for(int i=0;i<5;i++){
            Bitmap b=Bitmap.createBitmap(352,198,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new LinearGradient(25,6,331,198,first[i],second[i],Shader.TileMode.CLAMP));
            c.drawRoundRect(0,0,352,198,27,27,p);p.setShader(null);p.setColor(ink[i]);
            p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(42);p.setTextAlign(Paint.Align.CENTER);
            c.drawText(Library.NAMES[i],176,114,p);
            Object tile=cards.get(i);
            var picture=tile.getClass().getDeclaredMethod("picture",Bitmap.class);
            picture.setAccessible(true);picture.invoke(tile,b);
        }
    }
    private void capture(String name)throws Exception{
        waitForUI(240);
        String shots=System.getProperty("shots");
        if(shots==null)return;
        Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(new File(shots,name+".png"))){
            b.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        b.recycle();
    }
    @Test public void documentationPreviewWithSyntheticAppsAndClock()throws Exception{
        open(demo("云海市",2,true));demoArt();waitForUI(240);
        ((TextView)value(a,"clock")).setText("20:30");
        ((TextView)value(a,"day")).setText("5月1日  周五");
        root.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
        root.layout(0,0,1920,1080);
        Bitmap sample=Bitmap.createBitmap(1280,720,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(sample);canvas.scale(2f/3f,2f/3f);root.draw(canvas);
        assertNotEquals(0,sample.getPixel(600,300));
        String shots=System.getProperty("shots");
        if(shots!=null)try(FileOutputStream out=new FileOutputStream(new File(shots,"home-preview.png"))){
            sample.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        sample.recycle();
    }
    @Test public void weatherFocusDetailsAndReturn()throws Exception{
        open(demo("云海市",2,true));demoArt();
        WeatherView badge=(WeatherView)value(a,"weather");
        assertTrue(badge.getContentDescription().toString().contains("21摄氏度"));
        capture("home23");
        press(UP);assertEquals(-5,value(a,"focus"));assertTrue(badge.isFocused());
        press(RIGHT);assertEquals(-4,value(a,"focus"));press(LEFT);
        capture("home-focus");
        press(OK);assertEquals(true,value(a,"expanded"));assertTrue(((View)value(a,"weather")).isFocused());
        capture("home-details");
        press(DOWN);assertEquals(0,value(a,"focus"));assertFalse((boolean)value(a,"expanded"));
        press(UP);press(OK);press(RIGHT);assertEquals(-4,value(a,"focus"));assertFalse((boolean)value(a,"expanded"));
        press(LEFT);press(OK);
        press(BACK);assertEquals(false,value(a,"expanded"));assertTrue(badge.isFocused());
        press(DOWN);assertEquals(0,value(a,"focus"));
        press(RIGHT);press(UP);assertEquals(-4,value(a,"focus"));
        press(DOWN);assertEquals(1,value(a,"focus"));
        press(DOWN);assertEquals(1,value(a,"page"));press(BACK);assertEquals(0,value(a,"page"));
        assertEquals(1,value(a,"fullQueries"));
    }
    @Test public void rapidArrowsNoQueuesOrLaunchWait()throws Exception{
        open(null);
        Settings.Secure.putInt(ctx.getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,1);
        Settings.Secure.putString(ctx.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            new ComponentName(a,SkipService.class).flattenToString());
        assertTrue(Startup.granted(a));assertNull(SkipService.running);
        for(int i=0;i<50;i++){
            for(int n=0;n<4;n++){press(RIGHT);assertEquals(n+1,value(a,"focus"));}
            for(int n=3;n>=0;n--){press(LEFT);assertEquals(n,value(a,"focus"));}
        }
        assertFalse(root.findFocus() instanceof ViewGroup);
        assertEquals(1f,root.findFocus().getScaleX(),0f);
        assertEquals(1f,root.findFocus().getScaleY(),0f);
        assertEquals(1,value(a,"fullQueries"));
        assertEquals(0,value(a,"packageQueries"));
        press(OK);
        Intent launch=shadowOf(a).getNextStartedActivity();
        assertNotNull("Launch must be synchronous even while authorized service is disconnected",launch);
        assertEquals(Library.PRIMARY[0],launch.getComponent().getPackageName());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK,launch.getFlags());
        press(OK);assertNull(shadowOf(a).getNextStartedActivity());
        controller.pause();waitForUI(3000);
        assertFalse((boolean)value(value(a,"climate"),"visible"));
        assertNull(value(value(a,"climate"),"current"));
    }
    @Test public void leanbackLaunchAndMorePages()throws Exception{
        open(demo("云海市",0,false));demoArt();capture("home-night");
        press(DOWN);assertEquals(1,value(a,"page"));
        for(int i=0;i<3;i++)press(DOWN);
        assertEquals(2,value(a,"page"));press(BACK);assertEquals(0,value(a,"page"));
        press(RIGHT);press(OK);
        Intent launch=shadowOf(a).getNextStartedActivity();
        assertNotNull(launch);
        assertTrue(launch.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER));
        assertEquals(Library.PRIMARY[1],launch.getComponent().getPackageName());
    }
    private View tool(int index)throws Exception{
        return (View)((List<?>)value(a,"buttons")).get(index);
    }
    private void changeMarket(boolean enabled)throws Exception{
        ctx.getPackageManager().setApplicationEnabledSetting(Library.STORE,
            enabled?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP);
        ((LauncherApps.Callback)value(a,"changes")).onPackageChanged(Library.STORE,android.os.Process.myUserHandle());
        for(int i=0;i<80 && (tool(1).getVisibility()==View.VISIBLE)!=enabled;i++){
            shadowOf(Looper.getMainLooper()).idleFor(50,TimeUnit.MILLISECONDS);
            Thread.sleep(12);
        }
        assertEquals(enabled?View.VISIBLE:View.GONE,tool(1).getVisibility());
        assertEquals(tool(1).getVisibility(),((View)value(tool(1),"label")).getVisibility());
        assertEquals(1,value(a,"fullQueries"));
    }
    @Test public void missingMarketSkipsTransferInBothDirections()throws Exception{
        open(null,false);
        assertEquals(View.GONE,tool(1).getVisibility());
        assertTrue(tool(0).getLeft()>tool(1).getWidth());
        assertEquals(1526,((android.widget.FrameLayout.LayoutParams)tool(0).getLayoutParams()).leftMargin);
        press(RIGHT);press(RIGHT);press(UP);
        assertSame(tool(0),root.findFocus());
        press(RIGHT);assertSame(tool(2),root.findFocus());
        press(LEFT);assertSame(tool(0),root.findFocus());
        press(DOWN);assertEquals(2,value(a,"focus"));
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void disablingFocusedTransferAndRestoringMarketKeepsFocus()throws Exception{
        open(null);
        press(RIGHT);press(RIGHT);press(UP);
        assertSame(tool(1),root.findFocus());
        changeMarket(false);
        assertSame(tool(0),root.findFocus());assertEquals(-4,value(a,"focus"));
        press(RIGHT);assertSame(tool(2),root.findFocus());
        changeMarket(true);
        assertSame(tool(2),root.findFocus());
        assertEquals(1417,((android.widget.FrameLayout.LayoutParams)tool(0).getLayoutParams()).leftMargin);
        press(LEFT);assertSame(tool(1),root.findFocus());
        press(OK);
        Intent launch=shadowOf(a).getNextStartedActivity();
        assertNotNull(launch);assertEquals(Library.STORE,launch.getComponent().getPackageName());
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void marketDisappearsFromVisibleGridWithoutStealingSelectionOnReturn()throws Exception{
        open(null);
        press(DOWN);press(DOWN);press(DOWN);
        assertEquals("当贝市场",root.findFocus().getContentDescription());
        changeMarket(false);
        assertEquals(1,value(a,"page"));
        CharSequence neighbor=root.findFocus().getContentDescription();
        assertNotEquals("当贝市场",neighbor);
        for(Object card:(List<?>)value(a,"cards"))
            assertNotEquals("当贝市场",((View)card).getContentDescription());
        changeMarket(true);
        assertEquals(neighbor,root.findFocus().getContentDescription());
        press(LEFT);assertEquals("当贝市场",root.findFocus().getContentDescription());
    }
    @Test public void offlineDoesNotBlockKeysOrFakeTemperature()throws Exception{
        open(null);demoArt();waitForUI(3800);
        press(UP);press(OK);waitForUI(200);
        assertTrue(((View)value(a,"weather")).getContentDescription().toString().contains("选择城市"));
        assertEquals(Cities.class.getName(),shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        capture("home-offline");press(BACK);press(DOWN);press(OK);
        assertNotNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void longNameAndHomeWhileExpanded()throws Exception{
        open(demo("Long City Name Of The Coastal Highlands",96,false));demoArt();press(UP);
        assertTrue(((String)value(value(a,"weather"),"label")).contains("…"));
        assertTrue((float)value(value(a,"weather"),"width")<=336f);
        capture("home-long");press(OK);capture("home-long-open");
        controller.newIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        assertFalse((boolean)value(a,"expanded"));press(DOWN);assertEquals(0,value(a,"focus"));
    }

    private java.util.concurrent.CountDownLatch delayList()throws Exception{
        controller=Robolectric.buildActivity(Home.class);
        a=controller.get();
        var lane=(java.util.concurrent.ThreadPoolExecutor)value(a,"worker");
        var gate=new java.util.concurrent.CountDownLatch(1);
        for(int i=0;i<lane.getCorePoolSize();i++)lane.execute(()->{
            try{gate.await(12,TimeUnit.SECONDS);}
            catch(InterruptedException stop){Thread.currentThread().interrupt();}
        });
        controller.setup().windowFocusChanged(true);
        root=a.findViewById(android.R.id.content);
        assertFalse((boolean)value(a,"laidOut"));
        return gate;
    }
    private void awaitCards() throws Exception{
        for(int i=0;i<80 && !(boolean)value(a,"laidOut");i++){
            Thread.sleep(12);
            shadowOf(Looper.getMainLooper()).idleFor(2,TimeUnit.MILLISECONDS);
        }
        assertTrue((boolean)value(a,"laidOut"));
    }
    @Test public void firstPressBeforeDiscoveryIsDeliveredOnce()throws Exception{
        var gate=delayList();
        try{press(RIGHT);press(OK);press(OK);assertEquals(2,value(a,"pendingCount"));}
        finally{gate.countDown();}
        awaitCards();
        Intent i=shadowOf(a).getNextStartedActivity();
        assertNotNull(i);assertEquals(Library.PRIMARY[1],i.getComponent().getPackageName());
        assertNull(shadowOf(a).getNextStartedActivity());
        assertEquals(0,value(a,"pendingCount"));
    }
    @Test public void earlyDownAndUpReplayUsesTheSamePageRulesAsLiveKeys()throws Exception{
        var gate=delayList();
        try{press(RIGHT);press(DOWN);press(UP);press(OK);}
        finally{gate.countDown();}
        awaitCards();
        assertEquals(0,value(a,"page"));assertEquals(1,value(a,"focus"));
        Intent launch=shadowOf(a).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals(Library.PRIMARY[1],launch.getComponent().getPackageName());
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void openingFreezesUpAtPageBoundary()throws Exception{
        open(null);
        press(DOWN);press(OK);press(UP);
        assertTrue((boolean)value(a,"opening"));
        assertEquals(1,value(a,"page"));assertEquals(0,value(a,"focus"));
        press(BACK);press(UP);
        assertEquals(0,value(a,"page"));assertEquals(0,value(a,"focus"));
    }
    @SuppressWarnings("unchecked")
    @Test public void selectionTracksPackageAcrossPageAndFavoritesBoundaries()throws Exception{
        open(null);
        var replace=Home.class.getDeclaredMethod("applyTiles",List.class,Library.Origins.class);
        replace.setAccessible(true);
        var all=new java.util.ArrayList<>((List<Library.Tile>)value(a,"tiles"));
        var fewer=new java.util.ArrayList<>(all);fewer.remove(0);
        press(DOWN);
        assertEquals(1,value(a,"page"));assertEquals(0,value(a,"focus"));
        assertEquals(all.get(5).name,root.findFocus().getContentDescription());
        replace.invoke(a,fewer,value(a,"origins"));
        assertEquals(0,value(a,"page"));assertEquals(4,value(a,"focus"));
        assertEquals(all.get(5).name,root.findFocus().getContentDescription());
        replace.invoke(a,all,value(a,"origins"));
        assertEquals(1,value(a,"page"));assertEquals(0,value(a,"focus"));
        for(int i=0;i<3;i++)press(DOWN);
        assertEquals(2,value(a,"page"));assertEquals(0,value(a,"focus"));
        replace.invoke(a,fewer,value(a,"origins"));
        assertEquals(1,value(a,"page"));assertEquals(14,value(a,"focus"));
        assertEquals(all.get(20).name,root.findFocus().getContentDescription());
        press(OK);
        assertEquals(all.get(20).pkg,shadowOf(a).getNextStartedActivity().getComponent().getPackageName());
    }
    @Test public void staleDecodeStopsBeforeUploadOnPageChangeAndPause()throws Exception{
        open(null);
        var prepare=Home.class.getDeclaredMethod("preparePicture",Bitmap.class,int.class);
        prepare.setAccessible(true);
        int initial=(int)value(a,"artGeneration");
        Bitmap picture=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888);
        assertEquals(true,prepare.invoke(a,picture,initial));
        press(DOWN);
        assertEquals(false,prepare.invoke(a,picture,initial));
        int second=(int)value(a,"artGeneration");
        assertTrue(second>initial);
        controller.pause();
        assertEquals(false,prepare.invoke(a,picture,second));
        picture.recycle();
    }
    @Test public void firstPressCancelledByBackOrLossOfFocus()throws Exception{
        var gate=delayList();
        try{
            press(OK);press(BACK);
            assertEquals(0,value(a,"pendingCount"));
            press(OK);a.onWindowFocusChanged(false);
            assertEquals(0,value(a,"pendingCount"));
        }finally{gate.countDown();}
        awaitCards();
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void noLaunchAfterAStaleEarlyPress()throws Exception{
        var gate=delayList();
        try{
            press(OK);assertEquals(1,value(a,"pendingCount"));
            shadowOf(Looper.getMainLooper()).idleFor(500,TimeUnit.MILLISECONDS);
        }finally{gate.countDown();}
        awaitCards();
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void foregroundPoolIsBoundedAndWorkersRetire()throws Exception{
        open(null);
        var visible=(java.util.concurrent.ThreadPoolExecutor)value(a,"worker");
        var quiet=(java.util.concurrent.ThreadPoolExecutor)value(a,"extras");
        assertEquals(Runtime.getRuntime().availableProcessors()>=4?2:1,visible.getMaximumPoolSize());
        assertEquals(1,quiet.getMaximumPoolSize());
        assertTrue(visible.allowsCoreThreadTimeOut());assertTrue(quiet.allowsCoreThreadTimeOut());
        assertTrue(visible.getKeepAliveTime(TimeUnit.SECONDS)<=6);
        for(Object item:(List<?>)value(a,"favorites"))assertFalse(item instanceof ViewGroup);
    }
    @Test public void trimAndRefocusDoNotKeepStaleImages()throws Exception{
        open(null);waitForUI(2200);
        var more=(List<?>)value(a,"more");
        assertFalse(more.isEmpty());
        a.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW);
        for(Object card:more)assertNull(value(card,"image"));
        waitForUI(600);
        for(Object card:more)assertNull(value(card,"image"));
        press(DOWN);waitForUI(320);assertEquals(1,value(a,"page"));
        assertNotNull(root.findFocus());
        press(BACK);assertEquals(0,value(a,"page"));
        assertEquals("腾讯视频",root.findFocus().getContentDescription());
    }

    @Test public void openWatchFromCenterDoesNotOpenStockHome()throws Exception{
        app(Library.STOCK,-1,Intent.CATEGORY_LAUNCHER);
        open(demo("云海市",2,true),false);demoArt();
        for(Object t:(List<?>)value(a,"tiles"))assertNotEquals(Library.STOCK,((Library.Tile)t).pkg);
        assertTrue(tool(4).getWidth()>tool(4).getHeight()*1.8f);
        assertTrue(tool(4).getLeft()>tool(0).getRight());
        assertTrue(tool(4).getRight()<tool(2).getLeft());
        capture("watch-idle");
        press(RIGHT);press(RIGHT);press(UP);assertSame(tool(4),root.findFocus());
        assertEquals("影视直达",root.findFocus().getContentDescription());
        press(LEFT);assertSame(tool(0),root.findFocus());
        press(RIGHT);press(RIGHT);assertSame(tool(2),root.findFocus());
        press(LEFT);press(DOWN);assertEquals(2,value(a,"focus"));press(UP);
        capture("watch-entry");
        press(OK);press(OK);
        assertEquals(WatchHub.class.getName(),shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        assertNull(shadowOf(a).getNextStartedActivity());
        assertEquals(1,value(a,"fullQueries"));
    }
    @Test public void marketAndWatchAreIndependentTools()throws Exception{
        app(Library.STOCK,-1,Intent.CATEGORY_LAUNCHER);open(null);
        press(RIGHT);press(UP);
        for(int i:new int[]{0,4,1,2,3}){
            assertSame(tool(i),root.findFocus());press(RIGHT);
        }
        press(LEFT);press(LEFT);assertSame(tool(1),root.findFocus());
        press(OK);assertEquals(Library.STORE,shadowOf(a).getNextStartedActivity().getComponent().getPackageName());
    }
    @Test public void removingStockWhileFocusedDropsShortcutOnly()throws Exception{
        app(Library.STOCK,-1,Intent.CATEGORY_LAUNCHER);open(null,false);
        press(RIGHT);press(RIGHT);press(UP);assertSame(tool(4),root.findFocus());
        ctx.getPackageManager().setApplicationEnabledSetting(Library.STOCK,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
        ((LauncherApps.Callback)value(a,"changes")).onPackageChanged(Library.STOCK,android.os.Process.myUserHandle());
        for(int i=0;i<20&&tool(4).getVisibility()==View.VISIBLE;i++)waitForUI(120);
        assertEquals(View.GONE,tool(4).getVisibility());assertSame(tool(0),root.findFocus());
        assertEquals(1,value(a,"fullQueries"));assertNull(shadowOf(a).getNextStartedActivity());
    }

    @Test public void biliExitTargetsCurrentHomeWithoutTaskReset()throws Exception{
        app(Library.STOCK,-1,Intent.CATEGORY_LAUNCHER);open(null,false);
        press(RIGHT);press(RIGHT);press(OK);
        Intent it=shadowOf(a).getNextStartedActivity();
        assertEquals(GuardRule.BILI,it.getComponent().getPackageName());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_TASK_ON_HOME,it.getFlags());
        assertFalse(it.hasCategory(Intent.CATEGORY_HOME));
        assertNull(shadowOf(a).getNextStartedActivity());
    }
}
