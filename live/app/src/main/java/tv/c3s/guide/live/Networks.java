package tv.c3s.guide.live;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import java.util.*;

/** One in-process network context, not a geolocation or history of networks. */
final class Networks {
    static final class Session {
        final RouteBook book=new RouteBook();
        private Network network;
        private int transport;
    }
    private static final Session current=new Session();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ConnectivityManager manager;
    private final Runnable changed;
    private boolean active,listening;
    private int changes;
    private final ConnectivityManager.NetworkCallback callback=new ConnectivityManager.NetworkCallback(){
        @Override public void onAvailable(Network network){refresh();}
        @Override public void onLost(Network network){refresh();}
        @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities properties){refresh();}
    };
    Networks(Context c,Runnable onChange){
        changed=onChange;
        manager=c.getApplicationContext().getSystemService(ConnectivityManager.class);
    }
    Session session(){return current;}
    private static int transport(NetworkCapabilities c){
        if(c==null)return 0;
        return (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?1:0)|
            (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?2:0)|
            (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?4:0)|
            (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?8:0);
    }
    void start(){
        if(active)return;
        active=true;
        if(manager!=null){
            try{manager.registerDefaultNetworkCallback(callback,ui);listening=true;}
            catch(RuntimeException ignored){}
        }
        refresh();
    }
    private void refresh(){
        if(!active || manager==null)return;
        Network network;
        int type;
        try{
            network=manager.getActiveNetwork();
            type=network==null?0:transport(manager.getNetworkCapabilities(network));
        }catch(RuntimeException ignored){return;}
        if(Objects.equals(current.network,network)&&current.transport==type)return;
        current.network=network;current.transport=type;
        current.book.clear();changes++;
        if(network!=null){changed.run();}
    }
    void pause(){
        active=false;
        if(listening){
            try{manager.unregisterNetworkCallback(callback);}catch(RuntimeException ignored){}
            listening=false;
        }
    }
    void close(){pause();}
    String counters(){
        return " netChanges="+changes;
    }
}
