package tv.c3s.guide.home;

import android.os.Looper;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SmokeTest {
    @Test public void opensWithoutAppsOrProvider()throws Exception{
        try(var controller=Robolectric.buildActivity(Home.class).setup()){
            for(int i=0;i<20;i++){
                shadowOf(Looper.getMainLooper()).idleFor(210,TimeUnit.MILLISECONDS);
                Thread.sleep(12);
            }
            View root=controller.get().findViewById(android.R.id.content);
            assertNotNull(root.findFocus());
            assertEquals("更多应用",root.findFocus().getContentDescription());
        }
    }
}
