package tv.c3s.guide.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ClockPanelTest {
    private SharedPreferences preferences;
    private ClockPanel panel;
    private TextView clock;
    private int closed;
    @Before public void setup(){
        Context context=RuntimeEnvironment.getApplication();
        preferences=context.getSharedPreferences("clock_style",Context.MODE_PRIVATE);
        preferences.edit().clear().commit();
        clock=new TextView(context);clock.setText("12:34");ClockPanel.applySaved(clock);
        panel=new ClockPanel(context,clock,()->closed++);
    }
    @After public void cleanup(){preferences.edit().clear().commit();}
    private boolean press(int code){return panel.key(new KeyEvent(KeyEvent.ACTION_DOWN,code));}
    private int weight(){return clock.getTypeface().getWeight();}
    @Test public void accessibilityClickCommitsOnceAndLeavesRemoteFocusAlone(){
        assertFalse(panel.performClick());
        panel.show();press(22);press(20);press(22);
        assertTrue(panel.isClickable());assertFalse(panel.isFocusable());
        assertTrue(panel.performAccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null));
        assertEquals(600,preferences.getInt("weight",-1));
        assertEquals(3,preferences.getInt("size",-1));
        assertFalse(panel.isOpen());assertFalse(panel.performClick());assertEquals(1,closed);
    }
    @Test public void previewIsReversibleAndNeverTakesFocus(){
        assertEquals(500,weight());assertFalse(panel.isOpen());assertFalse(press(22));
        panel.show();assertTrue(panel.isOpen());assertFalse(panel.isFocusable());
        assertTrue(press(22));assertEquals(600,weight());assertTrue(preferences.getAll().isEmpty());
        panel.show();assertEquals(600,weight());
        assertTrue(press(4));assertFalse(panel.isOpen());assertEquals(500,weight());
        panel.cancel();assertEquals(1,closed);assertEquals(View.GONE,panel.getVisibility());
    }
    @Test public void boundsSaveReopenAndCancel(){
        panel.show();press(21);press(21);press(21);assertEquals(300,weight());
        press(23);assertEquals(1,closed);assertFalse(panel.isOpen());
        TextView another=new TextView(clock.getContext());ClockPanel.applySaved(another);
        assertEquals(300,another.getTypeface().getWeight());
        panel.show();for(int i=0;i<6;i++)press(22);
        assertEquals(700,weight());
        panel.cancel();assertEquals(300,weight());assertEquals(2,closed);
    }
    @Test public void invalidSettingAndRepeatDoNotCommit(){
        preferences.edit().putInt("weight",175).commit();ClockPanel.applySaved(clock);
        assertEquals(500,weight());panel.show();press(22);
        assertTrue(panel.key(new KeyEvent(1,1,KeyEvent.ACTION_DOWN,23,2)));
        assertTrue(panel.isOpen());assertEquals(0,closed);
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_UP));assertTrue(press(KeyEvent.KEYCODE_DPAD_UP));
        panel.cancel();assertEquals(500,weight());
    }
    @Test public void panelKeepsDesktopClockUncovered(){
        panel.show();panel.layout(0,0,960,540);
        Bitmap image=Bitmap.createBitmap(960,540,Bitmap.Config.ARGB_8888);
        try{
            panel.draw(new Canvas(image));
            assertEquals(0,image.getPixel(95,58));
            assertNotEquals(0,image.getPixel(650,250));
        }finally{image.recycle();}
    }
}
