package tv.c3s.guide.home;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 轻量功能开关，全部存在 home_settings（与开机进入共用文件），默认值见下。
 *  - show_search_box   ：桌面视觉中央的搜索快捷条（默认开）
 *  - search_hot_words  ：搜索页空状态热搜推荐（默认开）
 *  - search_shortcut   ：遥控器搜索/收藏(爱心)/助手键直接呼出搜索（默认开）
 *  - 电视直播优先       ：沿用 BootMode 的 boot_mode=live（开机进直播）并让首屏焦点优先落在「看电视」
 */
final class FeatureToggles {
    static final String FILE = BootMode.FILE;
    static final String KEY_SEARCH_BOX = "show_search_box";
    static final String KEY_HOT_WORDS = "search_hot_words";
    static final String KEY_SEARCH_SHORTCUT = "search_shortcut";
    static final String KEY_CLOCK_WEATHER = "show_clock_weather";

    private FeatureToggles() { }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean searchBox(Context c) {
        return prefs(c).getBoolean(KEY_SEARCH_BOX, true);
    }

    static boolean hotWords(Context c) {
        return prefs(c).getBoolean(KEY_HOT_WORDS, true);
    }

    static boolean searchShortcut(Context c) {
        return prefs(c).getBoolean(KEY_SEARCH_SHORTCUT, true);
    }

    static boolean clockWeather(Context c) {
        return prefs(c).getBoolean(KEY_CLOCK_WEATHER, true);
    }

    static void set(Context c, String key, boolean value) {
        prefs(c).edit().putBoolean(key, value).apply();
    }

    static boolean liveFirst(Context c) {
        return BootMode.bootsLive(c);
    }

    static void setLiveFirst(Context c, boolean on) {
        BootMode.set(c, on ? BootMode.LIVE : BootMode.HOME);
    }
}
