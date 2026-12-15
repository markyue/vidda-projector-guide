package tv.c3s.guide.live;
import java.util.*;
public final class PlaylistTest {
    static void eq(Object a, Object b, String m) { if (!Objects.equals(a, b)) throw new AssertionError(m); }
    static void none(String in, String m) { eq(Playlist.parse(in).size(), 0, m); }
    static void bad(String u, String m) { none("#EXTINF:-1,N\n" + u + "\n", m); }
    static List<Playlist.Item> p(String s) { return Playlist.parse(s); }
    static void one(String in, String g, String n, String u, String m) {
        List<Playlist.Item> r = p(in); eq(r.size(), 1, m);
        Playlist.Item x = r.get(0); eq(x.group, g, m); eq(x.name, n, m); eq(x.url, u, m);
    }
    @org.junit.Test public void checkCases(){ main(new String[0]); }
    public static void main(String[] args) {
        String u = "https://example.org/a.m3u8?x=1,2";
        one("#EXTM3U\r\n#EXTINF:-1 group-title=\"G\",C\r\nhttp://example.org/live\r\n", "G", "C", "http://example.org/live", "T01");
        one("\uFEFF#EXTM3U\r\n#EXTINF:-1 group-title=\"电影\",频道\r\n" + u + "\r\n", "电影", "频道", u, "T02");
        one("#EXTM3U\n#EXTGRP:体育\n#EXTINF:-1,A\nhttps://example.org/a\n", "体育", "A", "https://example.org/a", "T03");
        one("#EXTM3U\n#EXTINF:-1 group-title=\"A,B\" tvg-name=\"X,Y\",Name, One\nhttps://example.org/a.m3u8?x=1,2\n", "A,B", "Name, One", u, "T04");
        one("#EXTM3U\n#EXTINF:-1 tvg-name=\"TV,1\",\nhttps://example.org/fallback\n", "导入", "TV,1", "https://example.org/fallback", "T05");
        one("#EXTM3U\n#EXTINF:-1,C\n#EXTGRP:覆盖\nhttps://example.org/e\n", "覆盖", "C", "https://example.org/e", "T06");
        one("影视,#genre#\n频道," + u + "\n", "影视", "频道", u, "T07");
        one(",#genre#\nName,http://example.org/path\n", "导入", "Name", "http://example.org/path", "T08");
        String s = "https://example.org/X/File.M3U8?Sig=AbC%2Fd,+9";
        one("#EXTM3U\n#EXTINF:-1 group-title=\"G\",N\n" + s + "\n", "G", "N", s, "T09");
        List<Playlist.Item> r = p("#EXTM3U\n#EXTINF:-1,A\nhttps://example.org/1\n#EXTINF:-1,A\nhttps://example.org/2\n");
        eq(r.size(), 2, "T10"); eq(r.get(0).url, "https://example.org/1", "T10"); eq(r.get(1).url, "https://example.org/2", "T10");
        r = p("#EXTM3U\n#EXTINF:-1 group-title=\"A\",N\nhttps://example.org/s\n#EXTINF:-1 group-title=\"B\",N\nhttps://example.org/s\n");
        eq(r.size(), 2, "T11"); eq(r.get(1).group, "B", "T11"); eq(r.get(0).group, "A", "T11");
        String e = "😀";
        one("#EXTM3U\n#EXTINF:-1 group-title=\"" + e.repeat(30) + "\"," + e.repeat(60) + "\nhttps://example.org/e\n", e.repeat(24), e.repeat(48), "https://example.org/e", "T12");
        StringBuilder sb = new StringBuilder("#EXTM3U\n"); for (int i = 0; i < 505; i++) sb.append("#EXTINF:-1,N").append(i).append("\nhttps://example.org/").append(i).append("\n");
        eq(p(sb.toString()).size(), 500, "T13");
        none("x".repeat(Playlist.MAX_INPUT + 1), "T14");
        r = p("#EXTM3U\n#EXTINF:-1,A\nhttp://example.org:8080/x\n#EXTINF:-1,B\nhttps://example.org\n");
        eq(r.size(), 2, "T15"); eq(r.get(0).url, "http://example.org:8080/x", "T15"); eq(r.get(1).url, "https://example.org", "T15");
        one("#EXTM3U\n#EXTINF:-1,N\n#EXTVLCOPT:http-user-agent=x\n# note #EXT-X- harmless\n\nhttps://example.org/v\n", "导入", "N", "https://example.org/v", "T16");
        bad("https://user:pass@example.org/a", "T17");
        bad("https://example.org/a#frag", "T18");
        bad("https://example.org/a|X-Test:1", "T19");
        bad("ftp://example.org/a", "T20"); bad("javascript:alert(1)", "T20"); bad("data:text/plain,x", "T20");
        bad("http:///a", "T21"); bad("https://:443/a", "T21");
        bad("https://example.org:0/a", "T22"); bad("https://example.org:65536/a", "T22"); bad("https://example.org:abc/a", "T22"); bad("https://example.org:/a", "T22"); bad("https://example.org:999999/a", "T22");
        bad("https://example.org/a\tb", "T23"); bad("https://example.org/a\u0001b", "T23");
        none("#EXTINF:-1 group-title=\"G\",\nhttps://example.org/a\n", "T24"); none(",https://example.org/a\n", "T24");
        none("Bad\u0001Name,https://example.org/a\n", "T25"); none("#EXTINF:-1,Bad\u0001Name\nhttps://example.org/a\n", "T25");
        bad("https://example.org/" + "a".repeat(3000), "T26");
        none("#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nhttps://example.org/seg.ts\n", "T27");
        none("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nhttps://example.org/v.m3u8\n", "T27");
        none("#EXTM3U\n#EXTINF:10,\nhttps://example.org/seg.ts\n", "T28");
        none("https://example.org/bare\n", "T29");
        eq(p(null).size(), 0, "T30"); eq(p("").size(), 0, "T30");
        one("#EXTINF:-1 group-title=\"\",N\nhttps://example.org/g\n", "导入", "N", "https://example.org/g", "T31");
        r = p("A,#genre#\nN1,https://example.org/1\nB,#genre#\nN2,https://example.org/2\n");
        eq(r.size(), 2, "T32"); eq(r.get(0).group, "A", "T32"); eq(r.get(1).group, "B", "T32");
        bad("https://example.org/a b", "T33"); bad("https://example.org/a\"b", "T33"); bad("https://example.org/a<b", "T33");
        r = p("#EXTM3U\n#EXTINF:-1,A\nhttps://example.org/s\n#EXTINF:-1,B\nhttps://example.org/s\n"); eq(r.size(), 2, "T34");
    }
}
