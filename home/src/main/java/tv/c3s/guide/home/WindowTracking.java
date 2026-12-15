package tv.c3s.guide.home;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;

/** Keep Android's active-window reference current during a Tencent launch.
 * Never enumerate windows, ask for additional events or change app filters. */
final class WindowTracking {
    private static final int TRACK=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
    private final AccessibilityService service;
    private volatile boolean changed;
    private volatile int errors;
    WindowTracking(AccessibilityService owner){service=owner;}
    boolean active(){return changed;}
    int failures(){return errors;}
    void set(boolean on){
        if(changed==on)return;
        try{
            AccessibilityServiceInfo info=service.getServiceInfo();
            if(info==null){errors++;return;}
            if(on && (info.flags&TRACK)!=0)return;
            if(on){info.flags|=TRACK;changed=true;}
            else info.flags&=~TRACK;
            service.setServiceInfo(info);
            changed=on;
        }catch(RuntimeException disconnected){errors++;}
    }
}
