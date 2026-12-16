package tv.c3s.guide.home;

import android.app.Activity;
import android.os.Looper;
import android.view.*;
import android.widget.FrameLayout;
import java.io.File;
import java.lang.reflect.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@LooperMode(LooperMode.Mode.PAUSED)
public class AerialTest {
    ActivityController<Activity> c;
    FrameLayout stage;
    View chrome;
    Aerial a;
    boolean allowed=true;
    @Before public void setup(){
        c=Robolectric.buildActivity(Activity.class).setup().windowFocusChanged(true);
        Activity app=c.get();
        // Detached stage keeps the test deterministic, with no real video decoder.
        stage=new FrameLayout(app);chrome=new View(app);stage.addView(chrome);
        a=new Aerial(app,stage,chrome,new View(app),()->allowed);
        a.resume(true);
    }
    @After public void stop(){a.pause();c.close();}
    private void elapse(long ms){shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);}
    private void asset(){a.asset(new File("fixture.mp4"),false);}
    private void frame()throws Exception{
        Field f=Aerial.class.getDeclaredField("session");f.setAccessible(true);
        Object s=f.get(a);assertNotNull(s);
        Method m=Aerial.class.getDeclaredMethod("playing",s.getClass());m.setAccessible(true);m.invoke(a,s);
    }
    private KeyEvent press(int key){return new KeyEvent(KeyEvent.ACTION_DOWN,key);}
    @Test public void passiveWithoutVideoAndWhenDisabled(){
        elapse(70000);assertEquals(1,stage.getChildCount());
        asset();a.pause();a.resume(false);
        elapse(70000);assertEquals(1,stage.getChildCount());
        assertTrue(a.state().contains("starts=0"));
    }
    @Test public void noTimerOnOtherPagesOrWhenPaused(){
        asset();allowed=false;elapse(Aerial.MOTION_MS);
        assertEquals(1,stage.getChildCount());assertFalse(a.preview());
        allowed=true;a.resume(true);a.pause();elapse(Aerial.MOTION_MS);
        assertEquals(1,stage.getChildCount());
    }
    @Test public void idleMovementIsInterruptibleAndPassesThrough()throws Exception{
        asset();elapse(30000);assertFalse(a.key(press(21)));
        elapse(44999);assertEquals(1,stage.getChildCount());elapse(1);
        frame();assertTrue(a.motion);assertFalse(a.full);
        assertFalse(a.key(press(22)));assertFalse(a.motion);assertEquals(1,stage.getChildCount());
        assertEquals(1f,chrome.getAlpha(),0f);
    }
    @Test public void fullScreenOnlyAfterFrameAndFirstKeyNeverOpensApp()throws Exception{
        asset();elapse(45000);assertFalse(a.full);frame();
        elapse(14999);assertFalse(a.full);elapse(1);
        assertTrue(a.full);assertEquals(0f,chrome.getAlpha(),0);
        assertTrue(a.key(press(23)));assertTrue(a.key(new KeyEvent(KeyEvent.ACTION_UP,23)));
        assertFalse(a.key(press(23)));assertEquals(1,stage.getChildCount());
        assertEquals(1f,chrome.getAlpha(),0);assertFalse(a.full);
    }
    @Test public void backPromotesPlayingOrLoadingBackgroundWithoutOpeningAnotherDecoder()throws Exception{
        a.asset(null,true);elapse(Aerial.MOTION_MS);frame();
        assertTrue(a.motion);assertFalse(a.full);assertTrue(a.preview());
        assertTrue(a.full);assertTrue(a.state(),a.state().contains("starts=1"));
        assertTrue(a.wake());elapse(Aerial.MOTION_MS);
        assertFalse(a.motion);assertTrue(a.preview());assertTrue(a.showing());frame();
        assertTrue(a.full);assertTrue(a.state(),a.state().contains("starts=2"));
        assertTrue(a.wake());assertFalse(a.full);
    }
    @Test public void missingVideoTimesOutOnceAndFocusLossReleases()throws Exception{
        asset();assertTrue(a.preview());elapse(8000);
        assertTrue(a.state().contains("errors=1"));elapse(70000);
        assertTrue(a.state().contains("starts=1"));
        assertTrue(a.preview());frame();assertTrue(a.full);
        a.pause();assertEquals(1,stage.getChildCount());assertFalse(a.motion);assertFalse(a.full);
        assertEquals(1f,chrome.getAlpha(),0f);
    }
}
