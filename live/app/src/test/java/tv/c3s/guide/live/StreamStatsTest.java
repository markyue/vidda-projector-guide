package tv.c3s.guide.live;
import org.junit.Test;
import static org.junit.Assert.*;
public final class StreamStatsTest {
    @Test public void realRateAndCounter(){
        StreamStats stats=new StreamStats();
        stats.add(50000000,0,10000);
        stats.add(1000,-1,3);stats.add(500000,2000,2000);
        assertEquals(40000,stats.rate());
        stats.frames(100,2100,true);
        stats.frames(200,4100,true);assertEquals(50,stats.fps);
        stats.frames(225,4500,false);stats.frames(227,9200,true);
        stats.frames(277,11200,true);assertEquals(25,stats.fps);
        stats.reset();assertEquals(0,stats.rate());
        assertEquals("40.0 Mbps",StreamStats.mega(40000));
        assertEquals("6 声道",StreamStats.audio(6));
        assertEquals("未知",StreamStats.seconds(-1));
    }
}
