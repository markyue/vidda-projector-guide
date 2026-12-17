package tv.c3s.guide.home;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/** Resolve one offline scene after unlock. Never accept an external URI or path. */
final class Wallpaper {
    static final String STILL="aerial-still.jpg", MOVIE="aerial-flight.mp4";
    final Bitmap still;
    final File movie;
    final boolean bundled;
    private Wallpaper(Bitmap still,File movie,boolean bundled){
        this.still=still;this.movie=movie;this.bundled=bundled;
    }
    // Only the app's two known files. Run on the background worker when
    // returning to Home. Never poll, keep a service, or re-decode an unchanged JPEG.
    static long[] revision(Context app){
        try{
            File dir=app.getExternalFilesDir(null);
            if(dir!=null){
                File poster=new File(dir,STILL), movie=new File(dir,MOVIE);
                return new long[]{poster.length(),poster.lastModified(),movie.length(),movie.lastModified()};
            }
        }catch(RuntimeException unavailable){/* Use the built-in scene until storage returns. */}
        return new long[0];
    }
    // Only the two known still sizes are trusted. 1080p remains the default
    // pair; a 3840x2160 still gives the 4K plane a native backdrop.
    static boolean acceptedStill(int w,int h){
        return (w==1920 && h==1080) || (w==3840 && h==2160);
    }
    static Wallpaper load(Context app,Bitmap fallback){
        try{
            File dir=app.getExternalFilesDir(null);
            if(dir!=null){
                File poster=new File(dir,STILL), movie=new File(dir,MOVIE);
                if(poster.isFile() && poster.length()>0 && poster.length()<=8L*1024*1024){
                    BitmapFactory.Options size=new BitmapFactory.Options();
                    size.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(poster.getPath(),size);
                    if(acceptedStill(size.outWidth,size.outHeight) && "image/jpeg".equals(size.outMimeType)){
                        Bitmap still=BitmapFactory.decodeFile(poster.getPath());
                        if(still!=null)return new Wallpaper(still,movie.isFile()&&movie.length()>0?movie:null,false);
                    }
                }
            }
        }catch(RuntimeException unavailable){/* Removable or encrypted storage is unavailable. */}
        try(InputStream in=app.getAssets().open(STILL)){
            Bitmap still=BitmapFactory.decodeStream(in);
            if(still!=null){
                boolean hasVideo=false;
                try(AssetFileDescriptor fd=app.getAssets().openFd(MOVIE)){
                    hasVideo=fd.getLength()>0;
                }catch(IOException | RuntimeException absent){/* Keep the bundled still. */}
                return new Wallpaper(still,null,hasVideo);
            }
        }catch(IOException | RuntimeException absent){/* A build without the sample still works. */}
        return new Wallpaper(fallback!=null?fallback:Horizon.render(),null,false);
    }
}
