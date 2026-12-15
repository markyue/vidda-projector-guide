package tv.c3s.guide.home;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class WatchRoutesTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        routes();
        combinations();
        focus();
        failuresAndNulls();
        immutable();
        toggle();
        identity();
        System.out.println("WatchRoutesTest OK: " + checks + " checks");
    }
    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
    private static List<WatchRoutes.Entry> all() {
        return WatchRoutes.available(e -> true);
    }
    private static void routes() {
        String[][] spec = {
            {"com.jamdeo.tv.vod", "com.ju.main.historycollect.ui.HistoryCollectActivity", "com.ju.main.history.HistoryActivity", null},
            {"com.jamdeo.tv.vod", "com.ju.main.historycollect.ui.HistoryCollectActivity", "com.ju.main.history.CollectActivity", null},
            {"com.jamdeo.tv.vod", "com.jamdeo.tv.vod.newui.CategoryActivity", "com.hisense.action.category", null},
            {"tv.c3s.guide.live", "tv.c3s.guide.live.Main", "android.intent.action.MAIN", "android.intent.category.LAUNCHER"},
            {"tv.c3s.guide.live", "tv.c3s.guide.live.Main", "tv.c3s.guide.live.CHANNELS", null}
        };
        List<WatchRoutes.Entry> list = all();
        check(list.size() == 5, "five routes");
        for (int i = 0; i < 5; i++) {
            WatchRoutes.Entry e = list.get(i);
            check(e.key == i && spec[i][0].equals(e.pkg) && spec[i][1].equals(e.activity)
                && spec[i][2].equals(e.action) && Objects.equals(spec[i][3], e.category), "route " + i);
        }
        WatchRoutes.Entry h = list.get(0), f = list.get(1);
        check(h.pkg.equals(f.pkg) && h.activity.equals(f.activity) && !h.action.equals(f.action), "history/favorites coexist");
    }
    private static void combinations() {
        List<WatchRoutes.Entry> base = all();
        for (int mask = 0; mask < 32; mask++) {
            final int m = mask;
            List<WatchRoutes.Entry> got = WatchRoutes.available(e -> ((m >> e.key) & 1) != 0);
            int next = 0;
            for (int k = 0; k < 5; k++) if (((mask >> k) & 1) != 0) {
                check(next < got.size() && got.get(next) == base.get(k), "combo " + mask);
                next++;
            }
            check(got.size() == next, "combo size " + mask);
        }
    }
    private static void focus() {
        List<WatchRoutes.Entry> base = all();
        List<WatchRoutes.Entry> some = Arrays.asList(base.get(0), base.get(2), base.get(4));
        check(WatchRoutes.focus(some, 2) == 1 && WatchRoutes.focus(some, 4) == 2, "restore by key");
        check(WatchRoutes.focus(some, 3) == 1 && WatchRoutes.focus(some, 1) == 0, "nearest tie left");
        check(WatchRoutes.focus(some, Integer.MIN_VALUE) == 0, "min int no overflow");
        check(WatchRoutes.focus(some, Integer.MAX_VALUE) == 2, "max int no overflow");
        check(WatchRoutes.focus(null, 0) == -1 && WatchRoutes.focus(Collections.emptyList(), 0) == -1, "empty/null list");
        List<WatchRoutes.Entry> nulls = Arrays.asList((WatchRoutes.Entry) null, null);
        check(WatchRoutes.focus(nulls, 0) == -1, "null elements");
    }
    private static void failuresAndNulls() {
        List<WatchRoutes.Entry> base = all();
        WatchRoutes.Probe selective = e -> {
            if (e.key == 2) throw new IllegalStateException("fail");
            return true;
        };
        List<WatchRoutes.Entry> got = WatchRoutes.available(selective);
        check(got.size() == 4 && got.get(0) == base.get(0) && got.get(1) == base.get(1)
            && got.get(2) == base.get(3) && got.get(3) == base.get(4), "single failure isolated");
        WatchRoutes.Probe boom = e -> { throw new RuntimeException("boom"); };
        check(WatchRoutes.available(boom).isEmpty(), "all failures empty");
        check(WatchRoutes.available(null).isEmpty(), "null probe empty");
        check(!WatchRoutes.allowed(null, e -> true) && !WatchRoutes.allowed(base.get(0), null), "null args rejected");
        check(!WatchRoutes.allowed(base.get(0), boom) && !WatchRoutes.allowed(base.get(0), e -> false), "failed/unresolved rejected");
        check(WatchRoutes.allowed(base.get(0), e -> true), "resolved accepted");
    }
    private static void immutable() {
        List<WatchRoutes.Entry> list = all();
        WatchRoutes.Entry e = list.get(0);
        boolean addBlocked = false, setBlocked = false, clearBlocked = false;
        try { list.add(e); } catch (UnsupportedOperationException ex) { addBlocked = true; }
        try { list.set(0, e); } catch (UnsupportedOperationException ex) { setBlocked = true; }
        try { list.clear(); } catch (UnsupportedOperationException ex) { clearBlocked = true; }
        check(addBlocked && setBlocked && clearBlocked, "immutable non-empty result");
        List<WatchRoutes.Entry> none = WatchRoutes.available(x -> false);
        boolean emptyAddBlocked = false;
        try { none.add(e); } catch (UnsupportedOperationException ex) { emptyAddBlocked = true; }
        check(emptyAddBlocked, "immutable empty result");
    }
    private static void toggle() {
        boolean[] on = {true, true, true, true, true};
        WatchRoutes.Probe probe = e -> on[e.key];
        check(WatchRoutes.available(probe).size() == 5, "initially discovered");
        on[1] = false;
        List<WatchRoutes.Entry> off = WatchRoutes.available(probe);
        check(off.size() == 4 && off.get(0).key == 0 && off.get(1).key == 2 && off.get(2).key == 3
            && off.get(3).key == 4, "disabled omitted");
        check(!WatchRoutes.allowed(all().get(1), probe) && WatchRoutes.allowed(all().get(0), probe), "pre-click update");
        on[1] = true;
        List<WatchRoutes.Entry> onAgain = WatchRoutes.available(probe);
        check(onAgain.size() == 5 && onAgain.get(1) == all().get(1) && WatchRoutes.allowed(onAgain.get(1), probe), "re-enabled");
    }
    private static void identity() throws Exception {
        WatchRoutes.Entry real = all().get(0);
        Constructor<WatchRoutes.Entry> c = WatchRoutes.Entry.class.getDeclaredConstructor(
            int.class, String.class, String.class, String.class, String.class);
        c.setAccessible(true);
        WatchRoutes.Entry fake = c.newInstance(0, real.pkg, real.activity, real.action, real.category);
        check(!WatchRoutes.allowed(fake, e -> true), "only original Entry reference accepted");
    }
}
