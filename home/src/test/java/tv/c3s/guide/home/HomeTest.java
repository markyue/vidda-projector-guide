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
        ctx.getSharedPreferences(BootMode.FILE,0).edit().clear().commit();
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
            if((int)value(a,"decoded")>=6 && value(a,"wallpaper")!=null && (boolean)value(value(a,"climate"),"ready"))break;
        }
        assertEquals(6,value(a,"firstCount"));
        assertEquals(6,((List<?>)value(a,"cards")).size());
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
    // Original, synthetic artwork for documentation only. All dimensions are card-local.
    private static final class PreviewTile {
        static final String[] NAMES={"影院","音乐","相册","电台","调节","夜读","天气","书架","直播","文件","云盘"};
        static final int[][] COLORS={
            {0xff28c1f6,0xff1764de,0xff1932a5},{0xffff946a,0xfffa465f,0xffc31a57},
            {0xfffffbf2,0xfff3ece6,0xffd4dcee},{0xffb38afa,0xff7951d5,0xff4838ad},
            {0xff5ad8c4,0xff199f9e,0xff0e637c},{0xff6984ae,0xff425380,0xff27345e},
            {0xfff8ba79,0xffe08856,0xffc76352},{0xff7fc3bf,0xff398b91,0xff26677b},
            {0xff9a9ad5,0xff696ab1,0xff485491},{0xff77b9de,0xff418bc3,0xff2c639c},
            {0xff78c5ae,0xff4d9c8c,0xff306d78}
        };
        final Bitmap bitmap=Bitmap.createBitmap(504,296,Bitmap.Config.ARGB_8888);
        final Canvas c=new Canvas(bitmap);
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        PreviewTile(int id,int palette){
            c.scale(2,2);
            p.setShader(new LinearGradient(70,-35,180,173,COLORS[palette],null,Shader.TileMode.CLAMP));
            c.drawPaint(p);
            p.setShader(new RadialGradient(77,4,137,0x44ffffff,0x00ffffff,Shader.TileMode.CLAMP));
            c.drawPaint(p);
            c.translate(126,74);
            raised();
            switch(id){
                case 0: cinema();break;
                case 1:
                    int[] bars={12,23,34,19,29,16,9};
                    for(int i=0;i<bars.length;i++){
                        float x=(i-3)*13;
                        c.drawRoundRect(x-4.5f,-bars[i],x+4.5f,bars[i],5,5,p);
                    }
                    break;
                case 2: photos();break;
                case 3:
                    c.drawRoundRect(-14,-37,14,9,14,14,p);
                    p.setStrokeWidth(6);p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);
                    c.drawArc(-24,-28,24,20,0,180,false,p);
                    c.drawLine(0,20,0,33,p);c.drawLine(-13,34,13,34,p);
                    for(int side:new int[]{-1,1}){
                        c.save();c.scale(side,1);
                        c.drawArc(-31,-43,31,19,-20,40,false,p);
                        c.drawArc(-43,-55,43,31,-24,48,false,p);
                        c.restore();
                    }
                    break;
                case 4:
                    for(int row=-1;row<=1;row++){
                        int y=row*24,x=row==0?19:row==-1?-14:-6;
                        flat(0x80093456);c.drawRoundRect(-41,y-3,41,y+3,3,3,p);
                        raised();c.drawCircle(x,y,10,p);
                    }
                    break;
                case 5:
                    Path moon=new Path(),cut=new Path();
                    moon.addCircle(-3,0,33,Path.Direction.CW);
                    cut.addCircle(11,-13,30,Path.Direction.CW);
                    moon.op(cut,Path.Op.DIFFERENCE);c.drawPath(moon,p);
                    c.drawCircle(20,-20,6,p);c.drawCircle(35,-3,3,p);
                    break;
                case 6:
                    c.drawCircle(0,0,20,p);
                    for(int i=0;i<8;i++){c.drawRoundRect(-3,-38,3,-27,3,3,p);c.rotate(45);}
                    break;
                case 7:
                    for(int i=0;i<3;i++)c.drawRoundRect(-34+i*18,-28,-21+i*18,28,4,4,p);
                    c.rotate(-18,34,28);c.drawRoundRect(22,-25,35,28,4,4,p);
                    break;
                case 8:
                    c.drawCircle(0,0,9,p);
                    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(6);p.setStrokeCap(Paint.Cap.ROUND);
                    for(int r:new int[]{22,37})for(int start:new int[]{-46,134})c.drawArc(-r,-r,r,r,start,92,false,p);
                    break;
                case 9:
                    c.drawRoundRect(-39,-29,-4,-1,7,7,p);
                    c.drawRoundRect(-39,-20,39,29,7,7,p);break;
                case 10:
                    Path cloud=new Path();
                    cloud.addCircle(-21,6,19,Path.Direction.CW);
                    cloud.addCircle(2,-3,26,Path.Direction.CW);
                    cloud.addCircle(25,10,15,Path.Direction.CW);
                    cloud.addRect(-21,0,25,25,Path.Direction.CW);c.drawPath(cloud,p);break;
            }
        }
        void flat(int color){p.clearShadowLayer();p.setShader(null);p.setColor(color);}
        void raised(){
            p.setColor(Color.WHITE);
            p.setShader(new LinearGradient(0,-28,0,36,0xffffffff,0xffe5effe,Shader.TileMode.CLAMP));
            p.setShadowLayer(5,0,3,0x46082854);
        }
        void cinema(){
            // The play triangle is a window into the blue beneath the clapperboard.
            Path body=new Path();body.setFillType(Path.FillType.EVEN_ODD);
            body.addRoundRect(-40,-11,40,35,8,8,Path.Direction.CW);
            body.moveTo(-8,2);body.quadTo(-8,-2,-4,0);body.lineTo(14,10);
            body.quadTo(18,12,14,14);body.lineTo(-4,24);body.quadTo(-8,26,-8,22);body.close();
            c.drawPath(body,p);
            c.rotate(-10,-40,-16);
            c.drawRoundRect(-40,-30,40,-16,4,4,p);
            flat(0xff328be9);c.skew(-.55f,0);
            for(int i=-42;i<=7;i+=19)c.drawRect(i,-30,i+9,-16,p);
        }
        void photos(){
            c.save();c.rotate(-12);c.drawRoundRect(-44,-30,32,25,7,7,p);
            flat(0xff7794c1);c.drawRoundRect(-39,-25,27,20,4,4,p);c.restore();
            c.rotate(8);raised();c.drawRoundRect(-34,-26,44,32,7,7,p);
            flat(0xff90d7fa);c.drawRoundRect(-29,-21,39,27,4,4,p);
            flat(0xffffed9a);c.drawCircle(22,-8,7,p);
            Path ridge=new Path();
            ridge.moveTo(-29,13);ridge.lineTo(-9,-8);ridge.lineTo(26,26);ridge.lineTo(-29,26);ridge.close();
            flat(0xff25839c);c.drawPath(ridge,p);
            ridge.rewind();ridge.moveTo(-29,22);ridge.cubicTo(-5,23,15,-1,39,4);
            ridge.lineTo(39,23);ridge.quadTo(39,27,35,27);ridge.lineTo(-25,27);
            ridge.quadTo(-29,27,-29,23);ridge.close();flat(0xff35ba94);c.drawPath(ridge,p);
        }
    }
    static void demoBanners(Home owner)throws Exception{
        for(String group:new String[]{"favorites","more"}){
            List<?> pool=(List<?>)value(owner,group);
            for(int i=0;i<pool.size();i++){
                Object tile=pool.get(i);
                Library.Tile item=(Library.Tile)value(tile,"item");
                if(item==null)continue;
                int index=Library.index(item.pkg);
                if(index<0)index=Library.PRIMARY.length+i;
                int id=index%PreviewTile.NAMES.length;
                int palette=index<11 || id==2?id:5+(index*5)%6;
                PreviewTile demo=new PreviewTile(id,palette);
                // Keep the actual package, launch target and accessibility assertions intact.
                Field label=tile.getClass().getDeclaredField("label");
                label.setAccessible(true);label.set(tile,PreviewTile.NAMES[id]);
                var picture=tile.getClass().getDeclaredMethod("picture",Bitmap.class);
                picture.setAccessible(true);picture.invoke(tile,demo.bitmap);
            }
        }
    }
    private void demoArt()throws Exception{demoBanners(a);}
    private void capture(String name)throws Exception{
        waitForUI(240);
        String shots=System.getProperty("shots");
        if(shots==null)return;
        demoBanners(a);
        Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(new File(shots,name+".png"))){
            b.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        b.recycle();
    }
    @Test public void documentationPreviewWithSyntheticAppsAndClock()throws Exception{
        app(Library.STOCK,-1,Intent.CATEGORY_LAUNCHER);
        open(demo("云海市",2,true),false);waitForUI(450);demoArt();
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
    @Test public void backStartsSaverWithoutOpeningTheSelectedTile()throws Exception{
        open(null,false);waitForUI(750);
        Aerial flight=(Aerial)value(a,"flight");
        flight.asset(null,true); // Intent and gesture handling only, no decoder used.
        press(RIGHT);
        press(BACK);assertTrue(flight.showing());assertEquals(1,value(a,"focus"));
        assertTrue(a.dispatchKeyEvent(new KeyEvent(0,0,KeyEvent.ACTION_DOWN,BACK,2)));
        assertTrue(flight.showing());press(OK);assertFalse(flight.showing());
        assertNull(shadowOf(a).getNextStartedActivity());assertEquals(1,value(a,"focus"));
        a.onBackPressed();assertTrue(flight.showing());
        a.onBackPressed();assertFalse(flight.showing());
        press(DOWN);press(BACK);assertFalse(flight.showing());assertEquals(0,value(a,"page"));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,OK));
        press(BACK);
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,OK));
        assertNull(shadowOf(a).getNextStartedActivity());assertFalse(flight.showing());
        long held=SystemClock.uptimeMillis();waitForUI(40);
        a.onWindowFocusChanged(false);a.onWindowFocusChanged(true);
        a.dispatchKeyEvent(new KeyEvent(held,SystemClock.uptimeMillis(),KeyEvent.ACTION_DOWN,BACK,0));
        assertFalse("Never start the saver on the exit key of another app",flight.showing());
        press(BACK);assertTrue("A fresh gesture needs no arbitrary waiting period",flight.showing());
    }
    @Test public void clockPickerIsModalAndCancelRestoresWeight()throws Exception{
        open(demo("云海市",2,true));
        TextView time=(TextView)value(a,"clock");
        assertEquals(500,time.getTypeface().getWeight());
        press(UP);press(OK);press(LEFT);
        ClockPanel panel=(ClockPanel)value(a,"clockPanel");
        assertFalse((boolean)value(a,"expanded"));assertTrue(panel.isOpen());
        press(RIGHT);assertEquals(600,time.getTypeface().getWeight());
        press(UP);press(DOWN);assertEquals(-5,value(a,"focus"));
        assertFalse(((Aerial)value(a,"flight")).showing());
        capture("clock-picker");press(BACK);
        assertFalse(panel.isOpen());assertEquals(500,time.getTypeface().getWeight());
        press(LEFT);press(LEFT);press(OK);assertFalse(panel.isOpen());
        assertEquals(400,time.getTypeface().getWeight());assertEquals(false,value(a,"expanded"));
        press(LEFT);press(RIGHT);controller.pause();
        assertFalse(panel.isOpen());assertEquals(400,time.getTypeface().getWeight());
        ctx.getSharedPreferences("clock_style",0).edit().clear().commit();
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
    @Test public void scrollRevealsEighteenRealAppsAndHidesAllRowsOnReturn()throws Exception{
        app(Library.STOCK,-1,Intent.CATEGORY_LAUNCHER);
        open(demo("云海市",2,true),false);
        waitForUI(1900);demoArt();
        ((TextView)value(a,"clock")).setText("20:30");
        ((TextView)value(a,"day")).setText("5月1日  周五");
        ViewGroup layer=(ViewGroup)value(a,"moreLayer");
        assertEquals(View.INVISIBLE,layer.getVisibility());
        assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS,layer.getDescendantFocusability());
        List<?> more=(List<?>)value(a,"more");
        assertTrue(more.size()>=6);
        View firstTile=(View)more.get(0);
        int[] pos=new int[2];
        firstTile.getLocationInWindow(pos);
        int parked=pos[1];
        assertTrue("the next row must be below the screen",parked>=root.getHeight());
        for(int i=0;i<5;i++)press(RIGHT);
        assertEquals(5,value(a,"focus"));assertEquals(6,value(a,"firstCount"));
        assertSame(((List<?>)value(a,"favorites")).get(5),root.findFocus());
        capture("home-edge");
        for(int i=0;i<5;i++)press(LEFT);
        press(DOWN);assertEquals(1,value(a,"page"));assertEquals(0,value(a,"focus"));
        assertNull(shadowOf(a).getNextStartedActivity());
        waitForUI(550);
        assertEquals(View.VISIBLE,layer.getVisibility());
        assertSame(firstTile,root.findFocus());
        assertEquals(ViewGroup.FOCUS_AFTER_DESCENDANTS,layer.getDescendantFocusability());
        firstTile.getLocationInWindow(pos);
        assertTrue(pos[1]>0 && pos[1]+firstTile.getHeight()<root.getHeight());
        List<?> grid=(List<?>)value(a,"cards");
        assertEquals(18,grid.size());
        for(int i=0;i<grid.size();i++){
            View v=(View)grid.get(i);
            assertEquals(View.VISIBLE,v.getVisibility());
            assertEquals(((View)grid.get(i%6)).getLeft(),v.getLeft());
            assertEquals(((View)grid.get(i-i%6)).getTop(),v.getTop());
            if(i%6!=0)assertTrue(v.getLeft()>((View)grid.get(i-1)).getLeft());
            if(i>=6)assertTrue(v.getTop()>((View)grid.get(i-6)).getTop());
        }
        capture("home-grid");
        press(BACK);waitForUI(550);
        assertEquals(0,value(a,"page"));assertEquals(6,((List<?>)value(a,"cards")).size());
        firstTile.getLocationInWindow(pos);
        assertEquals(View.INVISIBLE,layer.getVisibility());assertEquals(parked,pos[1]);assertEquals(1,value(a,"fullQueries"));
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
        waitForUI(500);
    }
    @Test public void threeFixedToolsAreAlwaysVisibleWithoutFocus()throws Exception{
        open(null,false);
        List<?> buttons=(List<?>)value(a,"buttons");
        assertEquals("fixed tools only: 看电视 / 影视点播 / 设置",3,buttons.size());
        String[] names={"看电视","影视点播","设置"};
        int previousRight=0;
        for(int i=0;i<3;i++){
            View t=tool(i);
            assertEquals(names[i],t.getContentDescription());
            assertEquals(View.VISIBLE,t.getVisibility());
            assertTrue(t.isClickable());assertTrue(t.isFocusable());
            assertTrue("row must not depend on focus",t.getWidth()>0 && t.getWidth()==t.getHeight());
            assertEquals(1f,((View)value(t,"label")).getAlpha(),.001f);
            assertTrue(t.getLeft()>previousRight);previousRight=t.getRight();
            assertTrue(t.getRight()<root.getWidth());
        }
        capture("home-fixed-tools");
    }
    @Test public void liveToolStartsTheLightLiveApp()throws Exception{
        open(null);
        press(UP);press(RIGHT);
        assertSame(tool(0),root.findFocus());
        assertEquals("看电视",root.findFocus().getContentDescription());
        capture("home-tool-live-focus");
        press(OK);
        Intent launch=shadowOf(a).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals("tv.c3s.guide.live",launch.getComponent().getPackageName());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_TASK_ON_HOME,launch.getFlags());
        assertFalse(launch.hasCategory(Intent.CATEGORY_HOME));
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void settingsToolOpensTheSettingsPage()throws Exception{
        open(null);
        press(UP);press(RIGHT);press(RIGHT);press(RIGHT);
        assertSame(tool(2),root.findFocus());
        assertEquals("设置",root.findFocus().getContentDescription());
        capture("home-tool-settings-focus");
        press(OK);
        assertEquals(LauncherSettings.class.getName(),shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void fixedToolFocusOrderClampsAndMapsColumns()throws Exception{
        open(null);
        press(UP);assertEquals(-5,value(a,"focus"));
        press(RIGHT);assertSame(tool(0),root.findFocus());assertEquals(-4,value(a,"focus"));
        press(RIGHT);assertSame(tool(1),root.findFocus());assertEquals(-3,value(a,"focus"));
        press(RIGHT);assertSame(tool(2),root.findFocus());assertEquals(-2,value(a,"focus"));
        press(RIGHT);assertSame(tool(2),root.findFocus());assertEquals(-2,value(a,"focus"));
        press(LEFT);assertEquals(-3,value(a,"focus"));
        press(LEFT);assertEquals(-4,value(a,"focus"));
        press(LEFT);assertEquals(-5,value(a,"focus"));
        press(DOWN);assertEquals(0,value(a,"focus"));
        press(RIGHT);press(RIGHT);press(UP);
        assertSame(tool(1),root.findFocus());assertEquals(-3,value(a,"focus"));
        press(DOWN);assertEquals(2,value(a,"focus"));
        for(int i=0;i<3;i++)press(RIGHT);assertEquals(5,value(a,"focus"));
        press(UP);assertSame(tool(2),root.findFocus());assertEquals(-2,value(a,"focus"));
        press(DOWN);assertEquals(5,value(a,"focus"));
    }
    @Test public void fixedToolsStayPutWhenTheMarketChanges()throws Exception{
        open(null);
        press(UP);press(RIGHT);press(RIGHT);
        assertSame(tool(1),root.findFocus());
        changeMarket(false);
        assertEquals(View.VISIBLE,tool(1).getVisibility());
        assertSame(tool(1),root.findFocus());
        changeMarket(true);
        assertSame(tool(1),root.findFocus());
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void marketDisappearsFromVisibleGridWithoutStealingSelectionOnReturn()throws Exception{
        open(null);
        int slot=Library.PRIMARY.length-(int)value(a,"firstCount");
        press(DOWN);
        for(int i=0;i<slot/6;i++)press(DOWN);
        for(int i=0;i<slot%6;i++)press(RIGHT);
        assertEquals(slot,value(a,"focus"));
        assertEquals("当贝市场",root.findFocus().getContentDescription());
        changeMarket(false);
        assertEquals(1,value(a,"page"));
        CharSequence neighbor=root.findFocus().getContentDescription();
        assertNotEquals("当贝市场",neighbor);
        for(Object card:(List<?>)value(a,"cards"))
            assertNotEquals("当贝市场",((View)card).getContentDescription());
        changeMarket(true);
        assertEquals(neighbor,root.findFocus().getContentDescription());
        assertEquals(slot+1,value(a,"focus"));
        if(slot%6==5){
            // The selected neighbour moved to the first column of the next row.
            press(UP);for(int i=0;i<5;i++)press(RIGHT);
        }else press(LEFT);
        assertEquals("当贝市场",root.findFocus().getContentDescription());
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
        assertEquals(all.get(6).name,root.findFocus().getContentDescription());
        replace.invoke(a,fewer,value(a,"origins"));
        assertEquals(0,value(a,"page"));assertEquals(5,value(a,"focus"));
        assertEquals(all.get(6).name,root.findFocus().getContentDescription());
        replace.invoke(a,all,value(a,"origins"));
        assertEquals(1,value(a,"page"));assertEquals(0,value(a,"focus"));
        for(int i=0;i<3;i++)press(DOWN);
        assertEquals(2,value(a,"page"));assertEquals(0,value(a,"focus"));
        replace.invoke(a,fewer,value(a,"origins"));
        assertEquals(1,value(a,"page"));assertEquals(17,value(a,"focus"));
        assertEquals(all.get(24).name,root.findFocus().getContentDescription());
        press(OK);
        assertEquals(all.get(24).pkg,shadowOf(a).getNextStartedActivity().getComponent().getPackageName());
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
        assertEquals(18,more.size());
        a.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW);
        for(Object card:more)assertNull(value(card,"image"));
        waitForUI(600);
        for(Object card:more)assertNull(value(card,"image"));
        press(DOWN);waitForUI(320);assertEquals(1,value(a,"page"));
        assertNotNull(root.findFocus());
        press(BACK);assertEquals(0,value(a,"page"));
        assertEquals("腾讯视频",root.findFocus().getContentDescription());
    }

    @Test public void vodToolOpensWatchHubWithoutStockShortcut()throws Exception{
        app(Library.STOCK,-1,Intent.CATEGORY_LAUNCHER);
        open(demo("云海市",2,true),false);
        for(Object t:(List<?>)value(a,"tiles"))assertNotEquals(Library.STOCK,((Library.Tile)t).pkg);
        press(UP);press(RIGHT);press(RIGHT);
        assertSame(tool(1),root.findFocus());
        assertEquals("影视点播",root.findFocus().getContentDescription());
        capture("home-tool-vod-focus");
        press(OK);
        assertEquals(WatchHub.class.getName(),shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        assertNull(shadowOf(a).getNextStartedActivity());
        assertEquals(1,value(a,"fullQueries"));
    }
    @Test public void removingStockWhileWatchIsFocusedKeepsFixedTools()throws Exception{
        app(Library.STOCK,-1,Intent.CATEGORY_LAUNCHER);open(null,false);
        press(UP);press(RIGHT);press(RIGHT);assertSame(tool(1),root.findFocus());
        ctx.getPackageManager().setApplicationEnabledSetting(Library.STOCK,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
        ((LauncherApps.Callback)value(a,"changes")).onPackageChanged(Library.STOCK,android.os.Process.myUserHandle());
        waitForUI(600);
        assertEquals(View.VISIBLE,tool(1).getVisibility());
        assertSame(tool(1),root.findFocus());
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
    @Test public void returningToHomeLoadsAndRestoresSceneWithoutRestartingOrLosingFocus()throws Exception{
        open(null);press(RIGHT);
        File dir=a.getExternalFilesDir(null);
        File poster=new File(dir,Wallpaper.STILL),movie=new File(dir,Wallpaper.MOVIE);
        Aerial flight=(Aerial)value(a,"flight");
        Object original=value(a,"wallpaper");
        assertTrue(flight.state().contains("scene=bundled"));
        controller.pause().resume();waitForUI(240);
        assertSame(original,value(a,"wallpaper"));
        controller.pause();
        try{
            try(FileOutputStream out=new FileOutputStream(movie)){out.write(1);}
            try(InputStream in=a.getAssets().open(Wallpaper.STILL);FileOutputStream out=new FileOutputStream(poster)){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1)out.write(buf,0,n);
            }
            controller.resume();waitForUI(600);
            assertTrue(flight.state(),flight.state().contains("scene=custom"));
            assertNotSame(original,value(a,"wallpaper"));
            assertEquals(1,value(a,"focus"));
            controller.pause();
        }finally{poster.delete();movie.delete();}
        controller.resume();waitForUI(600);
        assertTrue(flight.state(),flight.state().contains("scene=bundled"));
        assertEquals(1,value(a,"focus"));
    }
    @Test public void backFromWeatherAndToolsEntersVideoWithOneGesture()throws Exception{
        open(demo("云海市",2,false),false);
        Aerial video=(Aerial)value(a,"flight");
        video.asset(null,true);
        press(UP);assertEquals(-5,value(a,"focus"));
        press(BACK);assertTrue(video.showing());assertEquals(-5,value(a,"focus"));
        press(OK);assertFalse(video.showing());assertFalse((boolean)value(a,"expanded"));
        press(RIGHT);assertEquals(-4,value(a,"focus"));
        press(BACK);assertTrue(video.showing());press(BACK);assertFalse(video.showing());
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void noWeatherBackdropAndSizeAndWeightCanBeChangedIndependently()throws Exception{
        open(demo("云海市",2,false),false);
        View group=(View)value(a,"header");
        TextView time=(TextView)value(a,"clock");
        assertNull(group.getBackground());assertNull(((View)value(a,"weather")).getBackground());
        int weight=time.getTypeface().getWeight();
        press(UP);waitForUI(300);assertEquals(1.06f,group.getScaleX(),.002f);
        press(LEFT);press(DOWN);press(RIGHT);press(RIGHT);
        assertEquals(weight,time.getTypeface().getWeight());
        assertEquals(1.4f*1.06f,group.getScaleX(),.002f);
        capture("clock-large");press(BACK);assertEquals(1.06f,group.getScaleX(),.002f);
        press(LEFT);press(DOWN);press(LEFT);press(OK);assertEquals(1,ClockPanel.size(ctx));
        ctx.getSharedPreferences("clock_style",0).edit().clear().commit();
    }
    @Test public void continuousMotionAndRapidReverseKeepFocusAndPins()throws Exception{
        open(demo("云海市",2,false),false);
        View favorites=(View)value(a,"favoriteLayer"),rail=(View)value(a,"rail");
        // Robolectric turns animators off by default. Exercise this projector's
        // half-speed setting only in the host test, without writing any settings.
        java.lang.reflect.Method setScale=android.animation.ValueAnimator.class.getDeclaredMethod("setDurationScale",float.class);
        setScale.setAccessible(true);
        float originalScale=android.animation.ValueAnimator.getDurationScale();
        setScale.invoke(null,.5f);
        boolean originalPaused=org.robolectric.shadows.ShadowChoreographer.isPaused();
        java.time.Duration originalDelay=org.robolectric.shadows.ShadowChoreographer.getFrameDelay();
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));
        try{
        press(RIGHT);
        final int startPage=(int)value(a,"displayedPage");
        long started=SystemClock.uptimeMillis();
        press(DOWN);
        float initial=(float)value(a,"travel");
        shadowOf(Looper.getMainLooper()).idleFor(105,TimeUnit.MILLISECONDS);
        float midway=(float)value(a,"travel");
        assertTrue("mid-animation: "+midway+" before="+initial+" startPage="+startPage+" elapsed="+(SystemClock.uptimeMillis()-started)+" duration="+value(a,"slideDuration")+" system="+android.animation.ValueAnimator.getDurationScale()+" enabled="+android.animation.ValueAnimator.areAnimatorsEnabled(),midway>0 && midway<1);
        assertEquals(favorites.getTranslationY(),rail.getTranslationY(),.1f);
        press(BACK);waitForUI(500);
        assertEquals(0f,(float)value(a,"travel"),.002f);
        assertEquals(1,value(a,"focus"));assertEquals(0,value(a,"page"));
        assertSame(((List<?>)value(a,"favorites")).get(1),root.findFocus());
        assertEquals(0f,rail.getTranslationY(),.1f);
        }finally{
            setScale.invoke(null,originalScale);
            org.robolectric.shadows.ShadowChoreographer.setFrameDelay(originalDelay);
            org.robolectric.shadows.ShadowChoreographer.setPaused(originalPaused);
        }
    }

    @Test public void bootModeLiveStartsLiveOnlyOncePerBoot()throws Exception{
        Settings.Global.putInt(ctx.getContentResolver(),Settings.Global.BOOT_COUNT,41);
        BootMode.set(ctx,BootMode.LIVE);
        assertEquals(BootMode.LIVE,BootMode.get(ctx));
        open(null);
        Intent launch=shadowOf(a).getNextStartedActivity();
        assertNotNull("boot should start live",launch);
        assertEquals("tv.c3s.guide.live",launch.getComponent().getPackageName());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_TASK_ON_HOME,launch.getFlags());
        assertNull(shadowOf(a).getNextStartedActivity());
        // Returning from live (onPause -> onResume) must stay on 轻桌面.
        controller.pause().resume();waitForUI(400);
        assertNull("Back to desktop must not bounce into live",shadowOf(a).getNextStartedActivity());
        assertEquals("腾讯视频",root.findFocus().getContentDescription());
        // A recreated Home in the same boot does not route again.
        controller.close();controller=null;
        open(null);
        assertNull("same boot routes only once",shadowOf(a).getNextStartedActivity());
        // The next boot (BOOT_COUNT changes) routes once again.
        Settings.Global.putInt(ctx.getContentResolver(),Settings.Global.BOOT_COUNT,42);
        controller.close();controller=null;
        open(null);
        Intent again=shadowOf(a).getNextStartedActivity();
        assertNotNull("next boot starts live again",again);
        assertEquals("tv.c3s.guide.live",again.getComponent().getPackageName());
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void switchingBootModeAtRuntimeWaitsForTheNextBoot()throws Exception{
        Settings.Global.putInt(ctx.getContentResolver(),Settings.Global.BOOT_COUNT,51);
        open(null);
        assertNull(shadowOf(a).getNextStartedActivity());
        // Same Home instance resumes after the settings page changed the choice: stay put.
        BootMode.set(ctx,BootMode.LIVE);
        controller.pause().resume();waitForUI(300);
        assertNull("changing the choice must not jump away immediately",shadowOf(a).getNextStartedActivity());
        assertEquals("腾讯视频",root.findFocus().getContentDescription());
        // A fresh Home on the next boot consumes the new choice exactly once.
        Settings.Global.putInt(ctx.getContentResolver(),Settings.Global.BOOT_COUNT,52);
        controller.close();controller=null;open(null);
        Intent launch=shadowOf(a).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals("tv.c3s.guide.live",launch.getComponent().getPackageName());
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void bootModeHomeKeepsDesktopAndDoesNotStartLive()throws Exception{
        Settings.Global.putInt(ctx.getContentResolver(),Settings.Global.BOOT_COUNT,41);
        ctx.getSharedPreferences(BootMode.FILE,0).edit().putString(BootMode.KEY,BootMode.HOME).commit();
        open(null);
        assertNull(shadowOf(a).getNextStartedActivity());
        assertEquals("腾讯视频",root.findFocus().getContentDescription());
        controller.pause().resume();waitForUI(200);
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void settingsPageTransferHelperAndSystemEntriesRemainReachable()throws Exception{
        // 传安装包/开屏助手/系统设置 are no longer home buttons; the 设置 page owns them.
        open(null,false);
        press(UP);press(RIGHT);press(RIGHT);press(RIGHT);
        assertSame(tool(2),root.findFocus());
        press(OK);
        Intent settings=shadowOf(a).getNextStartedActivity();
        assertEquals(LauncherSettings.class.getName(),settings.getComponent().getClassName());
    }
}
