package tv.c3s.guide.weather;

import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.*;
import tv.c3s.guide.forecast.Sky;
import tv.c3s.guide.forecast.CityBook;
import java.util.HashMap;

/** Signature-protected, bound only while the launcher is visible. No start or alarm entry point. */
public final class WeatherService extends Service {
    private final Handler ui=new Handler(Looper.getMainLooper(),this::receive);
    private final Messenger channel=new Messenger(ui);
    private Runnable expiry;
    private boolean bound;
    private WeatherFetch active;
    private Thread task;
    @Override public IBinder onBind(Intent i){bound=true;return channel.getBinder();}
    private boolean authorized(int uid){
        try {
            PackageManager pm=getPackageManager();
            return uid>=0 && pm.getPackageUid(Sky.HOST,0)==uid &&
                pm.checkSignatures(getApplicationInfo().uid,uid)==PackageManager.SIGNATURE_MATCH;
        }catch(PackageManager.NameNotFoundException | RuntimeException missing){return false;}
    }
    private boolean receive(Message m){
        if(!bound || m.what!=Sky.READ || m.replyTo==null || active!=null || !authorized(m.sendingUid))return true;
        Bundle b=m.getData();
        String rayName=b==null?null:b.getString("rayName");
        if(rayName!=null){
            int lat=b.getInt("rayLatE1",9999), lon=b.getInt("rayLonE1",9999);
            if(!Sky.nameAllowed(rayName) || lat<-900 || lat>900 || lon<-1800 || lon>1800)return true;
            HashMap<String,Object> place=new HashMap<>();
            place.put("city",rayName);place.put("latE1",lat);place.put("lonE1",lon);
            begin(m.replyTo,new WeatherFetch(false),CityBook.NETWORK,place);
            return true;
        }
        if(!CityBook.enabled(m.arg1))return true;
        begin(m.replyTo,new WeatherFetch(),m.arg1,null);
        return true;
    }
    private void begin(Messenger reply,WeatherFetch call,int code,HashMap<String,Object> given){
        active=call;
        expiry=()->finish(call,reply,"",true);
        ui.postDelayed(expiry,WeatherFetch.BUDGET_MS);
        task=new Thread(()->{
            String summary="";
            try{
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                // Only a bundled key or the explicitly selected network mode can request data.
                Sky result;
                if(given!=null)result=call.read(given);
                else if(code==CityBook.NETWORK)result=call.read();
                else{
                    CityBook.City city=CityBook.read(getAssets().open("cities.tsv")).get(code);
                    if(city==null)throw new java.io.IOException();
                    HashMap<String,Object> place=new HashMap<>();
                    place.put("city",city.name);place.put("latE1",city.latitude);place.put("lonE1",city.longitude);
                    result=call.read(place);
                }
                if(result!=null)summary=result.encode();
            }catch(Exception offline){/* No URLs, coordinates or error bodies in logs. */}
            final String value=summary;
            ui.post(()->finish(call,reply,value,false));
        },"weather-network");
        task.start();
    }
    private void finish(WeatherFetch call,Messenger reply,String value,boolean timedOut){
        if(call!=active)return;
        release(timedOut);
        Message out=Message.obtain(null,Sky.RESULT);
        out.getData().putString("forecast",value);
        try{reply.send(out);}catch(RemoteException | RuntimeException gone){}
    }
    private void release(boolean cancel){
        if(expiry!=null)ui.removeCallbacks(expiry);
        expiry=null;
        if(cancel && active!=null)active.cancel();
        if(cancel && task!=null)task.interrupt();
        active=null;task=null;
    }
    @Override public boolean onUnbind(Intent intent){bound=false;release(true);return false;}
    @Override public void onDestroy(){bound=false;release(true);super.onDestroy();}
}
