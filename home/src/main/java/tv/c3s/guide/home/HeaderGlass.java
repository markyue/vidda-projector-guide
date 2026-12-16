package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** The resting header is just type and a symbol. Only focus and forecast
 * reveal the tinted still sample. No video reads, captures or live blur. */
final class HeaderGlass extends View {
    private final WeatherView weather;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Shader fill=new LinearGradient(82,39,155,224,
        0x9b31455e,0xcc091727,Shader.TileMode.CLAMP);
    private Shader sample;
    HeaderGlass(Context c,WeatherView weather){
        super(c);this.weather=weather;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void tint(Shader shader){sample=shader;if(weather.glassVisible())invalidate();}
    @Override protected void onDraw(Canvas c){
        if(!weather.glassVisible())return;
        c.save();c.scale(getWidth()/1088f,getHeight()/244f);
        float right=weather.glassRight(),bottom=weather.glassBottom();
        if(sample!=null){
            brush.setColor(0xa0ffffff);brush.setShader(sample);
            c.drawRoundRect(60,38,right,bottom,34,34,brush);
        }
        brush.setColor(0xffffffff);brush.setShader(fill);
        c.drawRoundRect(60,38,right,bottom,34,34,brush);
        brush.setShader(null);c.restore();
    }
}
