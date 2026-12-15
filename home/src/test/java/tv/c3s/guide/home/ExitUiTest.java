package tv.c3s.guide.home;

import android.accessibilityservice.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.TextView;
import android.app.AlertDialog;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.io.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi",shadows={ExitUiTest.Nodes.class,ExitUiTest.Service.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ExitUiTest {
    static final String APP="com.ktcp.csvideo";
    static final int FILTER=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
    static final int STATE=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
    static final int CONTENT=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
    static AccessibilityNodeInfo active;
    static AccessibilityServiceInfo info;
    static int clicks,otherHits,rootReads;
    Context ctx;
    SharedPreferences prefs;
    AccessibilityWindowInfo win;
    SkipService svc;
    ServiceController<SkipService> ctl;
    ExitAgent exit;
    Handler queue;
    long downAt;
    static Object field(Object o,String name)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    @Implements(AccessibilityNodeInfo.class)
    public static class Nodes extends ShadowAccessibilityNodeInfo {
        @Implementation(minSdk=33) protected AccessibilityNodeInfo getChild(int index,int prefetch){return super.getChild(index);}
        @Implementation(minSdk=33) protected AccessibilityNodeInfo getParent(int prefetch){return super.getParent();}
        @Implementation protected List<AccessibilityNodeInfo> findAccessibilityNodeInfosByViewId(String id){
            List<AccessibilityNodeInfo> out=new ArrayList<>();
            for(int i=0;i<getChildCount();i++){
                AccessibilityNodeInfo c=getChild(i);
                if(id.equals(c.getViewIdResourceName()))out.add(c);
                out.addAll(c.findAccessibilityNodeInfosByViewId(id));
            }
            return out;
        }
        @Implementation protected List<AccessibilityNodeInfo> findAccessibilityNodeInfosByText(String q){
            List<AccessibilityNodeInfo> all=new ArrayList<>();
            for(int i=0;i<getChildCount();i++){
                AccessibilityNodeInfo c=getChild(i);
                if(c.getText()!=null && c.getText().toString().contains(q))all.add(c);
                all.addAll(c.findAccessibilityNodeInfosByText(q));
            }
            return all;
        }
    }
    @Implements(AccessibilityService.class)
    public static class Service extends ShadowAccessibilityService {
        @Implementation protected AccessibilityServiceInfo getServiceInfo(){return info;}
        @Implementation protected void setServiceInfo(AccessibilityServiceInfo x){info=x;}
        @Implementation(minSdk=33) protected AccessibilityNodeInfo getRootInActiveWindow(int prefetch){rootReads++;return active;}
    }
    @Before public void prepare()throws Exception{
        ctx=RuntimeEnvironment.getApplication();
        prefs=ctx.getSharedPreferences(SkipService.PREF,0);prefs.edit().clear().commit();
        info=new AccessibilityServiceInfo();
        Method set=AccessibilityServiceInfo.class.getDeclaredMethod("setCapabilities",int.class);set.setAccessible(true);
        set.invoke(info,AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS);
        info.flags=AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        win=AccessibilityWindowInfo.obtain();shadowOf(win).setId(22);
        active=null;rootReads=clicks=otherHits=0;
        ctl=Robolectric.buildService(SkipService.class).create();svc=ctl.get();
        svc.onServiceConnected();exit=(ExitAgent)field(svc,"exits");queue=(Handler)field(exit,"worker");
        step(100);
    }
    @After public void close(){if(ctl!=null){ctl.destroy();step(1);}SkipService.running=null;}
    void step(int ms){
        shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);
        shadowOf(queue.getLooper()).idle();
        shadowOf(Looper.getMainLooper()).idle();
    }
    AccessibilityNodeInfo node(String text,boolean button){
        AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain(new View(ctx));
        shadowOf(n).setAccessibilityWindowInfo(win);
        n.setPackageName(fixture);n.setClassName(button?"android.widget.Button":"android.widget.TextView");
        n.setVisibleToUser(true);n.setText(text);n.setEnabled(true);n.setClickable(button);
        n.setBoundsInScreen(new Rect(300,450,660,560));
        return n;
    }
    void add(AccessibilityNodeInfo n,AccessibilityNodeInfo child){shadowOf(n).addChild(child);}
    AccessibilityNodeInfo panel(String title,String positive,String negative,boolean wrap){
        AccessibilityNodeInfo p=node("",false);p.setClassName("android.widget.FrameLayout");
        AccessibilityNodeInfo b=node(wrap?"":positive,true);
        shadowOf(b).setOnPerformActionListener((a,e)->{if(a==AccessibilityNodeInfo.ACTION_CLICK)clicks++;else otherHits++;return true;});
        if(wrap)add(b,node(positive,false));
        AccessibilityNodeInfo alt=node(negative,true);
        shadowOf(alt).setOnPerformActionListener((a,e)->{otherHits++;return true;});
        add(p,node(title,false));add(p,alt);add(p,b);return p;
    }
    void event(String cls,int w,int type){
        AccessibilityEvent ev=AccessibilityEvent.obtain(type);ev.setPackageName(fixture);ev.setClassName(cls);
        ev.setEventTime(SystemClock.uptimeMillis());
        try{
            Method m=AccessibilityRecord.class.getDeclaredMethod("setWindowId",int.class);m.setAccessible(true);m.invoke(ev,w);
        }catch(Exception ex){throw new RuntimeException(ex);}
        svc.onAccessibilityEvent(ev);
    }
    void home(){
        prefs.edit().putBoolean(ExitAgent.OPT,true).commit();
        event("com.example.HomeSingleTaskActivity",21,STATE);step(23);
        assertTrue("filter not enabled "+exit.stats(),(info.flags&FILTER)!=0);
    }
    void key(int code,int action,int device,int repeat){
        long t=SystemClock.uptimeMillis();if(action==0 && repeat==0)downAt=t;
        KeyEvent e=new KeyEvent(downAt,t,action,code,repeat,0,device,0,0,InputDevice.SOURCE_DPAD);
        assertFalse("input must pass to the app",svc.onKeyEvent(e));
    }
    void back(){key(4,0,2,0);step(35);key(4,1,2,0);}
    void show(){event("android.app.AlertDialog",22,STATE);}
    void finishGesture(){step(60);step(85);step(120);step(130);}
    @Test public void launchNeverEnablesTheOptionItself(){
        event("com.example.HomeSingleTaskActivity",21,STATE);step(50);
        assertEquals(0,info.flags&FILTER);assertFalse(prefs.getBoolean(ExitAgent.OPT,false));
        back();show();assertEquals(0,clicks);
    }
    @Test public void directAndWrappedActions(){
        for(boolean wrap:new boolean[]{false,true}){
            ExitGate.Request r=new ExitGate.Request(APP,22,SystemClock.uptimeMillis()+1000,true,false);
            AccessibilityNodeInfo root=panel("确定退出应用吗？","我要退出","再逛逛",wrap);
            assertEquals(22,root.getWindowId());
            ExitPanel.Match m=ExitPanel.find(root,r,r.until,1920,1080);
            assertNotNull("visible "+wrap,m);assertTrue(ExitPanel.ready(root,r,m));
            assertTrue(m.agrees(ExitPanel.find(root,r,r.until,1920,1080)));
            assertTrue(m.button.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        }
        assertEquals(2,clicks);assertEquals(0,otherHits);
    }
    @Test public void shortPressClicksOnlyOnce(){
        home();active=panel("确定退出应用吗？","我要退出","再逛逛",true);
        back();show();step(65);assertEquals(0,clicks);step(90);
        assertEquals(exit.stats(),1,clicks);
        show();finishGesture();assertEquals(1,clicks);assertEquals(0,otherHits);
        assertEquals(1,prefs.getInt(ExitAgent.COUNT,0));assertEquals(0,prefs.getInt("sent",0));
        assertTrue(shadowOf(svc).getGlobalActionsPerformed().isEmpty());
    }
    @Test public void inlineExitSheet(){
        home();active=panel("","我要退出","再看看",false);shadowOf(win).setId(21);
        back();event("android.widget.FrameLayout",21,CONTENT);finishGesture();
        assertEquals(exit.stats(),1,clicks);assertEquals(0,otherHits);
    }
    @Test public void rejectIfInputOrWindowChanged(){
        for(int i=0;i<7;i++){
            home();active=panel("是否退出应用？","确认退出","取消",false);
            back();show();step(65);
            switch(i){
            case 0:key(22,0,2,0);break;
            case 1:active=panel("退出登录吗？","我要退出","取消",false);break;
            case 2:event("some.LoginActivity",31,STATE);break;
            case 3:SkipService.stopWatching();break;
            case 4:prefs.edit().putBoolean(ExitAgent.OPT,false).commit();break;
            case 5:active=null;break;
            case 6:active=panel("","退出播放","取消",false);break;
            }
            finishGesture();assertEquals("sequence "+i,0,clicks+otherHits);
        }
    }
    @Test public void suspendedAndInaccessibleButtonsNeverAct(){
        ExitGate.Request r=new ExitGate.Request(APP,22,SystemClock.uptimeMillis()+1000,true,false);
        for(int i=0;i<9;i++){
            AccessibilityNodeInfo root=panel("","我要退出","再逛逛",false);
            AccessibilityNodeInfo bad=node("",false);
            switch(i){
            case 0:root.setPackageName("org.example.unrelated");break;
            case 1:bad.setEditable(true);break;
            case 2:bad.setPassword(true);break;
            case 3:bad.setCheckable(true);break;
            case 4:bad.setViewIdResourceName("public.app:id/login_status");break;
            case 5:root.setVisibleToUser(false);break;
            case 6:bad.setContentDescription("退出并删除账号");break;
            case 7:bad.setPackageName("org.example.payment");break;
            case 8:for(int j=0;j<50;j++)add(root,node(" ",false));break;
            }
            add(root,bad);assertNull("case "+i,ExitPanel.find(root,r,r.until,1920,1080));
        }
    }
    @Test public void homeStopsInputAndPreservesServiceFlags(){
        home();SkipService.stopWatching();step(10);
        assertEquals(AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS,info.flags);
    }
    @Test public void noInspectionWithoutReturn(){
        home();active=panel("","我要退出","取消",false);SkipService.stopWatching();step(1);
        exit.observe(APP,"com.example.HomeSingleTaskActivity",true,21,SystemClock.uptimeMillis());
        step(10);int was=rootReads;
        for(int i=0;i<260;i++)exit.observe(APP,"android.widget.FrameLayout",false,21,SystemClock.uptimeMillis());
        exit.observe(APP,"android.app.AlertDialog",true,22,SystemClock.uptimeMillis());
        finishGesture();assertEquals(was,rootReads);assertEquals(0,clicks);
    }
    @Test public void noPressFromVirtualInputOrHold(){
        home();active=panel("是否退出应用？","退出","取消",false);
        key(4,0,-1,0);step(15);key(4,1,-1,0);show();
        finishGesture();assertEquals(0,clicks+otherHits);
        home();key(4,0,3,0);step(70);key(4,0,3,1);step(650);
        key(4,1,3,0);show();finishGesture();
        assertEquals(0,clicks+otherHits);
    }
    @Test public void delayedEventDoesNotRearmAfterHome(){
        home();long late=SystemClock.uptimeMillis();step(30);
        SkipService.stopWatching();step(5);
        exit.observe(APP,"com.example.HomeSingleTaskActivity",true,21,late);
        step(20);assertEquals(0,info.flags&FILTER);
    }
    @Test public void stableHitNeverUsesGlobalKeyOrTapsChangedButton(){
        home();active=panel("是否退出应用？","我要退出","取消",false);back();show();step(60);
        assertEquals(0,clicks);active=panel("是否退出应用？","退出应用","取消",false);
        step(88);assertEquals(0,clicks);key(21,0,2,0);finishGesture();
        assertEquals(0,clicks+otherHits);
        assertTrue(shadowOf(svc).getGlobalActionsPerformed().isEmpty());
    }
    @Test public void requestMustHaveBothVisibleButtons(){
        ExitGate.Request r=new ExitGate.Request(APP,22,SystemClock.uptimeMillis()+1100,true,false);
        for(int i=0;i<10;i++){
            AccessibilityNodeInfo root=node("",false),yes=node("我要退出",true),no=node("取消",true);
            switch(i){
            case 0:yes.setVisibleToUser(false);break;
            case 1:yes.setEnabled(false);break;
            case 2:yes.setClickable(false);break;
            case 3:no.setVisibleToUser(false);break;
            case 4:no.setEnabled(false);break;
            case 5:yes.setBoundsInScreen(new Rect(-40,0,400,100));break;
            case 6:yes.setBoundsInScreen(new Rect(0,0,1920,1080));break;
            case 7:yes.setContentDescription("登录并继续");break;
            case 8:yes.setContentDescription("推荐影片");break;
            case 9:yes.setViewIdResourceName("sample:id/account_exit");break;
            }
            add(root,no);add(root,yes);
            assertNull("hidden or ambiguous "+i,ExitPanel.find(root,r,r.until,1920,1080));
        }
    }
    @Test public void settingIsIndependentAndReversible()throws Exception{
        try(var ctrl=Robolectric.buildActivity(Main.class).setup().windowFocusChanged(true)){
            Main a=ctrl.get();TextView btn=(TextView)field(a,"autoExit");
            assertEquals("开启自动确认",btn.getText());assertTrue(btn.isFocused());assertFalse(prefs.contains(ExitAgent.OPT));
            step(180);
            String path=System.getProperty("shots");
            View root=a.findViewById(android.R.id.content);
            if(path!=null){
                Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(b));
                try(FileOutputStream out=new FileOutputStream(new File(path,"assistant.png"))){
                    b.compress(Bitmap.CompressFormat.PNG,100,out);
                }
                b.recycle();
            }
            btn.performClick();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(d.isShowing());d.getButton(-2).performClick();step(80);
            assertFalse(prefs.contains(ExitAgent.OPT));
            btn.performClick();d=ShadowAlertDialog.getLatestAlertDialog();
            d.getButton(-1).performClick();step(80);
            assertTrue(prefs.getBoolean(ExitAgent.OPT,false));assertEquals("关闭自动确认",btn.getText());
            btn.performClick();assertFalse(prefs.getBoolean(ExitAgent.OPT,true));
            assertTrue(prefs.getBoolean("active",true));
        }
    }
    private static final String IQ="com.gitvdemo.video", MANGO="com.hunantv.license";
    private String fixture=APP;
    private AccessibilityNodeInfo namedNode(String name,String text,boolean button){
        AccessibilityNodeInfo item=node(text,button);
        item.setViewIdResourceName(fixture+":id/"+name);
        return item;
    }
    private AccessibilityNodeInfo[] known(String pkg,boolean reverse,boolean variant){
        fixture=pkg;
        boolean iq=IQ.equals(pkg);
        AccessibilityNodeInfo root=node("",false);
        AccessibilityNodeInfo area=namedNode(iq?"epg_exit_app_layout_content":"channel_dialog_exit_area","",false);
        AccessibilityNodeInfo yes=namedNode(iq?"epg_exit_app_exit":"channel_dialog_exit_recommend_exit_stv",
                iq?(variant?"立刻退出":"退出不看了"):"狠心退出",true);
        AccessibilityNodeInfo stay=namedNode(iq?"epg_exit_app_cancel":"channel_dialog_exit_recommend_watch_more_stv",
                iq?"再看一会儿":"再看一会",true);
        yes.setBoundsInScreen(new Rect(320,570,650,700));stay.setBoundsInScreen(new Rect(890,570,1220,700));
        shadowOf(yes).setOnPerformActionListener((a,e)->{if(a==AccessibilityNodeInfo.ACTION_CLICK)clicks++;else otherHits++;return true;});
        shadowOf(stay).setOnPerformActionListener((a,e)->{otherHits++;return true;});
        if(iq)add(area,namedNode("epg_exit_coming_content","",false));
        add(area,reverse?stay:yes);add(area,reverse?yes:stay);
        add(root,area);
        if(!iq){
            add(root,namedNode("channel_dialog_self_start","开机自启动",false));
            AccessibilityNodeInfo toggle=namedNode("channel_dialog_exit_auto_start_open_view","开启",true);
            shadowOf(toggle).setOnPerformActionListener((a,e)->{otherHits++;return true;});
            add(root,toggle);
        }
        return new AccessibilityNodeInfo[]{root,area,yes,stay};
    }
    private ExitPanel.Match match(AccessibilityNodeInfo root){
        ExitGate.Request r=new ExitGate.Request(fixture,22,SystemClock.uptimeMillis()+1000,true,false);
        return ExitPanel.find(root,r,r.until,1920,1080);
    }
    @Test public void twoInstalledLayoutsAndReversedButtons(){
        int found=0;
        for(int i=0;i<6;i++){
            AccessibilityNodeInfo[] a=known(i<4?IQ:MANGO,(i&1)==1,i>=2);
            ExitPanel.Match answer=match(a[0]);
            if(answer!=null){assertEquals(a[2],answer.button);found++;}
        }
        assertEquals("supported label/order pairs",6,found);
    }
    @Test public void namedButtonsThroughBackAndTwoSamples(){
        for(String pkg:new String[]{IQ,MANGO}){
            active=known(pkg,true,false)[0];
            int before=clicks;
            home();back();show();step(65);assertEquals(before,clicks);step(90);
            assertEquals(pkg+" "+exit.stats(),before+1,clicks);
            finishGesture();assertEquals(0,otherHits);
        }
    }
    @Test public void noGenericAcceptanceAfterIncorrectKnownControls(){
        for(String pkg:new String[]{IQ,MANGO})for(int i=0;i<17;i++){
            AccessibilityNodeInfo[] a=known(pkg,true,false);
            switch(i){
            case 0:a[3].setText("继续播放");break;
            case 1:a[2].setText("退出支付");break;
            case 2:a[2].setViewIdResourceName(fixture+":id/player_exit_btn_text");break;
            case 3:a[3].setViewIdResourceName(fixture+":id/channel_dialog_exit_auto_start_open_view");break;
            case 4:a[1].setViewIdResourceName(fixture+":id/dlna_dialog_exit_area");break;
            case 5:a[3].setVisibleToUser(false);break;
            case 6:a[2].setEnabled(false);break;
            case 7:a[3].setClickable(false);break;
            case 8:a[2].setContentDescription("继续观看");break;
            case 9:add(a[1],node("开通会员",true));break;
            case 10:add(a[0],node("是否退出登录？",false));break;
            case 11:add(a[0],node("我要退出",true));break;
            case 12:a[2].setCheckable(true);break;
            case 13:a[1].setPassword(true);break;
            case 14:a[1].setEnabled(false);break;
            case 15:add(a[1],node("领取奖励",true));break;
            case 16:a[2].setText("确认退出应用");break;
            }
            assertNull("case "+i+" "+pkg,match(a[0]));
        }
    }
    @Test public void idleContentIsNotDispatchedButLaunchIs()throws Exception{
        int before=(int)field(svc,"events"),reads=rootReads;
        for(int i=0;i<1000;i++)event("android.widget.FrameLayout",21,CONTENT);
        step(5);
        assertEquals(before,(int)field(svc,"events"));
        assertEquals(1000,(int)field(svc,"idleContent"));assertEquals(reads,rootReads);
        event("example.MainActivity",21,STATE);step(5);
        assertEquals(before+1,(int)field(svc,"events"));assertTrue((long)field(svc,"prepared")!=0);
        event("android.widget.FrameLayout",21,CONTENT);step(5);
        assertEquals(before+2,(int)field(svc,"events"));
    }
    @Test public void contentQueuedBehindStartIsNotDropped()throws Exception{
        for(int i=0;i<2;i++){
            SkipService.stopWatching();step(10);
            int before=(int)field(svc,"events");
            var looper=shadowOf(queue.getLooper());
            looper.pause();
            try{
                if(i==0)SkipService.prepare(APP);
                else event("example.MainActivity",30+i,STATE);
                event("android.widget.FrameLayout",30+i,CONTENT);
                assertEquals(0,(int)field(svc,"idleContent"));
            }finally{looper.unPause();}
            step(10);assertEquals(before+1+i,(int)field(svc,"events"));
            assertEquals(0,((java.util.concurrent.atomic.AtomicInteger)field(svc,"pendingStarts")).get());
        }
    }
    @Test public void inlinePromptStillReceivesContentWhenOpeningIsIdle()throws Exception{
        home();active=panel("","我要退出","再看看",false);shadowOf(win).setId(21);
        back();step(10);assertEquals(0L,(long)field(svc,"prepared"));
        event("android.widget.FrameLayout",21,CONTENT);finishGesture();
        assertEquals(1,clicks);assertEquals(0,otherHits);assertEquals(0,(int)field(svc,"idleContent"));
    }
    private AccessibilityNodeInfo[] exact(String pkg,boolean compressed){
        fixture=pkg;int kind=GuardRule.kind(pkg);
        AccessibilityNodeInfo root=node("",false);
        root.setClassName("android.widget.FrameLayout");
        root.setBoundsInScreen(new Rect(0,0,1920,1080));
        if(kind==1)add(root,namedNode("dialog_title","别走别走，这些精彩内容别错过~",false));
        AccessibilityNodeInfo promo=namedNode(kind==1?"recycler_view":"rl_recommend","会员优惠",true);
        shadowOf(promo).setOnPerformActionListener((a,e)->{otherHits++;return true;});
        add(root,promo);
        AccessibilityNodeInfo area=compressed?root:namedNode(kind==1?"dialog_button":"row","",false);
        if(!compressed)add(root,area);
        AccessibilityNodeInfo[] all={root,area,null,null};
        for(int i=0;i<2;i++){
            boolean yes=i==0;String wording=GuardRule.text(kind,yes);
            AccessibilityNodeInfo b=namedNode(GuardRule.shortId(kind,yes),kind==1?wording:"",true);
            b.setClassName(kind==1?"android.widget.TextView":"android.widget.RelativeLayout");
            b.setBoundsInScreen(yes?new Rect(920,730,1160,810):new Rect(520,730,760,810));
            b.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
            if(kind==2)add(b,node(wording,false));
            shadowOf(b).setOnPerformActionListener((a,e)->{
                if(yes && a==AccessibilityNodeInfo.ACTION_CLICK)clicks++;else otherHits++;
                return true;
            });
            add(area,b);all[2+i]=b;
        }
        return all;
    }
    private void armTv(String pkg){
        fixture=pkg;prefs.edit().putBoolean(ExitAgent.OPT,true).commit();
        event(GuardRule.MAIN,21,STATE);step(35);
        assertTrue(exit.stats(),(info.flags&FILTER)!=0);
    }
    private void confirmSheet(){
        event(GuardRule.RETURN,22,STATE);
    }
    @Test public void dedicatedSheetsAndCollapsedParents(){
        int total=0;
        for(String pkg:new String[]{GuardRule.BILI})for(boolean flat:new boolean[]{true,false}){
            armTv(pkg);active=exact(pkg,flat)[0];
            int reads=rootReads;
            back();step(1030);
            assertEquals("no polling on the underlying grid",reads,rootReads);
            confirmSheet();step(95);assertEquals(total,clicks);step(82);
            assertEquals(pkg+" collapsed="+flat+" "+exit.stats(),++total,clicks);
            confirmSheet();step(100);assertEquals(total,clicks);
            assertEquals(0,otherHits);
            SkipService.stopWatching();step(45);
        }
        assertTrue(shadowOf(svc).getGlobalActionsPerformed().isEmpty());
    }
    @Test public void noPayPromptOrUnrelatedWindow(){
        for(String pkg:new String[]{GuardRule.BILI})for(int change=0;change<8;change++){
            armTv(pkg);active=exact(pkg,true)[0];
            back();
            switch(change){
                case 0:event("other.ui.widget.ExitPayDialog",22,STATE);break;
                case 1:event("other.activity.PayActivity",22,STATE);break;
                case 2:event("android.app.AlertDialog",22,STATE);break;
                case 3:event("other.ExitDialog",22,STATE);break;
                case 4:confirmSheet();step(100);key(21,0,3,0);break;
                case 5:confirmSheet();step(100);event("other.LoginActivity",23,STATE);break;
                case 6:step(3200);confirmSheet();break;
                case 7:event(GuardRule.RETURN,21,STATE);break;
            }
            step(110);step(95);assertEquals("reject "+change,0,clicks+otherHits);
            SkipService.stopWatching();step(15);
        }
    }
    @Test public void noForeignOrAmbiguousButton(){
        for(String pkg:new String[]{GuardRule.BILI})for(int variant=0;variant<11;variant++){
            AccessibilityNodeInfo[] n=exact(pkg,true);
            switch(variant){
                case 0:n[2].setViewIdResourceName(pkg+":id/buy");break;
                case 1:n[3].setVisibleToUser(false);break;
                case 2:n[2].setEnabled(false);break;
                case 3:n[2].setContentDescription("购买");break;
                case 4:n[2].setPackageName("different.app");break;
                case 5:n[3].setBoundsInScreen(new Rect(941,746,1160,810));break;
                case 6:n[2].setEditable(true);break;
                case 7:n[2].setLongClickable(true);break;
                case 8:n[2].setText("确认退出登录");break;
                case 9:add(n[1],namedNode(GuardRule.shortId(GuardRule.kind(pkg),true),"付费",true));break;
                case 10:n[3].setCheckable(true);break;
            }
            assertNull("bad pair "+variant,GuardView.find(n[0],pkg,22,GuardRule.kind(pkg),SystemClock.uptimeMillis()+500));
        }
    }
    private AccessibilityNodeInfo[] tabs(boolean compressed){
        fixture=Library.STOCK;
        AccessibilityNodeInfo root=node("",false);
        AccessibilityNodeInfo list=namedNode("browse_leftbar","",false);add(root,list);
        AccessibilityNodeInfo[] out={root,list,null,null,null,null};
        for(int i=0;i<2;i++){
            AccessibilityNodeInfo line=node("",true);line.setClassName("android.widget.RelativeLayout");
            line.setFocusable(true);line.setFocused(i==0);line.setSelected(i==0);add(list,line);
            AccessibilityNodeInfo bg=compressed?line:namedNode("sidebar_item_bg_container","",false);
            if(!compressed)add(line,bg);
            AccessibilityNodeInfo label=node(i==0?"观看历史":"我的收藏",false);
            label.setViewIdResourceName("com.ju.juui.Plugin_Component_Member:id/sidebar_item_label");
            add(bg,label);
            out[2+i]=line;out[4+i]=label;
        }
        return out;
    }
    @Test public void collectionOnlyFocusesPreviouslyVerifiedTab(){
        for(boolean compact:new boolean[]{true,false}){
            AccessibilityNodeInfo[] a=tabs(compact);
            assertEquals(a[3],FavoriteTab.find(a[0],SystemClock.uptimeMillis()+500));
            a[2].setFocused(false);
            assertNull("no pulling focus from content",FavoriteTab.find(a[0],SystemClock.uptimeMillis()+400));
            a[3].setSelected(true);a[3].setFocused(true);
            assertEquals(a[3],FavoriteTab.find(a[0],SystemClock.uptimeMillis()+500));
            a[5].setText("取消收藏");
            assertNull(FavoriteTab.find(a[0],SystemClock.uptimeMillis()+500));
        }
    }
    @Test public void secondCollectionRequestWaitsForItsOwnWindow(){
        AccessibilityNodeInfo[] a=tabs(true);
        shadowOf(a[3]).setOnPerformActionListener((action,arg)->{
            if(action==AccessibilityNodeInfo.ACTION_FOCUS)otherHits++;else clicks++;
            return true;
        });
        for(int i=0;i<2;i++){
            active=node("",false);active.setPackageName("tv.c3s.guide.home");
            SkipService.selectFavorite();step(210);
            active=a[0];step(150);step(160);SkipService.stopWatching();step(50);
        }
        assertEquals(2,otherHits);assertEquals(0,clicks);
    }
    @Test public void collectionNoClicksOrStaleNavigation(){
        for(int i=0;i<9;i++){
            AccessibilityNodeInfo[] a=tabs(true);
            switch(i){
                case 0:a[0].setPackageName("other");break;
                case 1:a[1].setViewIdResourceName(Library.STOCK+":id/watch");break;
                case 2:a[4].setText("确认删除");break;
                case 3:a[5].setText("我的收藏夹");break;
                case 4:a[5].setViewIdResourceName(Library.STOCK+":id/sidebar_item_label");break;
                case 5:a[2].setSelected(false);break;
                case 6:a[3].setPassword(true);break;
                case 7:a[5].setVisibleToUser(false);break;
                case 8:a[3].setEnabled(false);break;
            }
            assertNull("guard "+i,FavoriteTab.find(a[0],SystemClock.uptimeMillis()+400));
        }
        AccessibilityNodeInfo[] a=tabs(true);
        active=a[0];
        shadowOf(a[3]).setOnPerformActionListener((action,arg)->{
            if(action==AccessibilityNodeInfo.ACTION_FOCUS)otherHits++;else clicks++;
            return true;
        });
        assertNull(FavoriteTab.find(active,SystemClock.uptimeMillis()));
        SkipService.selectFavorite();SkipService.stopWatching();step(450);
        assertEquals(0,clicks+otherHits);
        SkipService.selectFavorite();step(245);step(600);
        assertEquals(0,clicks);assertEquals(1,otherHits);
        assertTrue(shadowOf(svc).getGlobalActionsPerformed().isEmpty());
    }
}
