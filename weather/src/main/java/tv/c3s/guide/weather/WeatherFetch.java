package tv.c3s.guide.weather;

import tv.c3s.guide.forecast.Sky;
import android.os.SystemClock;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import javax.net.ssl.HttpsURLConnection;

/** Private one-shot transport. Neither a URL nor coordinates are accepted from a caller. */
final class WeatherFetch {
    private static final String PLACE="https://ipwho.is/?lang=zh-CN&fields=success,city,region,latitude,longitude";
    private static final String FORECAST="https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f"+
        "&current=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min"+
        "&forecast_days=3&timezone=auto&timeformat=unixtime";
    private static final int LIMIT=8192;
    interface Source { JSONObject get(String url) throws Exception; }
    private final Source source;
    // Both lookups share one time budget. Never keep a timer thread alive while idle.
    static final int BUDGET_MS=10000;
    private final long deadline=SystemClock.elapsedRealtime()+BUDGET_MS;
    private final AtomicReference<HttpsURLConnection> wire=new AtomicReference<>();
    private volatile boolean stopped;
    WeatherFetch(){source=this::get;}
    WeatherFetch(Source fake){source=fake;}
    void cancel(){
        stopped=true;
        HttpsURLConnection connection=wire.getAndSet(null);
        if(connection==null)return;
        // TLS shutdown may block. onUnbind and the service watchdog run on the UI thread.
        new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            close(connection);
        },"Weather-close").start();
    }
    private static void close(HttpsURLConnection c){
        try{c.disconnect();}catch(RuntimeException alreadyClosed){}
    }
    private int check() throws IOException {
        long left=deadline-SystemClock.elapsedRealtime();
        if(stopped || left<=0 || Thread.currentThread().isInterrupted())throw new IOException();
        return (int)Math.min(left,BUDGET_MS);
    }
    private JSONObject get(String url) throws Exception {
        check();
        return response((HttpsURLConnection)new URL(url).openConnection());
    }
    JSONObject response(HttpsURLConnection c) throws Exception {
        if(!wire.compareAndSet(null,c)){close(c);throw new IOException();}
        try {
            int left=check();
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent","C3S-Weather/1.0.2");
            c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Accept-Encoding","identity");
            c.setConnectTimeout(Math.min(3200,left));
            c.setReadTimeout(Math.min(3700,left));
            check();
            if(c.getResponseCode()!=200 || c.getContentLengthLong()>LIMIT)throw new IOException();
            check();
            ByteArrayOutputStream data=new ByteArrayOutputStream(1024);
            byte[] buf=new byte[1024];
            try(InputStream in=c.getInputStream()){
                while(true){
                    check();
                    int n=in.read(buf);
                    if(n<0)break;
                    if(n==0 || data.size()+n>LIMIT)throw new IOException();
                    data.write(buf,0,n);
                }
            }
            check();
            return new JSONObject(new String(data.toByteArray(),StandardCharsets.UTF_8));
        }finally{
            if(wire.compareAndSet(c,null))close(c);
        }
    }
    private static double number(Object x, double low,double high) throws IOException{
        if(!(x instanceof Number))throw new IOException();
        double v=((Number)x).doubleValue();
        if(!Double.isFinite(v) || v<low || v>high)throw new IOException();
        return v;
    }
    private static long integer(Object x,int low,long high) throws IOException{
        double v=number(x,low,high);
        if(v!=Math.rint(v))throw new IOException();
        return (long)v;
    }
    private static int deg(Object o) throws IOException{
        double v=number(o,-100,70);
        return (int)Math.copySign(Math.round(Math.abs(v)),v);
    }
    private static int code(Object o) throws IOException{return (int)integer(o,0,99);}
    private static JSONArray three(JSONObject daily,String field) throws Exception{
        JSONArray a=daily.getJSONArray(field);
        if(a.length()!=3)throw new IOException();
        return a;
    }
    private static String place(Object x){
        if(!(x instanceof String))return null;
        String text=((String)x).trim();
        return Sky.nameAllowed(text)?text:null;
    }

    /** Manual city selection can never fall back to IP discovery. */
    Sky read(Map<String,?> settings) throws Exception {
        check();
        if(settings==null)return null;
        if(settings.isEmpty())return null;
        Object city=settings.get("city"),lat=settings.get("latE1"),lon=settings.get("lonE1");
        if(!(city instanceof String) || !Sky.nameAllowed((String)city)
                || !(lat instanceof Integer) || !(lon instanceof Integer))return null;
        int y=(Integer)lat,x=(Integer)lon;
        if(y < -900 || y > 900 || x < -1800 || x > 1800)return null;
        return forecast((String)city,y/10.0,x/10.0,true);
    }

    // Coastal locations can map to an adjacent land cell. Compare the shortest longitude
    // distance so a model grid crossing the date line is treated the same as any other.
    private static boolean nearby(JSONObject data,double lat,double lon){
        if(data==null)return false;
        try{
            double dy=Math.abs(number(data.opt("latitude"),-90,90)-lat);
            double dx=Math.abs(number(data.opt("longitude"),-180,180)-lon);
            return dy<=0.25 && Math.min(dx,360-dx)<=0.25;
        }catch(IOException malformed){return false;}
    }

    Sky read() throws Exception {
        check();
        JSONObject loc=source.get(PLACE);
        check();
        if(!Boolean.TRUE.equals(loc.opt("success")))return null;
        String name=place(loc.opt("city"));
        if(name==null)name=place(loc.opt("region"));
        if(name==null)return null;
        double lat=number(loc.opt("latitude"),-90,90);
        double lon=number(loc.opt("longitude"),-180,180);
        return forecast(name,lat,lon,false);
    }
    private Sky forecast(String name,double lat,double lon,boolean verifyGrid) throws Exception{
        check();
        JSONObject data=source.get(String.format(Locale.ROOT,FORECAST,lat,lon));
        check();
        if(verifyGrid && !nearby(data,lat,lon))return null;
        return parse(name,data,System.currentTimeMillis());
    }
    static Sky parse(String name,JSONObject data,long now) throws Exception{
        JSONObject current=data.getJSONObject("current"),daily=data.getJSONObject("daily");
        int offset=(int)integer(data.opt("utc_offset_seconds"),-43200,50400);
        long at=integer(current.opt("time"),946684800,4102444800L);
        JSONArray times=three(daily,"time"),codes=three(daily,"weather_code"),
            lows=three(daily,"temperature_2m_min"),highs=three(daily,"temperature_2m_max");
        int[] lo=new int[3],hi=new int[3],sky=new int[3];
        for(int i=0;i<3;i++){
            long date=integer(times.get(i),946684800,4102444800L);
            // Daily stamps refer to local midnight. Allow for the one-hour DST change.
            long midnight=Math.floorDiv(at+offset,86400L)*86400L-offset+i*86400L;
            if(Math.abs(date-midnight)>3600L)return null;
            lo[i]=deg(lows.get(i));hi[i]=deg(highs.get(i));sky[i]=code(codes.get(i));
        }
        Sky result=Sky.of(name,at*1000L,offset,deg(current.opt("temperature_2m")),code(current.opt("weather_code")),
            (int)integer(current.opt("is_day"),0,1),lo,hi,sky);
        return result!=null && result.usable(now)?result:null;
    }
}
