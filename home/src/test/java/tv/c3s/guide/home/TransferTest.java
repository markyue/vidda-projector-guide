package tv.c3s.guide.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.widget.TextView;
import java.lang.reflect.Field;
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
public class TransferTest {
    Transfer t;
    ActivityController<Transfer> controller;

    static Object value(Object o,String name)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    @After public void close(){if(controller!=null)controller.close();}

    @Test public void uploadPageShowsTheExactUrlAsALargeScannableQrCode()throws Exception{
        controller=Robolectric.buildActivity(Transfer.class).setup();
        t=controller.get();
        TextView url=(TextView)value(t,"url");
        QrView qr=(QrView)value(t,"qr");
        String address=null;
        for(int i=0;i<150;i++){
            shadowOf(Looper.getMainLooper()).idleFor(50,TimeUnit.MILLISECONDS);
            Thread.sleep(15);
            CharSequence shown=url.getText();
            if(shown!=null && shown.toString().startsWith("http://") && qr.hasCode()){
                address=shown.toString();break;
            }
        }
        assertNotNull("upload server should bind to a LAN address, got: "+url.getText(),address);
        assertTrue(address,address.startsWith("http://"));
        assertTrue(address,address.endsWith(":"+Transfer.PORT));
        assertEquals("QR payload must be the same URL shown on the page",address,qr.address());
        assertTrue(qr.hasCode());
        int minimum=Math.round(t.getResources().getDisplayMetrics().density*300);
        assertTrue("QR view should occupy at least 300dp square: "+qr.getWidth()+"x"+qr.getHeight(),
            qr.getWidth()>=minimum && qr.getHeight()>=minimum);
        assertTrue("QR is shown on the upload page",qr.isShown());

        String shots=System.getProperty("shots");
        if(shots!=null){
            android.view.View root=t.findViewById(android.R.id.content);
            Bitmap whole=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
            root.draw(new Canvas(whole));
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(shots,"transfer-qr.png"))){
                whole.compress(Bitmap.CompressFormat.PNG,100,out);
            }
            whole.recycle();
        }
        Bitmap shot=Bitmap.createBitmap(qr.getWidth(),qr.getHeight(),Bitmap.Config.ARGB_8888);
        qr.draw(new Canvas(shot));
        int dark=0,light=0;
        for(int y=0;y<shot.getHeight();y++){
            for(int x=0;x<shot.getWidth();x++){
                int c=shot.getPixel(x,y);
                if(Color.red(c)<80 && Color.green(c)<80 && Color.blue(c)<80)dark++;
                else if(Color.red(c)>240 && Color.green(c)>240 && Color.blue(c)>240)light++;
            }
        }
        int total=shot.getWidth()*shot.getHeight();
        assertTrue("dark modules drawn: "+dark,dark>total/20);
        assertTrue("white background and quiet zone drawn: "+light,light>total/20);
        shot.recycle();
    }
}
