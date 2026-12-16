package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/** Loaded only on the existing art worker. No directory scans, polling or network. */
final class LocalTile {
    private LocalTile(){}
    static void preferOriginal(Context context,String pkg,boolean original){
        android.content.SharedPreferences.Editor e=context.getSharedPreferences(HomeApps.FILE,0).edit();
        if(original)e.putBoolean("original."+pkg,true);
        else e.remove("original."+pkg);
        e.apply();
    }
    static Bitmap read(Context context,String pkg){
        if(!HomeApps.valid(pkg) || pkg.length()>150)return null;
        try{
            if(context.getSharedPreferences(HomeApps.FILE,0).getBoolean("original."+pkg,false))return null;
            File dir=context.getExternalFilesDir(null);
            if(dir==null)return null;
            File file=new File(dir,"tile-"+pkg+".jpg");
            if(!file.isFile() || file.length()==0 || file.length()>262144 || Files.isSymbolicLink(file.toPath()))return null;
            // Check dimensions and decode the same bounded byte array.
            byte[] data;
            try(java.io.FileInputStream input=new java.io.FileInputStream(file)){
                data=input.readNBytes(262145);
            }
            if(data.length>262144)return null;
            BitmapFactory.Options opt=new BitmapFactory.Options();
            opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,opt);
            if(opt.outWidth!=352 || opt.outHeight!=198 || !"image/jpeg".equals(opt.outMimeType))return null;
            return BitmapFactory.decodeByteArray(data,0,data.length);
        }catch(IOException | RuntimeException ignored){return null;}
    }
}
