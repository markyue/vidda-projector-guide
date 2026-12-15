package tv.c3s.guide.home;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.concurrent.Executor;
import tv.c3s.guide.forecast.Sky;
import tv.c3s.guide.forecast.CityBook;

/** Driven by Home's visibility and existing clock. No job, periodic wake-up or network API. */
final class SkyClient {
    interface Listener {void show(Sky reading,boolean busy);}
    static final String FILE="local_weather";
    private final Context context;
    private final Listener listener;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Executor lane;
    private SharedPreferences prefs;
    private Sky reading;
    private boolean visible,started,ready,interactive,scheduled,closed;
    private long fetched,attempt,quietUntil;
    private Flight current;
    private int selection=CityBook.ASK;
    private String city="";
    private boolean changedBeforeReady;
    int selected(){return selection;}
    String name(){return city;}
    void choose(int id,String name){
        if(closed || (id!=CityBook.OFF && !CityBook.enabled(id)) || (id>0 && !Sky.nameAllowed(name)))return;
        if(current!=null)current.release();
        scheduled=false;ui.removeCallbacks(check);
        selection=id;city=id>0?name:"";
        fetched=attempt=0;reading=null;
        if(!ready)changedBeforeReady=true;else saveChoice();
        if(visible){quietUntil=0;pulse();present();}
    }
    private void saveChoice(){
        if(prefs==null)return;
        SharedPreferences file=prefs;
        int code=selection;String label=city;
        lane.execute(()->{
            try{file.edit().clear().putInt("selection",code).putString("place",label).apply();}
            catch(RuntimeException ignored){}
        });
    }
    private final Runnable check=this::start;
    SkyClient(Context owner,Executor lane,Listener listener){
        this.context=owner;this.lane=lane;this.listener=listener;
    }
    private void present(){
        if(visible && !closed)listener.show(reading,!ready || current!=null || scheduled);
    }
    void resume(){
        if(closed)return;
        visible=true;
        quietUntil=SystemClock.uptimeMillis()+2100;
        if(started){pulse();present();return;}
        started=true;
        lane.execute(()->{
            SharedPreferences file=null;
            Sky cached=null;long success=0,failed=0;int key=CityBook.ASK;String label="";
            try {
                file=context.getSharedPreferences(FILE,Context.MODE_PRIVATE);
                key=file.getInt("selection",CityBook.ASK);
                label=file.getString("place","");
                if(key>0 && !Sky.nameAllowed(label))key=CityBook.ASK;
                if(!CityBook.enabled(key) && key!=CityBook.OFF)key=CityBook.ASK;
                if(CityBook.enabled(key))cached=Sky.read(file.getString("data",""),System.currentTimeMillis());
                if(key>0 && cached!=null && !cached.city.equals(label))cached=null;
                success=file.getLong("fetched",0);failed=file.getLong("failed",0);
            }catch(RuntimeException ignore){}
            final Sky data=cached;final SharedPreferences store=file;
            final long when=success,retry=failed;final int code=key;final String place=label;
            ui.post(()->{
                if(closed)return;
                prefs=store;ready=true;
                if(changedBeforeReady){changedBeforeReady=false;saveChoice();}
                else{selection=code;city=code>0?place:"";reading=data;fetched=when;attempt=retry;}
                pulse();present();
            });
        });
    }
    void input(){
        if(!interactive)quietUntil=Math.max(quietUntil,SystemClock.uptimeMillis()+1050L);
    }
    void details(boolean showing){
        interactive=showing;
        if(!showing || !visible)return;
        if(scheduled){ui.removeCallbacks(check);scheduled=false;}
        pulse();present();
    }
    void pulse(){
        if(!visible || closed || !ready || !CityBook.enabled(selection))return;
        long now=System.currentTimeMillis();
        if(reading!=null && !reading.usable(now)){reading=null;present();}
        if(current!=null || scheduled || Sky.until(now,fetched,attempt,reading,interactive)>0)return;
        scheduled=true;
        ui.postAtTime(check,interactive?SystemClock.uptimeMillis():quietUntil);
    }
    private void start(){
        if(!visible || closed || !scheduled || !CityBook.enabled(selection))return;
        if(!interactive && SystemClock.uptimeMillis()<quietUntil){ui.postAtTime(check,quietUntil);return;}
        scheduled=false;
        Flight f=new Flight();
        current=f;
        present();
        ui.postDelayed(f.timeout,12500);
        // Verification includes package-manager IPC. Keep it off the key and draw paths.
        lane.execute(()->{
            boolean ok=false;
            try{
                PowerManager power=context.getSystemService(PowerManager.class);
                ok=(power==null || power.isInteractive()) &&
                    context.getPackageManager().checkSignatures(Sky.HOST,Sky.PROVIDER)==PackageManager.SIGNATURE_MATCH;
            }catch(RuntimeException missing){}
            final boolean trusted=ok;
            ui.post(()->{
                if(current!=f || !visible || closed)return;
                if(!trusted){f.done(null);return;}
                try{
                    Intent i=new Intent().setComponent(new ComponentName(Sky.PROVIDER,Sky.SERVICE))
                        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                    f.bound=context.bindService(i,f,Context.BIND_AUTO_CREATE|Context.BIND_NOT_FOREGROUND);
                    if(!f.bound)f.done(null);
                }catch(RuntimeException denied){f.done(null);}
            });
        });
    }
    void pause(){
        visible=false;interactive=false;
        ui.removeCallbacks(check);scheduled=false;
        if(current!=null){
            current.release();
            // Short in-memory cooldown only. A quick departure is not a connectivity failure.
            attempt=System.currentTimeMillis()-(Sky.RETRY-15_000);
        }
    }
    void close(){pause();closed=true;ui.removeCallbacksAndMessages(null);}
    private final class Flight implements ServiceConnection {
        boolean bound;
        final Runnable timeout=()->done(null);
        @Override public void onServiceConnected(ComponentName name,IBinder binder){
            if(current!=this)return;
            if(!Sky.PROVIDER.equals(name.getPackageName()) || !Sky.SERVICE.equals(name.getClassName())){
                done(null);return;
            }
            Message request=Message.obtain(null,Sky.READ);request.arg1=selection;
            request.replyTo=new Messenger(new Handler(Looper.getMainLooper(),reply->{
                if(current!=this)return true;
                Sky got=null;
                try{
                    if(reply.what==Sky.RESULT)got=Sky.read(reply.getData().getString("forecast"),System.currentTimeMillis());
                }catch(RuntimeException ignored){}
                done(got);return true;
            }));
            try{new Messenger(binder).send(request);}
            catch(RemoteException | RuntimeException gone){done(null);}
        }
        @Override public void onServiceDisconnected(ComponentName name){done(null);}
        @Override public void onBindingDied(ComponentName name){done(null);}
        @Override public void onNullBinding(ComponentName name){done(null);}
        void release(){
            current=null;ui.removeCallbacks(timeout);
            if(bound){
                bound=false;
                try{context.unbindService(this);}catch(RuntimeException ignored){}
            }
        }
        void done(Sky got){
            if(current!=this)return;
            release();
            long now=System.currentTimeMillis();
            if(got!=null && got.usable(now) && (selection==CityBook.NETWORK || city.equals(got.city))){reading=got;fetched=now;attempt=0;}
            else{
                attempt=now;
                if(reading!=null && !reading.usable(now))reading=null;
            }
            if(prefs!=null){
                SharedPreferences store=prefs;
                long last=fetched,failed=attempt;
                Sky copy=reading;
                lane.execute(()->{
                    try{
                        SharedPreferences.Editor e=store.edit().putLong("fetched",last).putLong("failed",failed);
                        if(copy!=null)e.putString("data",copy.encode());
                        else e.remove("data");
                        e.apply();
                    }catch(RuntimeException ignored){}
                });
            }
            present();
        }
    }
}
