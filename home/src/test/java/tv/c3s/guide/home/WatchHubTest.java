package tv.c3s.guide.home;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.io.*;
import java.util.List;
import java.util.concurrent.TimeUnit;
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
public class WatchHubTest {
    Application context;
    ShadowPackageManager pm;
    ActivityController<WatchHub> controller;
    List<WatchRoutes.Entry> all=WatchRoutes.available(e->true);
    View root;WatchHub a;Bitmap bg;
    @Before public void setup(){
        context=RuntimeEnvironment.getApplication();pm=shadowOf(context.getPackageManager());
    }
    @After public void close(){if(controller!=null)controller.close();SkipService.route.end();WatchHub.background(null);}
    ActivityInfo add(WatchRoutes.Entry e,String target){
        ComponentName name=new ComponentName(e.pkg,target);
        ActivityInfo activity=pm.addActivityIfNotPresent(name);
        activity.enabled=true;activity.applicationInfo.enabled=true;activity.exported=true;
        pm.addOrUpdateActivity(activity);
        IntentFilter filter=new IntentFilter(e.action);
        filter.addCategory(e.category==null?Intent.CATEGORY_DEFAULT:e.category);
        pm.addIntentFilterForActivity(name,filter);
        return activity;
    }
    void install(int mask){
        for(WatchRoutes.Entry e:all)if((mask&(1<<e.key))!=0)add(e,e.activity);
    }
    void open(int mask)throws Exception{
        install(mask);
        bg=Wallpaper.load(context,null).still;
        assertNotNull(bg);WatchHub.background(bg);
        controller=Robolectric.buildActivity(WatchHub.class).setup().windowFocusChanged(true);
        a=controller.get();root=a.findViewById(android.R.id.content);
        settle();
    }
    void settle()throws Exception{
        for(int i=0;i<15;i++){
            shadowOf(Looper.getMainLooper()).idleFor(19,TimeUnit.MILLISECONDS);Thread.sleep(6);
        }
    }
    void press(int k){
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,k)));
        assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,k)));
    }
    String selected(){return root.findFocus()==null?"":String.valueOf(root.findFocus().getContentDescription());}
    void capture(String name)throws Exception{
        String folder=System.getProperty("shots");if(folder==null)return;
        Bitmap img=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(img));
        try(FileOutputStream out=new FileOutputStream(new File(folder,name+".png"))){
            img.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        img.recycle();
    }
    @Test public void liveEntriesAreGoneAndThreeMovieRoutesRemain(){
        assertEquals(3,all.size());
        for(WatchRoutes.Entry e:all)assertNotEquals("tv.c3s.guide.live",e.pkg);
        assertNull("看直播 entry removed",WatchRoutes.byKey(3));
        assertNull("频道列表 entry removed",WatchRoutes.byKey(4));
        assertEquals("com.jamdeo.tv.vod.newui.CategoryActivity",all.get(2).activity);
    }
    @Test public void fullRowFitsSafeAreaWithWideUndistortedCards()throws Exception{
        open(7);
        ViewGroup row=(ViewGroup)root.findFocus().getParent();
        int cards=0,previous=0;
        for(int i=0;i<row.getChildCount();i++){
            View card=row.getChildAt(i);
            if(!card.isShown() || card.getContentDescription()==null)continue;
            assertTrue(card.getWidth()>card.getHeight());
            assertTrue(card.getLeft()>=previous+10);
            assertTrue(card.getLeft()>=100 && card.getRight()<=row.getWidth()-100);
            previous=card.getRight();cards++;
        }
        assertEquals(3,cards);
        assertEquals("观看记录",selected());
    }
    @Test public void allThreeRoutesAndRemoteBack()throws Exception{
        open(7);
        String[] names={"观看记录","我的收藏","影片分类"};
        assertEquals(names[0],selected());press(21);assertEquals(names[0],selected());
        for(int i=0;i<3;i++){
            assertEquals(names[i],selected());assertNull(shadowOf(a).getNextStartedActivity());
            if(i==0)capture("watch-portal");
            press(23);settle();
            Intent it=shadowOf(a).getNextStartedActivity();
            assertNotNull("route "+i,it);
            WatchRoutes.Entry e=all.get(i);
            assertEquals(e.action,it.getAction());assertEquals(e.pkg,it.getPackage());
            assertEquals(new ComponentName(e.pkg,e.activity),it.getComponent());
            assertNull(it.getData());assertEquals(0,it.getFlags());
            if(i<2){
                assertEquals(1,it.getExtras().size());assertEquals(e.action,it.getStringExtra("action"));
            }else{
                assertEquals(1,it.getExtras().size());assertEquals(3,it.getIntExtra("New_Category_Id",-1));
            }
            assertFalse(it.hasCategory(Intent.CATEGORY_HOME));assertNull(shadowOf(a).getNextStartedActivity());
            if(i<2){
                controller.pause().stop().restart().start().resume().visible().windowFocusChanged(true);settle();
                assertEquals("row restored after returning",names[i],selected());
                press(22);
            }else{
                assertFalse("category stays drawn until covered",a.isFinishing());
                assertTrue("in-app route armed",SkipService.route.pending(SystemClock.uptimeMillis()));
                assertEquals(i,SkipService.route.item());
                controller.pause().stop();
                assertTrue("category exits to home once covered",a.isFinishing());
            }
        }
        // Back on an idle picker returns to our own Home, not the stock launcher.
        controller.close();controller=null;open(7);
        press(4);assertTrue(a.isFinishing());
        assertOwnHomeOnly();
    }
    @Test public void onlyVerifiedGenresAndKeepSelection()throws Exception{
        open(4);
        int[] ids={1,4,3}, downs={1,2,3};
        for(int n=0;n<ids.length;n++){
            for(int d=0;d<downs[n];d++)press(20);
            press(23);settle();
            Intent out=shadowOf(a).getNextStartedActivity();
            int id=ids[n];
            assertEquals("影片分类",selected());
            assertEquals(id,out.getIntExtra("New_Category_Id",-1));
            assertFalse("category stays drawn until covered",a.isFinishing());
            assertTrue("in-app route armed",SkipService.route.pending(SystemClock.uptimeMillis()));
            assertEquals(downs[n]%3+2,SkipService.route.item());
            controller.pause().stop();
            assertTrue("category exits to home once covered",a.isFinishing());
            controller.close();controller=null;open(4);
        }
        press(19);press(23);settle();
        assertEquals(4,shadowOf(a).getNextStartedActivity().getIntExtra("New_Category_Id",-1));
    }
    @Test public void nonExportedLauncherAndLookalikesCannotReplaceDestination()throws Exception{
        add(all.get(0),"com.ju.main.launcher.LauncherActivity");
        ActivityInfo hidden=add(all.get(2),all.get(2).activity);hidden.exported=false;pm.addOrUpdateActivity(hidden);
        open(0);press(23);settle();assertNull(shadowOf(a).getNextStartedActivity());
        press(4);assertTrue(a.isFinishing());
    }
    @Test public void partialAvailabilityAndNoFallback()throws Exception{
        open(4);assertEquals("影片分类",selected());
        context.getPackageManager().setApplicationEnabledSetting(all.get(2).pkg,PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
        press(23);settle();assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void immediatelyReturningRevokesTheLaunch()throws Exception{
        open(7);press(23);press(4);settle();
        assertTrue(a.isFinishing());assertOwnHomeOnly();
    }
    void assertOwnHomeOnly(){
        Intent next=shadowOf(a).getNextStartedActivity();
        assertNotNull(next);
        assertEquals(new ComponentName(context,Home.class),next.getComponent());
        assertFalse(next.hasCategory(Intent.CATEGORY_HOME));
        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP,next.getFlags());
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void backCallbackRevokesCategoryAndIgnoresRepeatKeys()throws Exception{
        open(4);
        press(23);settle();
        assertEquals("com.hisense.action.category",shadowOf(a).getNextStartedActivity().getAction());
        assertTrue(SkipService.route.pending(SystemClock.uptimeMillis()));
        a.onBackPressed();press(4);
        assertTrue(a.isFinishing());
        assertFalse(SkipService.route.pending(SystemClock.uptimeMillis()));
        assertOwnHomeOnly();
    }
    @Test public void lifecycleCancellationAndRepeatedKey()throws Exception{
        open(7);a.dispatchKeyEvent(new KeyEvent(10,130,KeyEvent.ACTION_DOWN,23,2));settle();
        assertNull(shadowOf(a).getNextStartedActivity());press(23);controller.pause().stop();settle();
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    @Test public void policyDoesNotFollowAnotherPackageOrPrivilegedActivity(){
        WatchRoutes.Entry e=all.get(2);
        ActivityInfo i=add(e,e.activity);assertTrue(WatchHub.usable(e,i));
        i.name="com.ju.main.launcher.LauncherActivity";assertFalse(WatchHub.usable(e,i));i.name=e.activity;
        i.applicationInfo.flags|=ApplicationInfo.FLAG_SUSPENDED;assertFalse(WatchHub.usable(e,i));
        i.applicationInfo.flags&=~ApplicationInfo.FLAG_SUSPENDED;i.exported=false;assertFalse(WatchHub.usable(e,i));
        i.exported=true;i.permission="vendor.perm";assertFalse(WatchHub.usable(e,i));
        i.permission=null;i.enabled=false;assertFalse(WatchHub.usable(e,i));
        i.enabled=true;i.packageName="untrusted.app";assertFalse(WatchHub.usable(e,i));
    }
}
