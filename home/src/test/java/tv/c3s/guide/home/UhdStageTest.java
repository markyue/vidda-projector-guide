package tv.c3s.guide.home;

import android.app.Application;
import tv.c3s.guide.display.UhdStage;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemProperties;
import static org.junit.Assert.*;

/** Pure decision logic for the optional 4K desktop plane. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
public class UhdStageTest {
    Application app;

    @Before public void prepare(){
        app=RuntimeEnvironment.getApplication();
        UhdStage.choose(app,null);
        ShadowSystemProperties.override("vendor.display-size",null);
        ShadowSystemProperties.override("ro.surface_flinger.max_graphics_width",null);
    }
    @After public void clear(){
        UhdStage.choose(app,null);
        ShadowSystemProperties.override("vendor.display-size",null);
        ShadowSystemProperties.override("ro.surface_flinger.max_graphics_width",null);
    }

    @Test public void parsesVendorSizes(){
        assertEquals(3840,UhdStage.parseWidth("3840x2160"));
        assertEquals(3840,UhdStage.parseWidth(" 3840X2160 "));
        assertEquals(1920,UhdStage.parseWidth("1920*1080"));
        assertEquals(0,UhdStage.parseWidth("UD"));
        assertEquals(0,UhdStage.parseWidth(""));
        assertEquals(0,UhdStage.parseWidth(null));
        assertEquals(0,UhdStage.parseWidth("3840x"));
        assertEquals(0,UhdStage.parseWidth("0x2160"));
    }

    @Test public void noPanelPropertyKeepsThe1080pWindowPath(){
        assertEquals(1,UhdStage.factorFor(app));
        assertTrue(UhdStage.reason(app).startsWith("auto: panel 1920"));
    }

    @Test public void vendorDisplaySizeTurnsOnThe4kPlane(){
        ShadowSystemProperties.override("vendor.display-size","3840x2160");
        assertEquals(2,UhdStage.factorFor(app));
        assertTrue(UhdStage.reason(app).contains("3840"));
        ShadowSystemProperties.override("vendor.display-size","2560x1440");
        assertEquals(1,UhdStage.factorFor(app));
    }

    @Test public void maxGraphicsWidthIsTheFallbackPanelHint(){
        ShadowSystemProperties.override("ro.surface_flinger.max_graphics_width","3840");
        assertEquals(2,UhdStage.factorFor(app));
    }

    @Test public void forcedChoiceWinsAndClearingReturnsToAuto(){
        ShadowSystemProperties.override("vendor.display-size","3840x2160");
        UhdStage.choose(app,false);
        assertEquals(1,UhdStage.factorFor(app));
        assertEquals("forced off",UhdStage.reason(app));
        UhdStage.choose(app,true);
        assertEquals(2,UhdStage.factorFor(app));
        assertEquals("forced on",UhdStage.reason(app));
        UhdStage.choose(app,null);
        assertEquals(2,UhdStage.factorFor(app));
    }

    @Test public void stillAcceptsOnly1080pOrNative4k(){
        assertTrue(Wallpaper.acceptedStill(1920,1080));
        assertTrue(Wallpaper.acceptedStill(3840,2160));
        assertFalse(Wallpaper.acceptedStill(3840,1081));
        assertFalse(Wallpaper.acceptedStill(2560,1440));
        assertFalse(Wallpaper.acceptedStill(0,0));
    }
}
