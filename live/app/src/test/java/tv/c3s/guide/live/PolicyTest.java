package tv.c3s.guide.live;
import org.junit.Test;
import static org.junit.Assert.*;
public final class PolicyTest {
    @Test public void staleWindows(){
        WindowTracker w=new WindowTracker();
        assertEquals(WindowTracker.KEEP,w.exhausted(300000,0));
        assertEquals(WindowTracker.ENDED,w.accept(9,3,8000,true,8000));
        w.reset();
        assertEquals(WindowTracker.KEEP,w.accept(11,3,8000,false,200));
        assertEquals(WindowTracker.KEEP,w.exhausted(12000,100));
        assertEquals(WindowTracker.KEEP,w.exhausted(22000,1500));
        assertEquals(WindowTracker.FROZEN,w.exhausted(23100,0));
        w.accept(12,3,8000,false,23200);
        assertEquals(1,w.updates);
        assertEquals(WindowTracker.KEEP,w.exhausted(24000,400));
        w.reset();assertEquals(0,w.updates);
    }
    @Test public void recover(){
        assertEquals(-1,TunePolicy.next(1,0,1,true));
        assertEquals(0,TunePolicy.next(1,0,1,false));
        assertEquals(-1,TunePolicy.next(1,0,2,false));
        assertEquals(1,TunePolicy.next(2,0,1,true));
        assertEquals(0,TunePolicy.next(2,1,1,true));
        assertEquals(0,TunePolicy.next(3,1,2,false));
        assertEquals(-1,TunePolicy.next(3,0,3,false));
        assertEquals(-1,TunePolicy.next(6,0,4,false));
        assertTrue(TunePolicy.delay(2,1)<TunePolicy.delay(1,1));
        assertTrue(TunePolicy.ZAP_MS < 180);
    }
}
