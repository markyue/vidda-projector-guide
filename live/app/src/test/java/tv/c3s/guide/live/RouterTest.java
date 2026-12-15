package tv.c3s.guide.live;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.io.IOException;
import java.net.URI;
public final class RouterTest {
    private static final String A="http://a.example/news",B="https://b.example/news";
    private static final List<String> PAIR=Arrays.asList(A,B);
    @Test public void faultsAndQuality(){
        RouteBook r=new RouteBook();
        r.seen(A,690);r.seen(B,310);
        assertEquals(A,r.order(PAIR,200).get(0));
        r.stalled(A,400);assertEquals(B,r.order(PAIR,1000).get(0));
        assertTrue(r.hadStall(A));assertFalse(r.hadStall(B));
        assertEquals(A,r.order(PAIR,RouteBook.EXPIRE+401).get(0));
        r.failure(A,311000,true);assertEquals(B,r.order(PAIR,311001).get(0));
        r.clear();
        assertFalse(r.hadStall(A));assertEquals(A,r.order(PAIR,312001).get(0));
        assertEquals(PAIR,Arrays.asList(A,B));
    }
    @Test public void providerBackoffAndFreshNetwork(){
        RouteBook r=new RouteBook();
        r.failure(A,100,false);
        List<String> channels=Arrays.asList(A+"2",B+"2");
        assertEquals(A+"2",r.order(channels,110).get(0));
        r.failure(A+"3",200,false);
        assertEquals(B+"2",r.order(channels,220).get(0));
        r.clear();assertEquals(A+"2",r.order(channels,230).get(0));
        r.seen(A,4200);assertEquals(B,r.order(PAIR,260).get(0));
    }
    @Test public void separateShows(){
        List<Playlist.Item> list=Playlist.parse("高清卫视,#genre#\n同名示例,"+A+"\n超高清卫视,#genre#\n同名示例,"+B);
        Catalog c=new Catalog(list,Collections.emptySet());
        assertEquals(2,c.all.items.size());assertFalse(c.all.items.get(0).ultra);
        assertTrue(c.all.items.get(1).ultra);assertEquals("卫视",c.shelves.get(1).label);
        assertEquals("4K 专区",c.shelves.get(2).label);
        assertEquals(Collections.singletonList(A),c.all.items.get(0).urls);
    }
}
