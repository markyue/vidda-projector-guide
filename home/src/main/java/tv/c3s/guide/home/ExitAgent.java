package tv.c3s.guide.home;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/** Optional and independent of the startup ad rules. No key injection or screen capture. */
final class ExitAgent {
    static final String OPT="confirm_app_exit_v1", COUNT="exit_clicks";
    private static final int FILTER=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
    private final SkipService owner;
    private final ExitGate gate=new ExitGate();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Handler worker;
    private volatile boolean want,installed;
    private volatile int probes,accepted,errors,backs,lookups,pairs,busy,clickMiss,changes,sheets;
    ExitAgent(SkipService service,Looper lane){owner=service;worker=new Handler(lane);}
    private static long now(){return SystemClock.uptimeMillis();}
    String stats(){
        return " exitOpt="+owner.exitEnabled()+" exitFilter="+installed+" exitChecks="+probes+
            " exitAccepted="+accepted+" exitErrors="+errors+" backs="+backs+" reads="+lookups+
            " pairs="+pairs+" cold="+busy+" refused="+clickMiss+" transitions="+changes+" sheets="+sheets;
    }
    private long ignoreBefore;
    private final Runnable expire=gate::release;
    void stop(){ignoreBefore=now();main.removeCallbacks(expire);gate.clear();filter(false);}
    void launch(String pkg){
        if(!owner.exitEnabled()){stop();return;}
        ignoreBefore=now();main.removeCallbacks(expire);gate.launch(pkg,ignoreBefore);filter(false);
    }
    private void filter(boolean on){
        if(want==on && on==installed)return;
        want=on;
        worker.removeCallbacks(sync);
        worker.post(sync);
    }
    // Runs on the same serial lane as WindowTracking. Preserve its flags and event mask.
    private final Runnable sync=new Runnable(){
        @Override public void run(){
            boolean on=want && owner.exitEnabled();
            if(installed==on)return;
            try{
                AccessibilityServiceInfo s=owner.getServiceInfo();
                if(s==null || (on && (s.getCapabilities() & AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS)==0)){
                    errors++;return;
                }
                if(on)s.flags|=FILTER;else s.flags&=~FILTER;
                owner.setServiceInfo(s);
                installed=on;
            }catch(RuntimeException unavailable){errors++;}
        }
    };
    boolean observe(String pkg,String cls,boolean changed,int window,long eventTime){
        if(!owner.exitEnabled()){
            if(want||gate.listening())stop();
            return false;
        }
        if(eventTime<ignoreBefore || (!changed && !gate.waiting()))return false;
        if(changed){changes++;if(GuardRule.sheet(pkg,cls))sheets++;}
        boolean reserved=gate.event(pkg,cls,changed,window,eventTime,now());
        filter(gate.listening());
        if(reserved)schedule();
        return reserved;
    }
    // Only BACK timing is considered. Any other input cancels a pending choice.
    // No key is consumed, stored on disk or sent anywhere.
    boolean key(KeyEvent e){
        if(!want||!installed || !owner.exitEnabled())return false;
        if(e.getKeyCode()!=KeyEvent.KEYCODE_BACK){gate.release();return false;}
        boolean clean=!e.isCanceled() && !e.isLongPress() && e.getRepeatCount()==0 && e.hasNoModifiers() &&
            (e.getFlags()&(KeyEvent.FLAG_FALLBACK|KeyEvent.FLAG_VIRTUAL_HARD_KEY|KeyEvent.FLAG_SOFT_KEYBOARD))==0;
        if(e.getAction()==KeyEvent.ACTION_DOWN){
            boolean back=gate.press(e.getDownTime(),e.getEventTime(),now(),e.getDeviceId(),clean);
            main.removeCallbacks(expire);
            if(back){backs++;main.postDelayed(expire,ExitGate.HOLD+ExitGate.FRESH+ExitGate.SHEET_LIMIT);}
            return back;
        }
        if(e.getAction()==KeyEvent.ACTION_UP){
            gate.lift(e.getDownTime(),e.getEventTime(),now(),e.getDeviceId(),clean);
            schedule();
        }else gate.release();
        return false;
    }
    private void schedule(){
        ExitGate.Request q=gate.issue(now());
        if(q!=null){
            if(GuardRule.kind(q.pkg)>0)worker.postDelayed(new NamedProbe(q),90);
            else worker.postDelayed(new Probe(q),55);
        }
    }
    private boolean live(ExitGate.Request q){
        return want && installed && owner.exitEnabled() && gate.valid(q,now());
    }
    private final class NamedProbe implements Runnable {
        final ExitGate.Request q;
        ExitPanel.Match prior;
        int attempts;
        long first;
        NamedProbe(ExitGate.Request target){q=target;}
        private ExitPanel.Match read(){
            long end=Math.min(now()+525,q.until);
            AccessibilityNodeInfo root=owner.getRootInActiveWindow(0);
            if(!live(q) || root==null || now()>=end){busy++;return null;}
            if(!q.pkg.contentEquals(String.valueOf(root.getPackageName())))return null;
            int win=root.getWindowId();
            // Bind both reads and the final action to the exact new sheet window.
            if(!q.named || !q.dialog || win!=q.window)return null;
            lookups++;
            AccessibilityNodeInfo b=GuardView.find(root,q.pkg,win,GuardRule.kind(q.pkg),end);
            if(b==null || !live(q) || now()>=end)return null;
            android.graphics.Rect bounds=new android.graphics.Rect();
            b.getBoundsInScreen(bounds);
            DisplayMetrics size=owner.getResources().getDisplayMetrics();
            if(bounds.left<0 || bounds.top<0 || bounds.right>size.widthPixels ||
               bounds.bottom>size.heightPixels || bounds.width()>size.widthPixels/2 ||
               bounds.height()>size.heightPixels/4)return null;
            pairs++;
            return new ExitPanel.Match(b,win,0,bounds);
        }
        @Override public void run(){
            boolean again=false;
            try{
                if(!live(q))return;
                attempts++;probes++;
                ExitPanel.Match hit=read();
                if(!live(q))return;
                if(hit!=null && prior!=null && now()-first>=55 && now()-first<550 && prior.agrees(hit)){
                    AccessibilityNodeInfo current=owner.getRootInActiveWindow(0);
                    if(!live(q) || current==null || current.getWindowId()!=hit.fingerprint ||
                       !q.pkg.contentEquals(String.valueOf(current.getPackageName())) ||
                       !current.isVisibleToUser() || now()-first>=600)return;
                    if(live(q) && hit.button.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                        accepted++;owner.recordExit();reap(q.pkg);
                    }else clickMiss++;
                    return;
                }
                prior=hit;first=now();
                int delay=hit!=null?70:attempts<=2?126:195;
                if(attempts<5 && now()+delay<q.until && live(q))
                    again=worker.postDelayed(this,delay);
            }catch(RuntimeException unavailable){errors++;}
            finally{if(!again){prior=null;main.post(()->gate.finish(q));}}
        }
    }
    /** 自动点掉退出后延迟清理该 App 的后台进程。 */
    private void reap(final String pkg){
        main.postDelayed(()->{
            try{
                if(pkg==null || pkg.isEmpty() || pkg.equals(String.valueOf(owner.getPackageName())))return;
                android.app.ActivityManager am=(android.app.ActivityManager)owner.getSystemService(android.content.Context.ACTIVITY_SERVICE);
                if(am!=null)am.killBackgroundProcesses(pkg);
            }catch(RuntimeException ignored){}
        },550);
    }
    private final class Probe implements Runnable {
        final ExitGate.Request request;
        int attempts;
        ExitPanel.Match prior;
        long priorAt;
        Probe(ExitGate.Request match){request=match;}
        @Override public void run(){
            boolean again=false;
            try{
                if(!live(request))return;
                long t=now(),until=Math.min(t+225,request.until);
                attempts++;probes++;
                AccessibilityNodeInfo root=owner.getRootInActiveWindow(0);
                if(!live(request) || now()>until || root==null || root.getWindowId()!=request.window ||
                    !request.pkg.contentEquals(String.valueOf(root.getPackageName())))return;
                DisplayMetrics size=owner.getResources().getDisplayMetrics();
                ExitPanel.Match hit=ExitPanel.find(root,request,until,size.widthPixels,size.heightPixels);
                if(!live(request) || now()>until)return;
                if(hit!=null && prior!=null && now()-priorAt>=55 && now()-priorAt<=460 && prior.agrees(hit)){
                    // Do not use a global OK/BACK action. A stale source cannot be
                    // rebound to whichever control happens to have focus now.
                    AccessibilityNodeInfo active=owner.getRootInActiveWindow(0);
                    if(now()>until || !live(request) || !ExitPanel.ready(active,request,hit))return;
                    if(live(request) && hit.button.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                        accepted++;owner.recordExit();reap(request.pkg);
                    }
                    return;
                }
                prior=hit;priorAt=now();
                if(attempts<3 && live(request) && priorAt+90<request.until)
                    again=worker.postDelayed(this,hit!=null?80:115);
            }catch(RuntimeException gone){
                errors++;
            }finally{
                if(!again){prior=null;main.post(()->gate.finish(request));}
            }
        }
    }
}
