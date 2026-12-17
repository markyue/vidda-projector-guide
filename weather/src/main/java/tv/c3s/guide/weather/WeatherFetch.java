package tv.c3s.guide.weather;

import tv.c3s.guide.forecast.Sky;
import android.os.SystemClock;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
    // 彩云天气 H5 页面使用的同源代理：先取页面 Cookie，再 POST {url} 让其填入内部 token。
    // 非官方稳定接口；失败时回退到下面的公开预报源。
    private static final String CAIYUN_PAGE="https://h5.caiyunapp.com/";
    private static final String CAIYUN_PROXY="https://h5.caiyunapp.com/api/";
    private static final int CAIYUN_LIMIT=65536;
    private static final String UA="Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";
    interface Source { JSONObject get(String url) throws Exception; }
    private final Source source;
    // Both lookups share one time budget. Never keep a timer thread alive while idle.
    static final int BUDGET_MS=10000;
    private final long deadline=SystemClock.elapsedRealtime()+BUDGET_MS;
    private final AtomicReference<HttpsURLConnection> wire=new AtomicReference<>();
    private volatile boolean stopped;
    private final boolean caiyun;
    WeatherFetch(){source=this::get;caiyun=true;}
    WeatherFetch(boolean caiyun){source=this::get;this.caiyun=caiyun;}
    WeatherFetch(Source fake){source=fake;caiyun=false;}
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
            c.setRequestProperty("User-Agent","C3S-Weather/1.1.0");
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
        if(caiyun){
            try{
                JSONObject cy=caiyun(lat,lon);
                if(cy!=null){
                    Sky s=parseCaiyun(name,cy,lat,lon,verifyGrid,System.currentTimeMillis());
                    if(s!=null)return s;
                }
            }catch(Exception unavailable){check();}
            check();
        }
        JSONObject data=source.get(String.format(Locale.ROOT,FORECAST,lat,lon));
        check();
        if(verifyGrid && !nearby(data,lat,lon))return null;
        return parse(name,data,System.currentTimeMillis());
    }

    // 彩云 H5 的 /api/ 代理：页面 Cookie 里的 ticket 是必需的；<t2.5> 由服务端替换。
    private JSONObject caiyun(double lat,double lon) throws Exception{
        HttpsURLConnection page=(HttpsURLConnection)new URL(CAIYUN_PAGE).openConnection();
        page.setConnectTimeout(3200);page.setReadTimeout(3700);
        page.setUseCaches(false);page.setInstanceFollowRedirects(false);
        page.setRequestProperty("User-Agent",UA);
        page.setRequestProperty("Accept","text/html,application/xhtml+xml");
        String cookie=null;
        try{
            if(page.getResponseCode()!=200)return null;
            for(Map.Entry<String,List<String>> e:page.getHeaderFields().entrySet()){
                if(e.getKey()==null || !"set-cookie".equalsIgnoreCase(e.getKey()))continue;
                for(String v:e.getValue()){
                    int semi=v.indexOf(';');
                    String one=semi>=0?v.substring(0,semi):v;
                    if(one.startsWith("ticket="))cookie=cookie==null?one:cookie+"; "+one;
                }
            }
        }finally{try{page.disconnect();}catch(RuntimeException ignored){}}
        if(cookie==null)return null;
        check();
        JSONObject query=new JSONObject();
        query.put("url",String.format(Locale.ROOT,
            "https://api.caiyunapp.com/v2.5/<t2.5>/%.4f,%.4f/weather?dailysteps=3&hourlysteps=24&alert=false",lon,lat));
        HttpsURLConnection c=(HttpsURLConnection)new URL(CAIYUN_PROXY).openConnection();
        c.setConnectTimeout(3200);c.setReadTimeout(3700);
        c.setUseCaches(false);c.setInstanceFollowRedirects(false);
        c.setDoOutput(true);c.setRequestMethod("POST");
        c.setRequestProperty("User-Agent",UA);
        c.setRequestProperty("Content-Type","application/json");
        c.setRequestProperty("Cookie",cookie);
        c.setRequestProperty("Origin","https://h5.caiyunapp.com");
        c.setRequestProperty("Referer","https://h5.caiyunapp.com/");
        try{
            try(OutputStream os=c.getOutputStream()){os.write(query.toString().getBytes(StandardCharsets.UTF_8));}
            check();
            if(c.getResponseCode()!=200 || c.getContentLengthLong()>CAIYUN_LIMIT)return null;
            check();
            ByteArrayOutputStream data=new ByteArrayOutputStream(4096);
            byte[] buf=new byte[2048];
            try(InputStream in=c.getInputStream()){
                while(true){
                    check();
                    int n=in.read(buf);
                    if(n<0)break;
                    if(n==0||data.size()+n>CAIYUN_LIMIT)return null;
                    data.write(buf,0,n);
                }
            }
            check();
            return new JSONObject(new String(data.toByteArray(),StandardCharsets.UTF_8));
        }finally{try{c.disconnect();}catch(RuntimeException ignored){}}
    }

    static int caiyunCode(String s){
        if(s==null)return -1;
        switch(s.toUpperCase(Locale.ROOT)){
            case "CLEAR_DAY":case "CLEAR_NIGHT":return 0;
            case "PARTLY_CLOUDY_DAY":case "PARTLY_CLOUDY_NIGHT":return 1;
            case "CLOUDY":case "LIGHT_HAZE":case "MODERATE_HAZE":case "HEAVY_HAZE":case "DUST":case "SAND":case "WIND":return 2;
            case "FOG":return 45;
            case "LIGHT_RAIN":return 61;
            case "MODERATE_RAIN":return 63;
            case "HEAVY_RAIN":return 65;
            case "STORM_RAIN":return 82;
            case "LIGHT_SNOW":return 71;
            case "MODERATE_SNOW":return 73;
            case "HEAVY_SNOW":case "STORM_SNOW":return 75;
            default:return -1;
        }
    }

    static Sky parseCaiyun(String name,JSONObject data,double lat,double lon,boolean verify,long now) throws Exception{
        JSONObject r=data.getJSONObject("result"),rt=r.getJSONObject("realtime");
        JSONArray loc=data.optJSONArray("location");
        if(verify){
            if(loc==null||loc.length()<2)return null;
            if(Math.abs(number(loc.opt(0),-90,90)-lat)>0.25||Math.abs(number(loc.opt(1),-180,180)-lon)>0.25)return null;
        }
        String skycon=rt.optString("skycon","");
        int code=caiyunCode(skycon);
        if(code<0)return null;
        int t=deg(rt.opt("temperature"));
        int daylight=skycon.endsWith("NIGHT")?0:1;
        int offset=(int)integer(data.opt("tzshift"),-43200,50400);
        JSONArray temp=r.getJSONObject("daily").getJSONArray("temperature"),sky=r.getJSONObject("daily").getJSONArray("skycon");
        if(temp.length()!=3||sky.length()!=3)return null;
        int[] lo=new int[3],hi=new int[3],fc=new int[3];
        for(int i=0;i<3;i++){
            JSONObject d=temp.getJSONObject(i);
            lo[i]=deg(d.opt("min"));hi[i]=deg(d.opt("max"));
            int c=caiyunCode(sky.getJSONObject(i).optString("value",""));
            if(c<0||lo[i]>hi[i])return null;
            fc[i]=c;
        }
        return Sky.of(name,now,offset,t,code,daylight,lo,hi,fc);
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
