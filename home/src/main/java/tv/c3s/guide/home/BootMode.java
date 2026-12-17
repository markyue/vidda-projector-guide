package tv.c3s.guide.home;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;

/**
 * 开机进入：轻桌面 / 看电视直播。
 *
 * The choice lives in the home_settings SharedPreferences file (key boot_mode,
 * values "home" and "live"). Booting straight into 轻直播 is a one-shot route:
 * once Home has started live for the current boot it records that boot's
 * BOOT_COUNT so Back / Home from live stays on 轻桌面 instead of bouncing
 * straight back into live.
 */
final class BootMode {
    static final String FILE = "home_settings";
    static final String KEY = "boot_mode";
    static final String HOME = "home", LIVE = "live";
    static final String LIVE_PACKAGE = "tv.c3s.guide.live";
    private static final String ROUTED_BOOT = "routed_boot_count";
    // Only used when Settings.Global.BOOT_COUNT is unreadable: once per process.
    private static boolean routedProcess;

    private BootMode() { }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static String get(Context c) {
        String value = prefs(c).getString(KEY, HOME);
        return LIVE.equals(value) ? LIVE : HOME;
    }

    static boolean bootsLive(Context c) {
        return LIVE.equals(get(c));
    }

    static void set(Context c, String mode) {
        prefs(c).edit().putString(KEY, LIVE.equals(mode) ? LIVE : HOME).apply();
    }

    /**
     * True at most once per boot while boot_mode is "live". The BOOT_COUNT
     * marker is persisted, so a later Home instance in the same boot (for
     * example after live was closed or the process was recreated) does not
     * redirect again; the next reboot increments BOOT_COUNT and routes once.
     */
    static boolean consumeBootLive(Context c) {
        if (!bootsLive(c)) return false;
        int boot = bootCount(c);
        if (boot >= 0) {
            SharedPreferences p = prefs(c);
            if (p.getInt(ROUTED_BOOT, Integer.MIN_VALUE) == boot) return false;
            p.edit().putInt(ROUTED_BOOT, boot).commit();
            return true;
        }
        if (routedProcess) return false;
        routedProcess = true;
        return true;
    }

    static int bootCount(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        } catch (RuntimeException ignored) {
            return -1;
        }
    }

    /** The installed launcher entry, or the explicit component if it moved. */
    static Intent liveIntent(Context c) {
        try {
            c.getPackageManager().getPackageInfo(LIVE_PACKAGE, 0);
        } catch (PackageManager.NameNotFoundException missing) {
            return null;
        } catch (RuntimeException ignored) { }
        try {
            Intent launch = c.getPackageManager().getLaunchIntentForPackage(LIVE_PACKAGE);
            if (launch != null && launch.getComponent() != null
                    && LIVE_PACKAGE.equals(launch.getComponent().getPackageName())) return launch;
        } catch (RuntimeException ignored) { }
        Intent explicit = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(new ComponentName(LIVE_PACKAGE, LIVE_PACKAGE + ".Main"));
        try {
            if (explicit.resolveActivity(c.getPackageManager()) != null) return explicit;
        } catch (RuntimeException ignored) { }
        return null;
    }
}
