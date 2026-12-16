package tv.c3s.guide.home;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class WatchRoutes {
    static final class Entry {
        final int key;
        final String pkg, activity, action, category;
        private Entry(int key, String pkg, String activity, String action, String category) {
            this.key = key; this.pkg = pkg; this.activity = activity; this.action = action; this.category = category;
        }
    }

    interface Probe { boolean resolves(Entry e); }

    private static final Entry[] TABLE = {
        new Entry(0, "com.jamdeo.tv.vod", "com.ju.main.historycollect.ui.HistoryCollectActivity", "com.ju.main.history.HistoryActivity", null),
        new Entry(1, "com.jamdeo.tv.vod", "com.ju.main.historycollect.ui.HistoryCollectActivity", "com.ju.main.history.CollectActivity", null),
        new Entry(2, "com.jamdeo.tv.vod", "com.jamdeo.tv.vod.newui.CategoryActivity", "com.hisense.action.category", null),
        new Entry(3, "tv.c3s.guide.live", "tv.c3s.guide.live.Main", "android.intent.action.MAIN", "android.intent.category.LAUNCHER"),
        new Entry(4, "tv.c3s.guide.live", "tv.c3s.guide.live.Main", "tv.c3s.guide.live.CHANNELS", null)
    };

    static Entry byKey(int key) {
        for (Entry t : TABLE) if (t.key == key) return t;
        return null;
    }

    static List<Entry> available(Probe probe) {
        if (probe == null) return Collections.emptyList();
        List<Entry> out = new ArrayList<>();
        for (Entry e : TABLE) {
            try { if (probe.resolves(e)) out.add(e); } catch (RuntimeException ignored) { }
        }
        return Collections.unmodifiableList(out);
    }

    static boolean allowed(Entry e, Probe probe) {
        if (e == null || probe == null) return false;
        boolean known = false;
        for (Entry t : TABLE) if (t == e) { known = true; break; }
        if (!known) return false;
        try { return probe.resolves(e); } catch (RuntimeException ex) { return false; }
    }

    static int focus(List<Entry> entries, int preferredKey) {
        if (entries == null) return -1;
        int best = -1; long bestDist = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e == null) continue;
            long d = Math.abs((long) e.key - preferredKey);
            if (best < 0 || d < bestDist) { best = i; bestDist = d; }
        }
        return best;
    }
}
