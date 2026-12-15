package tv.c3s.guide.live;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.junit.Test;
import static org.junit.Assert.*;

public class SubscriptionTest {
    private static final String LINK="https://feeds.invalid/member";
    private static final byte[] BODY="Test,https://source.invalid/live\n".getBytes(StandardCharsets.UTF_8);
    private static final class Fake extends HttpsURLConnection {
        final int code;
        final int length;
        boolean released,read;
        Fake(URL url,int code,int length){super(url);this.code=code;this.length=length;}
        public void connect(){}
        public boolean usingProxy(){return false;}
        public void disconnect(){released=true;}
        public int getResponseCode(){return code;}
        public long getContentLengthLong(){return length;}
        public InputStream getInputStream(){read=true;return new ByteArrayInputStream(BODY);}
        public String getCipherSuite(){return "";}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
    }
    @Test public void onlyExplicitSecureFeed(){
        assertTrue(Subscription.accepted(LINK));
        assertFalse(Subscription.accepted("http://feeds.invalid/user"));
        assertFalse(Subscription.accepted("https://id:secret@feeds.invalid/"));
        assertFalse(Subscription.accepted("file:///list.m3u"));
        assertThrows(IOException.class,()->Subscription.offer(Subscription.MARK+"\n"+LINK+"\n"+LINK));
        assertThrows(IOException.class,()->Subscription.offer(Subscription.MARK+"\nhttp://example.invalid/"));
    }
    @Test public void noRedirectOrOversizedOrTruncatedReplacement()throws Exception{
        for(int code:new int[]{301,302,307,401,403,404,429,500}){
            Fake fake=new Fake(new URL(LINK),code,BODY.length);
            assertThrows(IOException.class,()->new Subscription(url->fake).download(LINK));
            assertFalse(fake.getInstanceFollowRedirects());assertFalse(fake.read);assertTrue(fake.released);
        }
        for(int len:new int[]{StationStore.LIMIT+1,BODY.length+1,BODY.length-1}){
            Fake fake=new Fake(new URL(LINK),200,len);
            assertThrows(IOException.class,()->new Subscription(url->fake).download(LINK));
            assertTrue(fake.released);
        }
        Fake ok=new Fake(new URL(LINK),200,-1);
        assertArrayEquals(BODY,new Subscription(url->ok).download(LINK));
        assertTrue(ok.released);assertFalse(ok.getUseCaches());assertFalse(ok.getInstanceFollowRedirects());
    }
    @Test public void cancellationAndCooldown()throws Exception{
        Subscription request=new Subscription(url->{throw new AssertionError("Unexpected network call");});
        request.cancel();
        assertThrows(InterruptedIOException.class,()->request.download(LINK));
        long day=Subscription.DAY, wait=Subscription.BACKOFF;
        assertFalse(Subscription.due(day,0,0));
        assertFalse(Subscription.due(2*day-1,day,0));
        assertTrue(Subscription.due(2*day,day,0));
        assertFalse(Subscription.due(2*day,day,2*day-1));
        assertTrue(Subscription.due(2*day+wait,day,2*day));
    }
}
