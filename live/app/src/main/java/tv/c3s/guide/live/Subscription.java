package tv.c3s.guide.live;

import java.io.*;
import java.net.URL;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Optional user-managed playlist. No built-in URL, index, redirect, probe, alarm or boot task. */
final class Subscription {
    static final String MARK="#C3S-SUBSCRIPTION";
    static final long DAY=86400000L, BACKOFF=1800000L;
    interface Open { HttpsURLConnection connect(URL url) throws IOException; }
    private final Open open;
    private volatile boolean cancelled;
    private volatile HttpsURLConnection active;

    Subscription(){this(url->(HttpsURLConnection)url.openConnection());}
    Subscription(Open open){this.open=open;}

    static boolean accepted(String url){
        return url!=null && url.startsWith("https://") && Playlist.validUrl(url);
    }
    static boolean due(long time,long success,long failure){
        return success>0 && time>=success && time-success>=DAY &&
                (failure<=0 || time<failure || time-failure>=BACKOFF);
    }
    // A marked file is an offer, never an instruction to connect.
    static String offer(String text)throws IOException{
        String raw=text.startsWith("\ufeff")?text.substring(1):text;
        if(!raw.startsWith(MARK))return null;
        if(raw.length()>2200)throw new IOException();
        String[] lines=raw.trim().split("\\r?\\n");
        if(lines.length!=2 || !MARK.equals(lines[0]) || !accepted(lines[1].trim()))throw new IOException();
        return lines[1].trim();
    }
    void cancel(){
        cancelled=true;
        HttpsURLConnection c=active;
        if(c!=null)new Thread(()->close(c),"list-close").start();
    }
    private static void close(HttpsURLConnection c){
        try{c.disconnect();}catch(RuntimeException ignored){}
    }
    private void check(long start)throws IOException{
        if(cancelled || Thread.currentThread().isInterrupted() ||
                System.nanoTime()-start>TimeUnit.SECONDS.toNanos(10))throw new InterruptedIOException();
    }
    byte[] download(String address)throws IOException{
        if(!accepted(address))throw new IOException();
        long start=System.nanoTime();check(start);
        HttpsURLConnection c=open.connect(new URL(address));
        active=c;
        try{
            c.setConnectTimeout(3500);c.setReadTimeout(3000);
            c.setUseCaches(false);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept-Encoding","identity");
            check(start);
            if(c.getResponseCode()!=200 || c.getContentLengthLong()>StationStore.LIMIT)throw new IOException();
            check(start);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] chunk=new byte[8192];int count;
                while((count=in.read(chunk))!=-1){
                    check(start);
                    if(count<=0 || out.size()+count>StationStore.LIMIT)throw new IOException();
                    out.write(chunk,0,count);
                }
                check(start);
                long expected=c.getContentLengthLong();
                if(out.size()==0 || (expected>=0 && out.size()!=expected))throw new IOException();
                return out.toByteArray();
            }
        }finally{active=null;close(c);}
    }
}
