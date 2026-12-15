package tv.c3s.guide.live;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public final class TimeAndListTest {
    @Test public void customSources(){
        List<Playlist.Item> list=Playlist.parse("G,#genre#\nA,https://example.org/a\nA,https://example.org/b\nB,https://example.org/c");
        Catalog c=new Catalog(list,Collections.emptySet());
        assertEquals(2,c.all.items.size());assertEquals(2,c.customCount);
        Catalog.Channel a=c.remembered("missing");
        assertEquals(2,a.urls.size());assertEquals(1,c.step(a,-1).index);
        assertEquals(a,c.step(c.step(a,-1),1));
        assertFalse(c.shelves.contains(c.liked));c.toggle(a);assertEquals(1,c.liked.items.size());
        assertTrue(c.stars.contains(a.key));assertFalse(c.stars.contains(c.all.items.get(1).key));
        c.toggle(a);assertFalse(c.shelves.contains(c.liked));
        assertEquals(1,Playlist.parse("#EXTM3U\r#EXTINF:0,Station\rhttps://example.org/a").size());
        assertTrue(Playlist.parse("\n".repeat(1048576)).isEmpty());
        assertTrue(Playlist.parse("A,https://example.org/b\n#EXT-X-STREAM-INF:SIZE=10").isEmpty());
    }
}
