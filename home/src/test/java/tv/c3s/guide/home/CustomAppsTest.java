package tv.c3s.guide.home;

import android.app.Application;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import java.io.*;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowToast;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

// Add, remove and reorder main-row apps with the remote only.
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class CustomAppsTest {
    Application ctx;Home a;View root;ActivityController<Home> controller;
    static final int UP=19,DOWN=20,LEFT=21,RIGHT=22,OK=23,BACK=4,MENU=82;
    static Object value(Object o,String name)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    private void app(String pkg,int index){
        ShadowPackageManager pm=shadowOf(ctx.getPackageManager());
        ComponentName component=new ComponentName(pkg,pkg+".Splash");
        ActivityInfo entry=pm.addActivityIfNotPresent(component);
        entry.enabled=true;entry.applicationInfo.enabled=true;entry.exported=true;
        entry.nonLocalizedLabel=index>=0?Library.NAMES[index]:"应用 "+pkg.substring(pkg.lastIndexOf('.')+1);
        pm.addOrUpdateActivity(entry);
        IntentFilter f=new IntentFilter(Intent.ACTION_MAIN);f.addCategory(Intent.CATEGORY_LAUNCHER);pm.addIntentFilterForActivity(component,f);
    }
    @Before public void prepare(){
        ctx=RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences(HomeApps.FILE,0).edit().clear().commit();
        for(int i=0;i<Library.PRIMARY.length;i++)app(Library.PRIMARY[i],i);
        for(int i=1;i<=15;i++)app("sample.demo.a"+i,-1);
    }
    @After public void shutdown(){if(controller!=null)controller.close();SkipService.forgetLaunch();}
    private void waitForUI(int ms)throws Exception{
        for(int i=0;i<10;i++){shadowOf(Looper.getMainLooper()).idleFor(ms/10,TimeUnit.MILLISECONDS);Thread.sleep(12);}
    }
    private void open(int first)throws Exception{
        controller=Robolectric.buildActivity(Home.class).setup().windowFocusChanged(true);
        a=controller.get();root=a.findViewById(android.R.id.content);
        for(int i=0;i<8;i++){waitForUI(140);if((boolean)value(a,"laidOut") && (int)value(a,"decoded")>=first)break;}
        assertEquals(first,value(a,"firstCount"));
    }
    private void press(int code){
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code)));
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code)));
    }
    private String row(int n)throws Exception{
        List<?> tiles=(List<?>)value(a,"tiles");StringBuilder b=new StringBuilder();
        for(int i=0;i<n;i++){if(i>0)b.append(',');b.append(value(tiles.get(i),"pkg"));}
        return b.toString();
    }
    private String saved(){return ctx.getSharedPreferences(HomeApps.FILE,0).getString(HomeApps.KEY,null);}
    private boolean menuOpen()throws Exception{Object m=value(a,"menu");return m!=null && (boolean)value(m,"open");}
    private void capture(String name)throws Exception{
        waitForUI(240);
        String shots=System.getProperty("shots");
        if(shots==null)return;
        HomeTest.demoBanners(a);
        Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(new File(shots,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}
        b.recycle();
    }
    static final String P=String.join(",",Library.PRIMARY[0],Library.PRIMARY[1],Library.PRIMARY[2],Library.PRIMARY[3],Library.PRIMARY[4]);

    static final String SIX=P+","+Library.PRIMARY[5];
    private void saveFive(){
        ctx.getSharedPreferences(HomeApps.FILE,0).edit().putString(HomeApps.KEY,P).commit();
    }
    @Test public void freshProfileAndShortSecondRowKeepTheSixthColumn()throws Exception{
        open(6);centered(6);assertNull(saved());assertEquals(SIX,row(6));
        var data=new java.util.ArrayList<Library.Tile>();
        for(Object tile:(List<?>)value(a,"natural"))data.add((Library.Tile)tile);
        var replace=Home.class.getDeclaredMethod("applyTiles",List.class,Library.Origins.class);
        replace.setAccessible(true);
        var shortList=new java.util.ArrayList<>(data.subList(0,5));
        shortList.add(data.get(data.size()-2));shortList.add(data.get(data.size()-1));
        replace.invoke(a,shortList,value(a,"origins"));
        centered(6);
        for(int i=0;i<5;i++)press(RIGHT);
        assertSame(card(5),root.findFocus());assertEquals(5,value(a,"focus"));
        press(DOWN);assertEquals(1,value(a,"page"));assertEquals(0,value(a,"focus"));
        press(UP);assertEquals(0,value(a,"page"));assertSame(card(5),root.findFocus());
        assertEquals(5,value(a,"focus"));assertNull(saved());
        replace.invoke(a,shortList.subList(0,3),value(a,"origins"));
        centered(3);assertNull(saved());
    }
    @Test public void menuAccessibilityClickOnlyAffectsCurrentSelection()throws Exception{
        open(6);press(MENU);
        View overlay=(View)value(a,"menu");
        assertTrue(overlay.isClickable());assertFalse(overlay.isFocusable());
        press(DOWN);press(DOWN);press(DOWN);
        assertTrue(overlay.performAccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null));
        assertFalse(menuOpen());assertNull(saved());assertFalse(overlay.performClick());
        press(MENU);
        assertTrue(overlay.performAccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null));
        assertFalse(menuOpen());assertEquals(5,value(a,"firstCount"));
        assertEquals(SIX.substring(SIX.indexOf(',')+1),saved());
        assertFalse(overlay.performClick());assertEquals(5,value(a,"firstCount"));
    }
    @Test public void weatherMenuStillOpensCitySelector()throws Exception{
        open(6);
        press(UP);assertEquals(-5,value(a,"focus"));
        press(MENU);assertFalse(menuOpen());
        Intent next=shadowOf(a).getNextStartedActivity();
        assertNotNull(next);assertEquals(Cities.class.getName(),next.getComponent().getClassName());
    }
    @Test public void sixDefaultAppsAndMenuElsewhereOpensSettings()throws Exception{
        open(6);
        assertEquals(SIX,row(6));assertNull(saved());
        press(UP);press(RIGHT);assertEquals(-4,value(a,"focus"));
        press(MENU);assertFalse(menuOpen());
        Intent next=shadowOf(a).getNextStartedActivity();
        assertNotNull(next);assertEquals(LauncherSettings.class.getName(),next.getComponent().getClassName());
    }
    private void hold()throws Exception{
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,OK)));
        waitForUI(400);
        assertTrue(a.dispatchKeyEvent(new KeyEvent(0,0,KeyEvent.ACTION_DOWN,OK,3)));
        waitForUI(400);
        assertTrue(a.dispatchKeyEvent(new KeyEvent(0,0,KeyEvent.ACTION_DOWN,OK,9)));
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,OK)));
    }
    private View card(int i)throws Exception{return (View)((List<?>)value(a,"favorites")).get(i);}
    @Test public void holdLiftsArrowsReflowOkDropsAndSaves()throws Exception{
        open(6);
        waitForUI(2500);// let the next row and remaining library art finish loading
        int decoded=(int)value(a,"decoded");
        hold();
        assertNull("holding must not open the app",shadowOf(a).getNextStartedActivity());
        assertEquals(0,value(a,"moving"));assertFalse(menuOpen());
        waitForUI(300);
        assertEquals(Home.LIFT,card(0).getScaleX(),.001f);
        assertEquals(Home.DIM,card(1).getAlpha(),.001f);assertEquals(1f,card(0).getAlpha(),.001f);
        capture("custom-lifted");
        press(RIGHT);
        // Neighbour slides back into slot 0 while the lifted app glides into slot 1.
        assertTrue(card(0).getTranslationX()>0);assertTrue(card(1).getTranslationX()<0);
        assertEquals("腾讯视频",card(1).getContentDescription());assertEquals("爱奇艺",card(0).getContentDescription());
        waitForUI(60);capture("custom-reflow-mid");
        waitForUI(400);
        assertEquals(0f,card(0).getTranslationX(),.5f);assertEquals(0f,card(1).getTranslationX(),.5f);
        assertEquals(Home.LIFT,card(1).getScaleX(),.001f);assertEquals(1f,card(0).getScaleX(),.001f);
        press(RIGHT);press(UP);press(DOWN);waitForUI(400);
        assertEquals(2,value(a,"moving"));assertEquals(2,value(a,"focus"));
        assertEquals("← →  移动        确定  放下        返回  取消",((TextView)value(a,"subtitle")).getText().toString());
        capture("custom-moving");
        press(OK);assertEquals(-1,value(a,"moving"));
        waitForUI(400);
        for(int i=0;i<6;i++){assertEquals(1f,card(i).getScaleX(),.001f);assertEquals(1f,card(i).getAlpha(),.001f);}
        capture("custom-dropped");
        String want=String.join(",",Library.PRIMARY[1],Library.PRIMARY[2],Library.PRIMARY[0],Library.PRIMARY[3],Library.PRIMARY[4],Library.PRIMARY[5]);
        assertEquals(want,row(6));assertEquals(want,saved());
        assertEquals("腾讯视频",root.findFocus().getContentDescription());
        assertEquals(1,value(a,"fullQueries"));assertEquals(0,value(a,"packageQueries"));
        assertEquals(decoded,value(a,"decoded"));
        press(OK);Intent launch=shadowOf(a).getNextStartedActivity();
        assertEquals(Library.PRIMARY[0],launch.getComponent().getPackageName());
    }
    @Test public void systemLongPressFlagLiftsImmediately()throws Exception{
        open(6);
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,OK)));
        assertTrue(a.dispatchKeyEvent(new KeyEvent(0,0,KeyEvent.ACTION_DOWN,OK,1,0,0,0,KeyEvent.FLAG_LONG_PRESS)));
        assertEquals(0,value(a,"moving"));
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,OK)));
        assertNull(shadowOf(a).getNextStartedActivity());assertEquals(0,value(a,"moving"));
        press(RIGHT);press(OK);waitForUI(400);
        assertEquals(String.join(",",Library.PRIMARY[1],Library.PRIMARY[0],Library.PRIMARY[2],Library.PRIMARY[3],Library.PRIMARY[4],Library.PRIMARY[5]),saved());
    }
    @Test public void backOrMenuCancelsAndRestores()throws Exception{
        open(6);
        press(RIGHT);hold();assertEquals(1,value(a,"moving"));
        press(RIGHT);press(RIGHT);press(BACK);
        assertEquals(-1,value(a,"moving"));assertEquals(SIX,row(6));assertNull(saved());
        assertEquals(1,value(a,"focus"));
        waitForUI(400);
        for(int i=0;i<5;i++){assertEquals(0f,card(i).getTranslationX(),.5f);assertEquals(1f,card(i).getScaleX(),.001f);}
        hold();press(LEFT);press(MENU);
        assertEquals(SIX,row(6));assertNull(saved());assertFalse(menuOpen());
        assertNull(shadowOf(a).getNextStartedActivity());
        // A quick press still opens the app on release.
        press(OK);assertEquals(Library.PRIMARY[1],shadowOf(a).getNextStartedActivity().getComponent().getPackageName());
    }
    @Test public void removeAddAndPersistAcrossRestart()throws Exception{
        saveFive();open(5);
        press(RIGHT);press(MENU);capture("custom-menu-home");press(OK);
        assertEquals(4,value(a,"firstCount"));centered(4);
        String four=String.join(",",Library.PRIMARY[0],Library.PRIMARY[2],Library.PRIMARY[3],Library.PRIMARY[4]);
        assertEquals(four,saved());assertEquals("爱奇艺 removed",ShadowToast.getTextOfLatestToast().contains("爱奇艺")?"爱奇艺 removed":"");
        assertEquals(1,value(a,"focus"));assertEquals("哔哩哔哩",root.findFocus().getContentDescription());
        // Add a sideloaded app from the more pages.
        press(DOWN);assertEquals(1,value(a,"page"));
        List<?> tiles=(List<?>)value(a,"tiles");
        int f=(int)value(a,"focus");Object target=tiles.get(4+f);
        String pkg=(String)value(target,"pkg");
        press(MENU);assertTrue(menuOpen());capture("custom-menu-more");
        press(OK);
        assertEquals(5,value(a,"firstCount"));assertEquals(four+","+pkg,saved());
        assertEquals(1,value(a,"page"));
        press(RIGHT);
        String sixth=(String)value(tiles.get(5+(int)value(a,"focus")),"pkg");
        press(MENU);press(OK);
        String six=four+","+pkg+","+sixth;
        assertEquals(6,value(a,"firstCount"));assertEquals(six,saved());
        // A seventh app cannot evict an existing pin.
        press(RIGHT);press(MENU);press(OK);
        assertTrue(ShadowToast.getTextOfLatestToast().contains("最多 6 个"));
        assertEquals(six,saved());
        press(MENU);press(BACK);assertFalse(menuOpen());
        press(BACK);assertEquals(0,value(a,"page"));
        controller.pause().stop().destroy();
        controller=null;
        open(6);
        assertEquals(six,row(6));
        capture("custom-restored");
    }
    @Test public void encodeKeepsFirstSixDistinctValidApps(){
        List<String> entries=java.util.Arrays.asList("pkg.a","pkg.a","","pkg.b","pkg.c","pkg.d","pkg.d","pkg.e","pkg.f","pkg.g");
        assertEquals("pkg.a,pkg.b,pkg.c,pkg.d,pkg.e,pkg.f",HomeApps.encode(entries));
        assertEquals(6,HomeApps.decode(String.join(",",entries)).size());
    }
    private void centered(int n)throws Exception{
        ViewGroup layer=(ViewGroup)value(a,"favoriteLayer");
        int slots=n;
        int visible=0;
        var first=(android.widget.FrameLayout.LayoutParams)card(0).getLayoutParams();
        boolean[] occupied=new boolean[slots];
        for(int i=0;i<layer.getChildCount();i++){
            View tile=layer.getChildAt(i);
            if(tile.getVisibility()!=View.VISIBLE)continue;
            var p=(android.widget.FrameLayout.LayoutParams)tile.getLayoutParams();
            assertEquals(first.topMargin,p.topMargin);
            assertEquals(first.width,p.width);
            int x=p.leftMargin-first.leftMargin;
            assertEquals(0,x%first.width);
            int column=x/first.width;
            assertTrue(column>=0 && column<slots);
            assertFalse("two visible tiles in one column",occupied[column]);
            occupied[column]=true;visible++;
        }
        assertEquals(slots,visible);
        assertEquals(1920f,2*(first.leftMargin+layer.getTranslationX())+first.width*slots,1f);
        assertEquals(n,((List<?>)value(a,"cards")).size());
    }
    @Test public void fiveRealPinsStayFiveAndEndWithAnApp()throws Exception{
        saveFive();open(5);centered(5);
        for(int i=0;i<4;i++)press(RIGHT);
        hold();press(RIGHT);
        assertEquals(4,value(a,"moving"));assertEquals(P,row(5));
        press(BACK);press(RIGHT);press(RIGHT);
        assertSame(card(4),root.findFocus());assertEquals(4,value(a,"focus"));
        assertEquals(P,saved());assertEquals(P,row(5));
        press(DOWN);assertEquals(1,value(a,"page"));assertEquals(4,value(a,"focus"));
        assertEquals(18,((List<?>)value(a,"cards")).size());
        press(UP);assertEquals(0,value(a,"page"));assertSame(card(4),root.findFocus());
        press(LEFT);assertSame(card(3),root.findFocus());
        assertEquals(P,saved());assertEquals(P,row(5));
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void adjacentPinKeepsOrderSixthSlotAndSixColumnGrid()throws Exception{
        // An upgrade must not auto-fill a saved five-card row.
        saveFive();open(5);centered(5);
        String six=P+","+Library.PRIMARY[5];
        press(DOWN);press(MENU);press(OK); // The combined order did not change.
        assertEquals(6,value(a,"firstCount"));assertEquals(six,saved());assertEquals(six,row(6));
        press(BACK);centered(6);
        for(int i=0;i<6;i++)press(RIGHT);
        assertEquals(5,value(a,"focus"));assertSame(card(5),root.findFocus());
        capture("custom-sixth");
        press(UP);assertEquals(-2,value(a,"focus"));
        press(DOWN);assertEquals(5,value(a,"focus"));
        press(DOWN);assertEquals(1,value(a,"page"));assertEquals(5,value(a,"focus"));
        assertEquals(18,((List<?>)value(a,"cards")).size());
        press(RIGHT);assertEquals(5,value(a,"focus"));
        press(DOWN);assertEquals(11,value(a,"focus"));
        press(DOWN);assertEquals(17,value(a,"focus"));
        press(DOWN);assertEquals(2,value(a,"page"));assertEquals(5,value(a,"focus"));
        press(UP);assertEquals(1,value(a,"page"));assertEquals(17,value(a,"focus"));
        press(UP);press(UP);press(UP);assertEquals(0,value(a,"page"));assertEquals(5,value(a,"focus"));
        hold();press(RIGHT);assertEquals(5,value(a,"moving"));
        press(LEFT);assertEquals(4,value(a,"moving"));assertTrue(card(4).getTranslationZ()>card(5).getTranslationZ());
        press(BACK);waitForUI(350);
        assertEquals(5,value(a,"focus"));assertEquals(six,row(6));assertEquals(six,saved());
        press(MENU);press(OK); // Unpinning the same item also leaves the combined order intact.
        assertEquals(5,value(a,"firstCount"));assertEquals(P,saved());centered(5);
        assertEquals(4,value(a,"focus"));assertEquals(1,value(a,"fullQueries"));
    }
    @Test public void emptyRowAndDamagedPrefs()throws Exception{
        ctx.getSharedPreferences(HomeApps.FILE,0).edit().putString(HomeApps.KEY,"..,bad,"+Library.PRIMARY[Library.PRIMARY.length-1]+",gone.app").commit();
        open(1);centered(1);
        assertEquals(Library.PRIMARY[Library.PRIMARY.length-1],row(1));
        press(MENU);press(OK);
        assertEquals(0,value(a,"firstCount"));assertEquals("",saved());
        assertEquals("focus="+value(a,"focus")+" view="+root.findFocus()+" cards="+((List<?>)value(a,"cards")).size()+" page="+value(a,"page"),-4,value(a,"focus"));
        press(BACK);
        press(MENU);
        Intent next=shadowOf(a).getNextStartedActivity();
        assertNotNull(next);
    }

    private void writeTile(File file,int width,Bitmap.CompressFormat format)throws Exception{
        Bitmap b=Bitmap.createBitmap(width,198,Bitmap.Config.ARGB_8888);
        b.eraseColor(0xffcc5522);
        try(FileOutputStream out=new FileOutputStream(file)){assertTrue(b.compress(format,96,out));}
        b.recycle();
    }
    @Test public void importedTileReloadAndRevertKeepThePinOrder()throws Exception{
        String pkg=Library.PRIMARY[0];
        File file=new File(ctx.getExternalFilesDir(null),"tile-"+pkg+".jpg");
        open(6);
        try{
            assertNull(LocalTile.read(ctx,"../"+pkg));
            writeTile(file,351,Bitmap.CompressFormat.JPEG);assertNull(LocalTile.read(ctx,pkg));
            writeTile(file,352,Bitmap.CompressFormat.PNG);assertNull(LocalTile.read(ctx,pkg));
            try(RandomAccessFile f=new RandomAccessFile(file,"rw")){f.setLength(262145);}
            assertNull(LocalTile.read(ctx,pkg));
            writeTile(file,352,Bitmap.CompressFormat.JPEG);
            int generation=(int)value(a,"artGeneration");
            press(MENU);press(DOWN);press(DOWN);press(OK);waitForUI(400);
            assertFalse(menuOpen());assertTrue((int)value(a,"artGeneration")>generation);
            assertNotNull(LocalTile.read(ctx,pkg));assertTrue((boolean)value(card(0),"loaded"));
            BitmapShader image=(BitmapShader)value(card(0),"image");assertNotNull(image);
            Bitmap sample=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
            Paint brush=new Paint();brush.setShader(image);new Canvas(sample).drawPaint(brush);
            assertEquals(204,Color.red(sample.getPixel(0,0)),4);
            press(MENU);press(DOWN);press(DOWN);press(DOWN);press(OK);waitForUI(300);
            assertNull(LocalTile.read(ctx,pkg));assertTrue(file.isFile());
            assertTrue((boolean)value(card(0),"loaded"));
            assertEquals(SIX,row(6));assertNull(saved());assertEquals(0,value(a,"focus"));
            press(MENU);press(DOWN);press(DOWN);press(OK);waitForUI(300);
            assertNotNull(LocalTile.read(ctx,pkg));
        }finally{java.nio.file.Files.deleteIfExists(file.toPath());}
    }
}
