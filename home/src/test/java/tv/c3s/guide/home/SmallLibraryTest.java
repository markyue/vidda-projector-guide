package tv.c3s.guide.home;

import android.content.*;
import android.content.pm.ActivityInfo;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import java.lang.reflect.Field;
import java.util.List;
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
@LooperMode(LooperMode.Mode.PAUSED)
public final class SmallLibraryTest {
    private ActivityController<Home> controller;
    private Home home;
    private Object field(String key)throws Exception{
        Field f=Home.class.getDeclaredField(key);f.setAccessible(true);return f.get(home);
    }
    private void add(String pkg,String name,String label){
        ShadowPackageManager pm=shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        ComponentName id=new ComponentName(pkg,pkg+"."+name);
        ActivityInfo a=pm.addActivityIfNotPresent(id);
        a.enabled=a.exported=a.applicationInfo.enabled=true;
        a.nonLocalizedLabel=label;pm.addOrUpdateActivity(a);
        IntentFilter f=new IntentFilter(Intent.ACTION_MAIN);f.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        pm.addIntentFilterForActivity(id,f);
    }
    private void launch()throws Exception{
        controller=Robolectric.buildActivity(Home.class).setup().windowFocusChanged(true);
        home=controller.get();
        for(int i=0;i<100 && !(boolean)field("laidOut");i++){
            Thread.sleep(15);shadowOf(Looper.getMainLooper()).idleFor(40,TimeUnit.MILLISECONDS);
        }
        assertTrue((boolean)field("laidOut"));
    }
    @After public void close(){if(controller!=null)controller.close();SkipService.forgetLaunch();}
    private void press(int code){
        home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
        home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
    }
    @Test public void standaloneThirdPartyAppIsReachable()throws Exception{
        add("org.example.player","Player","示例播放器");launch();
        assertEquals(1,field("firstCount"));
        assertEquals(1,((List<?>)field("cards")).size());
        View root=home.findViewById(android.R.id.content);
        assertEquals("示例播放器",root.findFocus().getContentDescription());
        press(KeyEvent.KEYCODE_DPAD_UP);press(KeyEvent.KEYCODE_DPAD_DOWN);press(KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("org.example.player",shadowOf(home).getNextStartedActivity().getComponent().getPackageName());
    }
    @Test public void liveOnlyNewInstallationHasWorkingDirectEntry()throws Exception{
        add(Library.LIVE,"Main","轻直播");launch();
        assertEquals(1,field("firstCount"));
        assertTrue(((Library.Origins)field("origins")).live);
        press(KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(new ComponentName(Library.LIVE,Library.LIVE+".Main"),
                shadowOf(home).getNextStartedActivity().getComponent());
    }
    @Test public void emptyInstallationStillAllowsRemoteNavigation()throws Exception{
        launch();assertEquals(0,field("firstCount"));
        press(KeyEvent.KEYCODE_DPAD_LEFT);press(KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(Cities.class.getName(),shadowOf(home).getNextStartedActivity().getComponent().getClassName());
    }
}
