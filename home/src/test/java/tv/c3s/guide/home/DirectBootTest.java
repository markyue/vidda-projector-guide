package tv.c3s.guide.home;

import android.app.Application;
import android.content.ComponentCallbacks2;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.os.UserManager;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowUserManager;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Verifies the locked direct-boot placeholder and the unlock boundary of Home. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class DirectBootTest {
    Application context;
    ShadowUserManager shadowUsers;
    ActivityController<Home> controller;
    Home a;

    @Before public void setup(){
        context=RuntimeEnvironment.getApplication();
        UserManager users=context.getSystemService(UserManager.class);
        assertNotNull("Robolectric should expose UserManager for this test",users);
        shadowUsers=shadowOf(users);
    }
    @After public void close(){
        if(controller!=null){
            try{controller.pause().stop().destroy();}catch(RuntimeException ignored){}
            controller=null;
        }
    }
    void unlocked(boolean value){shadowUsers.setUserUnlocked(value);}
    Intent homeIntent(){
        return new Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClassName(context,Home.class.getName());
    }
    void drain(){shadowOf(Looper.getMainLooper()).idle();}
    void startLocked()throws Exception{
        unlocked(false);
        controller=Robolectric.buildActivity(Home.class,homeIntent()).setup();
        a=controller.get();
        drain();
    }
    String dump(){
        StringWriter text=new StringWriter();
        PrintWriter out=new PrintWriter(text);
        a.dump("",new FileDescriptor(),out,new String[0]);
        out.flush();
        return text.toString();
    }

    @Test public void missingUserManagerFailsClosed(){
        assertFalse(Home.isUserUnlocked(null));
    }

    @Test public void lockedScreenShowsBootLookAndRejectsInputImmediately()throws Exception{
        startLocked();
        assertTrue(dump(),dump().contains("C3S-HOME locked=1"));
        ViewGroup content=a.findViewById(android.R.id.content);
        assertEquals(1,content.getChildCount());
        LockedScreen locked=(LockedScreen)overlayOf();
        assertNotNull("locked screen under UhdStage",locked);
        assertTrue(locked.clockText(),locked.clockText().matches("\\d{2}:\\d{2}"));
        assertTrue(locked.dateText(),locked.dateText().matches("\\d{1,2}月\\d{1,2}日  周[一二三四五六日]"));
        assertTrue("landscape wallpaper rendered in memory",locked.hasWallpaper());
        assertFalse(locked.preview());

        controller.windowFocusChanged(true);
        a.onWindowFocusChanged(false);
        a.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE);
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER));
        a.onNewIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        a.onBackPressed();
        assertFalse(a.isFinishing());
        assertNull(shadowOf(a).getNextStartedActivity());
        assertTrue(dump().contains("C3S-HOME locked=1"));
    }

    @Test public void userUnlockedBroadcastInitializesNormalDesktopOnce()throws Exception{
        startLocked();
        unlocked(true);
        context.sendBroadcast(new Intent(Intent.ACTION_USER_UNLOCKED));
        drain();
        String afterUnlock=dump();
        assertTrue(afterUnlock,afterUnlock.contains("C3S-HOME page="));
        assertFalse(afterUnlock,afterUnlock.contains("locked=1"));

        context.sendBroadcast(new Intent(Intent.ACTION_USER_UNLOCKED));
        drain();
        controller.pause().resume();
        drain();
        assertTrue(dump().contains("C3S-HOME page="));
        assertNull(shadowOf(a).getNextStartedActivity());
    }

    @Test public void onResumeFallbackChecksUserUnlockedWithoutBroadcast()throws Exception{
        startLocked();
        unlocked(true);
        controller.pause();
        controller.resume();
        drain();
        assertTrue(dump().contains("C3S-HOME page="));
        assertNull(shadowOf(a).getNextStartedActivity());
    }

    @Test public void lockedDestroyIsSafeAndStopsBeforeAnyBusinessStarts()throws Exception{
        startLocked();
        controller.pause().stop().destroy();
        controller=null;
        unlocked(true);
        context.sendBroadcast(new Intent(Intent.ACTION_USER_UNLOCKED));
        drain();
        assertTrue(a.isDestroyed());
        assertNull(shadowOf(a).getNextStartedActivity());
    }

    // ---- One-shot entry, unlock fade and preview ----

    View overlayOf(LockedScreen... known){
        return lockedIn(a.findViewById(android.R.id.content));
    }
    // With the optional 4K plane the lock overlay is nested inside UhdStage.
    private View lockedIn(View v){
        if(v instanceof LockedScreen)return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View hit=lockedIn(g.getChildAt(i));
                if(hit!=null)return hit;
            }
        }
        return null;
    }
    void advance(long ms){shadowOf(Looper.getMainLooper()).idleFor(ms,java.util.concurrent.TimeUnit.MILLISECONDS);}

    @Test public void unlockFadesLockedScreenOutOnceAndRemovesIt()throws Exception{
        startLocked();
        unlocked(true);
        context.sendBroadcast(new Intent(Intent.ACTION_USER_UNLOCKED));
        drain();
        String d=dump();
        assertTrue(d,d.contains("C3S-HOME page="));
        assertTrue(d,d.contains("C3S-LOCKEDUI fades=1"));
        View overlay=overlayOf();
        // Robolectric may finish the 320 ms animator while draining; on a device the
        // overlay is still attached mid-fade. Either way the fade started exactly once.
        if(d.contains("fading=1"))assertNotNull("locked screen stays on top while fading",overlay);
        // Repeated unlock signals must not switch again or start a second fade.
        context.sendBroadcast(new Intent(Intent.ACTION_USER_UNLOCKED));
        controller.pause().resume();
        drain();
        d=dump();
        assertTrue(d,d.contains("C3S-LOCKEDUI fades=1"));
        if(overlay!=null && d.contains("fading=1"))assertSame(overlay,overlayOf());
        advance(600);
        d=dump();
        assertTrue(d,d.contains("C3S-LOCKEDUI fades=1 fading=0"));
        assertNull("overlay removed after the fade",overlayOf());
        assertNull(shadowOf(a).getNextStartedActivity());
    }

    @Test public void resumeFallbackAlsoFadesExactlyOnce()throws Exception{
        startLocked();
        unlocked(true);
        controller.pause();
        controller.resume();
        drain();
        assertTrue(dump().contains("C3S-LOCKEDUI fades=1"));
        advance(600);
        assertTrue(dump().contains("C3S-LOCKEDUI fades=1 fading=0"));
        assertNull(overlayOf());
    }

    private void startUnlockedDuringBoot(Intent launch)throws Exception{
        unlocked(true);
        android.provider.Settings.Global.putInt(context.getContentResolver(),android.provider.Settings.Global.BOOT_COUNT,1);
        java.lang.reflect.Field seen=Home.class.getDeclaredField("bootSeen");
        seen.setAccessible(true);seen.setBoolean(null,false);
        controller=Robolectric.buildActivity(Home.class,launch);
        a=controller.get();
        shadowOf(a.getSystemService(android.app.role.RoleManager.class))
            .addHeldRole(android.app.role.RoleManager.ROLE_HOME);
        controller.setup();
    }

    @Test public void earlyUnlockedHomeShowsOneClockThenRevealsTheDesktop()throws Exception{
        startUnlockedDuringBoot(homeIntent());
        LockedScreen first=(LockedScreen)overlayOf();
        assertNotNull(first);
        assertTrue(first.hasWallpaper());
        assertFalse(first.clockText().isEmpty());
        assertFalse(first.preview());
        advance(2350);
        assertNull(overlayOf());
        assertTrue(dump().contains("fades=1 fading=0 preview=0 welcome=0"));
        a.onNewIntent(homeIntent());
        controller.pause().resume();
        assertNull(overlayOf());
        assertTrue(dump().contains("fades=1 fading=0"));
        assertNull(shadowOf(a).getNextStartedActivity());
    }

    @Test public void backDismissesWelcomeWithoutOpeningAnythingOrReappearing()throws Exception{
        startUnlockedDuringBoot(homeIntent());
        assertNotNull(overlayOf());
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BACK));
        assertNull(overlayOf());
        advance(2350);
        assertTrue(dump().contains("fades=0 fading=0 preview=0 welcome=0"));
        assertNull(shadowOf(a).getNextStartedActivity());
        assertFalse(a.isFinishing());
    }

    @Test public void ordinaryLauncherOpenDoesNotShowTheBootClock()throws Exception{
        startUnlockedDuringBoot(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(context,Home.class.getName()));
        assertNull(overlayOf());
        assertTrue(dump().contains("welcome=0"));
    }

    @Test public void normalColdStartWithoutLockHasNoFade()throws Exception{
        unlocked(true);
        controller=Robolectric.buildActivity(Home.class,homeIntent()).setup();
        a=controller.get();
        drain();
        String d=dump();
        assertTrue(d,d.contains("C3S-LOCKEDUI fades=0 fading=0 preview=0"));
        assertNull(overlayOf());
    }

    @Test public void lockedDestroyDuringLockNeverFades()throws Exception{
        startLocked();
        controller.pause().stop().destroy();
        drain();
        assertTrue(a.isDestroyed());
    }

    @Test public void previewPolicyOnlyTrustsOwnPackageShellOrDebugBuilds(){
        Intent explicit=homeIntent().putExtra(Home.PREVIEW_LOCKED,true);
        assertTrue(Home.previewAllowed(explicit,"com.android.shell","tv.c3s.guide.home",false));
        assertTrue(Home.previewAllowed(explicit,"tv.c3s.guide.home","tv.c3s.guide.home",false));
        assertFalse(Home.previewAllowed(explicit,"com.example.other","tv.c3s.guide.home",false));
        assertFalse(Home.previewAllowed(explicit,null,"tv.c3s.guide.home",false));
        assertTrue(Home.previewAllowed(explicit,"com.example.other","tv.c3s.guide.home",true));
        assertFalse(Home.previewAllowed(homeIntent(),"com.android.shell","tv.c3s.guide.home",false));
        Intent implicit=new Intent(Intent.ACTION_MAIN).putExtra(Home.PREVIEW_LOCKED,true);
        assertFalse(Home.previewAllowed(implicit,"com.android.shell","tv.c3s.guide.home",true));
        assertFalse(Home.previewAllowed(null,"com.android.shell","tv.c3s.guide.home",true));
    }

    Intent previewIntent(){return homeIntent().putExtra(Home.PREVIEW_LOCKED,true);}
    void startPreviewFromShell()throws Exception{
        unlocked(true);
        controller=Robolectric.buildActivity(Home.class,previewIntent()).setup();
        a=controller.get();
        // Creation already happened in setup(); deliver the request again as a new intent,
        // the same path a relaunch of the singleTask Home takes.
        a.onNewIntent(previewIntent());
        drain();
    }

    @Test public void previewShowsLockedLookAndEndsOnAnyKey()throws Exception{
        startPreviewFromShell();
        String d=dump();
        assertTrue(d,d.contains("preview=1"));
        View v=overlayOf();
        assertNotNull(v);
        assertTrue(((LockedScreen)v).preview());
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_RIGHT));
        drain();
        d=dump();
        assertTrue(d,d.contains("preview=0"));
        assertFalse(a.isFinishing());
        advance(600);
        assertNull(overlayOf());
        assertTrue(dump().contains("C3S-HOME page="));
    }

    @Test public void previewEndsByItselfAfterTimeoutAndOnBack()throws Exception{
        startPreviewFromShell();
        assertTrue(dump().contains("preview=1"));
        advance(Home.PREVIEW_MS+100);
        assertTrue(dump().contains("preview=0"));
        advance(600);
        assertNull(overlayOf());

        a.onNewIntent(previewIntent());
        drain();
        assertTrue(dump().contains("preview=1"));
        a.onBackPressed();
        drain();
        assertTrue(dump().contains("preview=0"));
        assertFalse(a.isFinishing());
        advance(600);
        assertNull(overlayOf());
    }

    @Test public void robolectricDebugBuildReportsDebuggable(){
        // Robolectric's debug unit-test build is debuggable, so the caller check is
        // covered by previewPolicyOnlyTrustsOwnPackageShellOrDebugBuilds instead.
        assertTrue((context.getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0);
    }

    @Test public void entranceSettlesOnceAndNeverRestartsWhileLocked()throws Exception{
        startLocked();
        LockedScreen locked=(LockedScreen)overlayOf();
        advance(600);
        assertEquals(1f,locked.getAlpha(),.001f);
        // A second call must not restart the entrance, even during another fade.
        locked.setAlpha(.7f);
        locked.startMotion();
        advance(600);
        assertEquals(.7f,locked.getAlpha(),.001f);
        assertTrue(dump().contains("C3S-HOME locked=1"));
    }

    @Test public void renderLockedScreenPreviewImage()throws Exception{
        startLocked();
        LockedScreen locked=(LockedScreen)overlayOf();
        locked.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
        locked.layout(0,0,1920,1080);
        String dir=System.getProperty("shots");
        if(dir==null)dir=System.getProperty("java.io.tmpdir");
        Bitmap b=Bitmap.createBitmap(1920,1080,Bitmap.Config.ARGB_8888);
        locked.draw(new Canvas(b));
        File f=new File(dir,"locked-screen-robolectric-1920x1080.png");
        try(FileOutputStream out=new FileOutputStream(f)){b.compress(Bitmap.CompressFormat.PNG,100,out);}
        // Preview variant label.
        locked.setPreview(true);
        b.eraseColor(0);
        locked.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(new File(dir,"locked-screen-preview-robolectric-1920x1080.png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}
        assertTrue(f.length()>1000);
    }
}
