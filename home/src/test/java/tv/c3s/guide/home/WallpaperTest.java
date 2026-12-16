package tv.c3s.guide.home;

import android.content.Context;
import android.content.ContextWrapper;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class WallpaperTest {
    @Rule public final TemporaryFolder temp=new TemporaryFolder();
    private Context files(File dir){
        return new ContextWrapper(RuntimeEnvironment.getApplication()){
            @Override public File getExternalFilesDir(String ignored){return dir;}
        };
    }
    @Test public void cleanInstallLoadsTheBundledStillAndMp4Sample()throws Exception{
        Context app=files(null);
        Wallpaper w=Wallpaper.load(app,null);
        assertNull(w.movie);assertTrue(w.bundled);
        assertEquals(1920,w.still.getWidth());assertEquals(1080,w.still.getHeight());
        try(InputStream in=app.getAssets().open(Wallpaper.MOVIE)){
            java.io.DataInputStream header=new java.io.DataInputStream(in);
            assertTrue(header.readInt()>=8);
            assertEquals(0x66747970,header.readInt()); // ftyp
        }
        w.still.recycle();
    }
    @Test public void onlyAValidOverrideCanReplaceTheBundledPair()throws Exception{
        File dir=temp.newFolder();
        Context app=files(dir);
        File poster=new File(dir,Wallpaper.STILL),clip=new File(dir,Wallpaper.MOVIE);
        Files.write(clip.toPath(),new byte[]{1});
        Files.write(poster.toPath(),new byte[]{1});
        Wallpaper ignored=Wallpaper.load(app,null);
        assertTrue(ignored.bundled);assertNull(ignored.movie);ignored.still.recycle();
        try(InputStream in=app.getAssets().open(Wallpaper.STILL)){
            Files.copy(in,poster.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        Wallpaper imported=Wallpaper.load(app,null);
        assertFalse(imported.bundled);assertEquals(clip,imported.movie);imported.still.recycle();
        Files.delete(clip.toPath());
        Wallpaper still=Wallpaper.load(app,null);
        assertFalse(still.bundled);assertNull(still.movie);assertNotNull(still.still);
        still.still.recycle();
    }
}
