package tv.c3s.guide.live;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public final class LocalOnlyTest {
    private static final String SAMPLE="Film 4K,https://a.invalid/ultra\nNews,https://a.invalid/first\nNews,https://b.invalid/second";
    private static final Set<String> NONE=Collections.emptySet();
    private Context context;
    private StationStore store;
    private File incoming;
    private ActivityController<Main> controller;

    @Before public void setup() throws Exception {
        context=RuntimeEnvironment.getApplication();
        store=new StationStore(context);store.clear();
        incoming=new File(context.getExternalFilesDir(null),"incoming.m3u");
        Files.deleteIfExists(incoming.toPath());
    }
    @After public void close()throws Exception{
        if(controller!=null)controller.close();
        Files.deleteIfExists(incoming.toPath());
    }
    private void stage(String text)throws Exception{
        Files.write(incoming.toPath(),text.getBytes(StandardCharsets.UTF_8));
    }
    @Test public void importReplacesOnlyWithValidCatalog()throws Exception{
        assertNull(store.load(NONE).remembered("missing"));
        assertThrows(FileNotFoundException.class,()->store.importStaged(NONE));
        stage(SAMPLE);
        Catalog a=store.importStaged(NONE);
        assertFalse(incoming.exists());
        assertEquals(2,a.customCount);
        Catalog.Channel first=a.remembered("no history");
        assertEquals("News",first.name);
        assertEquals(2,first.urls.size());assertTrue(a.step(first,1).ultra);
        assertThrows(IOException.class,()->store.replace(Uri.parse("https://example.invalid/x"),NONE));
        stage("#EXTM3U\n#EXT-X-TARGETDURATION:6\n");
        assertThrows(IOException.class,()->store.importStaged(NONE));
        assertFalse(incoming.exists());
        assertEquals(2,store.load(NONE).customCount);
        Files.write(incoming.toPath(),new byte[]{(byte)0xfe,(byte)0xff});
        assertThrows(IOException.class,()->store.importStaged(NONE));
        assertEquals(2,store.load(NONE).customCount);
        assertThrows(IOException.class,()->StationStore.read(new ByteArrayInputStream(new byte[StationStore.LIMIT+1])));
        assertNull(store.clear().remembered(first.key));assertTrue(store.load(NONE).all.items.isEmpty());
    }
    @Test public void systemDocumentRequiresContentUri()throws Exception{
        Uri doc=Uri.parse("content://test.documents/playlist");
        shadowOf(context.getContentResolver()).registerInputStream(doc,new ByteArrayInputStream(SAMPLE.getBytes(StandardCharsets.UTF_8)));
        assertEquals(2,store.replace(doc,NONE).customCount);
        assertEquals(2,store.load(NONE).customCount);
    }
    private void idle(Main a)throws Exception{
        for(int n=0;n<150 && a.loading;n++){
            Thread.sleep(10);shadowOf(Looper.getMainLooper()).idleFor(10,TimeUnit.MILLISECONDS);
        }
        assertFalse(a.loading);
    }
    private void press(Main a,int k){
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,k));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,k));
    }
    @Test public void emptySessionNeverStartsAPlayerOrReadsStagedFileByItself()throws Exception{
        stage(SAMPLE);
        Intent launch=new Intent("tv.c3s.guide.live.CHANNELS",Uri.parse("https://example.invalid/ignored"));
        controller=Robolectric.buildActivity(Main.class,launch).setup().windowFocusChanged(true);
        Main a=controller.get();idle(a);
        assertNull(a.current);assertNull(a.engine);assertTrue(incoming.exists());
        assertEquals(Main.WATCH,a.mode);assertEquals(0,a.catalog.customCount);
        View root=a.findViewById(android.R.id.content);
        root.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
        root.layout(0,0,1920,1080);
        Bitmap frame=Bitmap.createBitmap(1920,1080,Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(frame));assertNotEquals(0,frame.getPixel(149,356));
        String shots=System.getProperty("shots");
        if(shots!=null){
            new File(shots).mkdirs();
            try(FileOutputStream out=new FileOutputStream(new File(shots,"live-empty.png"))){
                frame.compress(Bitmap.CompressFormat.PNG,100,out);
            }
        }
        frame.recycle();
        press(a,KeyEvent.KEYCODE_DPAD_DOWN);assertEquals(1,a.setting);
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER));
        assertTrue(incoming.exists());assertFalse(a.loading);
        stage("Invalid");
        press(a,KeyEvent.KEYCODE_DPAD_CENTER);idle(a);
        assertNull(a.engine);assertTrue(a.notice.contains("清单无效"));assertNull(a.current);
        press(a,KeyEvent.KEYCODE_DPAD_UP);press(a,KeyEvent.KEYCODE_DPAD_CENTER);
        Intent picker=shadowOf(a).getNextStartedActivity();
        assertNotNull(picker);assertEquals(Intent.ACTION_OPEN_DOCUMENT,picker.getAction());
        assertTrue(picker.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false));
        press(a,KeyEvent.KEYCODE_BACK);assertTrue(a.isFinishing());
    }

    @Test public void cancelIsTheDefaultAndDoesNotStartNetworking()throws Exception{
        stage(Subscription.MARK+"\nhttps://feeds.invalid/source");
        controller=Robolectric.buildActivity(Main.class).setup().windowFocusChanged(true);
        Main a=controller.get();idle(a);
        press(a,KeyEvent.KEYCODE_DPAD_DOWN);press(a,KeyEvent.KEYCODE_DPAD_CENTER);idle(a);
        assertEquals(Main.SUBSCRIBE,a.mode);assertFalse(a.subscribed());assertFalse(a.updating());
        assertEquals("feeds.invalid",a.offeredHost());assertEquals(0,a.setting);
        press(a,KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(Main.WATCH,a.mode);assertFalse(a.subscribed());assertFalse(a.updating());
        assertNull(a.current);assertFalse(incoming.exists());assertNull(a.engine);
    }
    @Test public void addressAndPlaylistCommitTogetherAndClearTogether()throws Exception{
        String link="https://feeds.invalid/list";
        stage(Subscription.MARK+"\r\n"+link);
        StationStore.Offer offer=assertThrows(StationStore.Offer.class,()->store.importStaged(NONE));
        assertEquals(link,offer.address);assertTrue(store.endpoint.isEmpty());
        assertEquals(2,store.downloaded(SAMPLE.getBytes(StandardCharsets.UTF_8),NONE,link).customCount);
        StationStore restarted=new StationStore(context);
        assertEquals(2,restarted.load(NONE).customCount);
        assertEquals(link,restarted.endpoint);assertTrue(restarted.updated>0);
        byte[] bad=(Subscription.MARK+"\nhttps://another.invalid/list").getBytes(StandardCharsets.UTF_8);
        assertThrows(IOException.class,()->restarted.downloaded(bad,NONE,link));
        assertThrows(IOException.class,()->restarted.downloaded(new byte[0],NONE,link));
        assertEquals(2,restarted.load(NONE).customCount);
        assertEquals(link,restarted.endpoint);
        stage(SAMPLE);
        assertEquals(2,restarted.importStaged(NONE).customCount);
        assertTrue(restarted.endpoint.isEmpty());
        restarted.downloaded(SAMPLE.getBytes(StandardCharsets.UTF_8),NONE,link);
        restarted.clear();assertTrue(restarted.endpoint.isEmpty());assertEquals(0,restarted.updated);
        assertEquals(0,store.load(NONE).customCount);
    }
}
