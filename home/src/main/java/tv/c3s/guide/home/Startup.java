package tv.c3s.guide.home;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

/** On-demand check after the user opens the launcher or the control panel.
 * Never grant an authorization or schedule a background job.
 */
final class Startup {
    private Startup() { }
    static boolean granted(Context c) {
        try {
            if (Settings.Secure.getInt(c.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED,0)!=1) return false;
            String list=Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (list==null) return false;
            ComponentName self=new ComponentName(c,SkipService.class);
            for (String s:list.split(":")) {
                if (self.equals(ComponentName.unflattenFromString(s))) return true;
            }
        } catch (RuntimeException ignored) { }
        return false;
    }
    static boolean refresh(Context c) {
        if (SkipService.running!=null || !granted(c)) return false;
        try {
            PackageManager pm=c.getPackageManager();
            String name=c.getPackageName();
            int state=pm.getApplicationEnabledSetting(name);
            if (state!=PackageManager.COMPONENT_ENABLED_STATE_DEFAULT &&
                state!=PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return false;
            if (!pm.getApplicationInfo(name,0).enabled) return false;
            // Ask Android to re-evaluate an already authorized but unbound service.
            // Both states mean enabled for this APK. Never revive a disabled package.
            int next=state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT?
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
            if(!granted(c) || SkipService.running!=null) return false;
            pm.setApplicationEnabledSetting(name,next,PackageManager.DONT_KILL_APP);
            return true;
        } catch (RuntimeException | PackageManager.NameNotFoundException ignored) {
            return false;
        }
    }
}
