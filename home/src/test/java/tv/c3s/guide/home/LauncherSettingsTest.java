package tv.c3s.guide.home;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowPackageManager;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class LauncherSettingsTest {
    Application ctx;
    ActivityController<LauncherSettings> controller;
    LauncherSettings a;
    View root;

    static Object value(Object o,String name)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    private void idle(){
        for(int i=0;i<10;i++)shadowOf(Looper.getMainLooper()).idleFor(30,TimeUnit.MILLISECONDS);
    }
    private void capture(String name)throws Exception{
        String shots=System.getProperty("shots");if(shots==null)return;
        idle();
        android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(root.getWidth(),root.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        root.draw(new android.graphics.Canvas(b));
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(shots,name+".png"))){
            b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
        }
        b.recycle();
    }
    private void open()throws Exception{
        controller=Robolectric.buildActivity(LauncherSettings.class).setup();
        a=controller.get();root=a.findViewById(android.R.id.content);idle();
    }
    @After public void close(){if(controller!=null)controller.close();}
    @Before public void prepare(){
        ctx=RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences(BootMode.FILE,0).edit().clear().commit();
        Settings.Global.putInt(ctx.getContentResolver(),Settings.Global.BOOT_COUNT,7);
    }
    private View byDescription(View v,String description){
        if(description.equals(String.valueOf(v.getContentDescription())))return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View hit=byDescription(g.getChildAt(i),description);
                if(hit!=null)return hit;
            }
        }
        return null;
    }
    private void key(int code){
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code)));
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code)));
    }
    @Test public void bootModeDefaultsHomeAndLiveChoicePersists()throws Exception{
        assertEquals(BootMode.HOME,BootMode.get(ctx));
        open();
        View home=byDescription(root,"开机进入轻桌面");
        View live=byDescription(root,"开机进入看电视直播");
        assertNotNull(home);assertNotNull(live);
        assertTrue(home.isSelected());assertFalse(live.isSelected());
        assertEquals("✓ 轻桌面",((TextView)home).getText().toString());
        assertSame(home,root.findFocus());
        assertTrue(((TextView)value(a,"modeNote")).getText().toString().contains("开机进入轻桌面"));
        capture("settings-home");

        live.performClick();idle();
        assertEquals(BootMode.LIVE,BootMode.get(ctx));
        assertTrue(live.isSelected());assertFalse(home.isSelected());
        assertEquals("✓ 看电视直播",((TextView)live).getText().toString());
        assertTrue(((TextView)value(a,"modeNote")).getText().toString().contains("开机进入看电视直播"));
        capture("settings-live");
        assertEquals(BootMode.LIVE,a.getSharedPreferences(BootMode.FILE,0).getString(BootMode.KEY,""));

        // The choice survives a fresh page/process: a new activity reads the same file.
        controller.close();controller=null;open();
        assertTrue(byDescription(root,"开机进入看电视直播").isSelected());
        assertTrue(byDescription(root,"开机进入看电视直播").isFocused());

        home=byDescription(root,"开机进入轻桌面");
        home.performClick();idle();
        assertEquals(BootMode.HOME,BootMode.get(ctx));
        assertTrue(home.isSelected());
    }
    @Test public void remoteDpadSwitchesBootMode()throws Exception{
        open();
        View home=byDescription(root,"开机进入轻桌面");
        View live=byDescription(root,"开机进入看电视直播");
        assertSame(home,root.findFocus());
        // Activity.dispatchKeyEvent does not run ViewRootImpl's focus search under Robolectric;
        // ask the same focus finder the window uses, then press OK on the focused button.
        View right=home.focusSearch(View.FOCUS_RIGHT);
        assertSame(live,right);
        right.requestFocus();idle();
        assertSame(live,root.findFocus());
        key(KeyEvent.KEYCODE_DPAD_CENTER);
        idle();
        assertEquals(BootMode.LIVE,BootMode.get(ctx));
        assertTrue(live.isSelected());
        View left=live.focusSearch(View.FOCUS_LEFT);
        assertSame(home,left);
        left.requestFocus();idle();
        assertSame(home,root.findFocus());
        key(KeyEvent.KEYCODE_DPAD_CENTER);
        idle();
        assertEquals(BootMode.HOME,BootMode.get(ctx));
    }
    @Test public void transferHelperAndSystemSettingsLiveInTheSettingsPage()throws Exception{
        open();
        View transfer=byDescription(root,"传安装包");
        View helper=byDescription(root,"开屏助手");
        View system=byDescription(root,"系统设置");
        assertNotNull(transfer);assertNotNull(helper);assertNotNull(system);
        capture("settings-tools");
        transfer.performClick();
        Intent first=shadowOf(a).getNextStartedActivity();
        assertNotNull(first);assertEquals(Transfer.class.getName(),first.getComponent().getClassName());
        helper.performClick();
        Intent second=shadowOf(a).getNextStartedActivity();
        assertNotNull(second);assertEquals(Main.class.getName(),second.getComponent().getClassName());
        system.performClick();
        Intent third=shadowOf(a).getNextStartedActivity();
        assertNotNull(third);assertEquals(Settings.ACTION_SETTINGS,third.getAction());
        byDescription(root,"返回桌面").performClick();
        assertTrue(a.isFinishing());
    }
    @Test public void bootLiveIsConsumedOnlyOncePerBootCount()throws Exception{
        BootMode.set(ctx,BootMode.LIVE);
        assertTrue(BootMode.consumeBootLive(ctx));
        assertFalse("same boot is not routed twice",BootMode.consumeBootLive(ctx));
        Settings.Global.putInt(ctx.getContentResolver(),Settings.Global.BOOT_COUNT,8);
        assertTrue("a new boot routes again",BootMode.consumeBootLive(ctx));
        assertFalse(BootMode.consumeBootLive(ctx));
        BootMode.set(ctx,BootMode.HOME);
        Settings.Global.putInt(ctx.getContentResolver(),Settings.Global.BOOT_COUNT,9);
        assertFalse("home mode never auto-starts live",BootMode.consumeBootLive(ctx));
        assertEquals(9,BootMode.bootCount(ctx));
    }
    @Test public void liveIntentResolvesTheInstalledLauncher()throws Exception{
        ShadowPackageManager pm=shadowOf(ctx.getPackageManager());
        ComponentName name=new ComponentName("tv.c3s.guide.live","tv.c3s.guide.live.Main");
        ActivityInfo info=pm.addActivityIfNotPresent(name);
        info.enabled=true;info.exported=true;info.applicationInfo.enabled=true;
        pm.addOrUpdateActivity(info);
        IntentFilter filter=new IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(Intent.CATEGORY_LAUNCHER);
        pm.addIntentFilterForActivity(name,filter);
        Intent live=BootMode.liveIntent(ctx);
        assertNotNull(live);
        assertEquals("tv.c3s.guide.live",live.getComponent().getPackageName());
        assertEquals("tv.c3s.guide.live.Main",live.getComponent().getClassName());
    }
    @Test public void missingLiveAppFallsBackToNothing()throws Exception{
        assertNull("nothing is launched when 轻直播 is not installed",BootMode.liveIntent(ctx));
    }
}
