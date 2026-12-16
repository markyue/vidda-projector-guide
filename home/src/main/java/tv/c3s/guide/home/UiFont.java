package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.Typeface;

/** A small, static set of Chinese labels. Other characters use Android fallback. */
final class UiFont {
    private static Typeface medium;
    private UiFont(){}
    static synchronized Typeface medium(Context c){
        if(medium==null){
            try{
                medium=new Typeface.Builder(c.getAssets(),"C3SUI-Medium.ttf")
                    .setWeight(550).setFallback("sans-serif").build();
            }catch(RuntimeException ignored){}
            if(medium==null)medium=Typeface.create(Typeface.SANS_SERIF,500,false);
        }
        return medium;
    }
}
