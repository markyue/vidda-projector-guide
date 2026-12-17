package tv.c3s.guide.live;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import androidx.media3.common.VideoSize;
import tv.c3s.guide.display.UhdStage;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class Main extends Activity implements StreamEngine.Screen {
    static final int WATCH=0, LIST=1, SETTINGS=2, CONFIRM=3, INFO=4, SUBSCRIBE=5;
    private static final int PICK=50;
    private static final String LIST_ACTION="tv.c3s.guide.live.CHANNELS";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Workers.serial();
    private Networks networks;
    private SharedPreferences prefs;
    boolean near;
    private static final int LOAD=0, IMPORT_FILE=1, CLEAR=2, IMPORT_STAGED=3, FEED=4, AUTO=5;
    private String offer;
    private Subscription request;
    private final Runnable automatic=this::autoUpdate;
    private void autoUpdate(){
        if(!foreground||loading||mode==SUBSCRIBE||request!=null||!subscribed())return;
        if(Subscription.due(System.currentTimeMillis(),store.updated,prefs.getLong("retry",0)))
            download(store.endpoint,true);
    }

    private final Runnable infoRefresh=new Runnable(){
        @Override public void run(){
            if(foreground&&mode==INFO){board.invalidate();ui.postDelayed(this,1000);}
        }
    };
    private StationStore store;
    private FrameLayout root;
    private UhdStage uhd;
    private SurfaceView surface;
    private Board board;
    boolean loading;
    private boolean foreground, cameForList, press, held, quiet;
    private long opened, chosen, lastMove;
    private String saved;
    private int changes, generation;
    Catalog catalog;
    Catalog.Channel current, pending, previous;
    Catalog.Shelf shelf;
    int mode,cursor,setting;
    String notice="";
    boolean hud;
    StreamEngine engine;
    SwitchCover cover;

    private final Runnable hide=()->{ hud=false;notice="";update(); };
    private final Runnable zap=()->{if(pending!=null)choose(pending,chosen);};
    private final Runnable star=()->{ if(press && !held && (mode==LIST || mode==WATCH)){ held=true;favorite(); } };
    private static long now(){return SystemClock.elapsedRealtime();}
    @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
    @Override protected void onCreate(Bundle state){
        opened=now();super.onCreate(state);
        // Keep any signed playback URLs out of Media3 diagnostic logging.
        androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF);
        getWindow().setBackgroundDrawable(null);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        // The 4K plane draws the Board overlay at 3840x2160; the video
        // SurfaceView stays a regular window layer below it. No opaque
        // background is kept on the window: it would cover the plane.
        uhdChoice(getIntent());
        if(Build.VERSION.SDK_INT>=29){
            uhd=new UhdStage(this);
            root=uhd;
        }else{
            root=new FrameLayout(this);
            root.setBackgroundColor(Color.BLACK);
        }
        surface=new SurfaceView(this);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        board=new Board(this);
        cover=new SwitchCover(board,this::update,io);
        root.addView(board,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root);
        immersive();
        startIntent(getIntent());
        prefs=getSharedPreferences("tv",MODE_PRIVATE);
        networks=new Networks(this,this::onRouteChange);
        near=prefs.getBoolean("near",false);
        read(LOAD,null);
    }
    private void onRouteChange(){
        if(foreground&&current!=null&&engine!=null)engine.pathChanged();
    }
    @SuppressWarnings("deprecation")
    private void immersive(){
        if(Build.VERSION.SDK_INT<30){
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
                View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
            return;
        }
        WindowInsetsController insets=getWindow().getInsetsController();
        if(insets!=null){
            insets.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            insets.hide(WindowInsets.Type.systemBars());
        }
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus)immersive();else cancelPress();
    }
    private void startIntent(Intent it){
        cameForList=LIST_ACTION.equals(it.getAction());
        mode=cameForList?LIST:WATCH;
        // Optional single-session mute for diagnostics. Never accept media URIs via intents.
        quiet=it.getBooleanExtra("tv.c3s.guide.live.SILENT",false);
    }
    // Same adb switch as the Home app: --ez uhd_canvas true|false|auto.
    private void uhdChoice(Intent i){
        if(Build.VERSION.SDK_INT<29 || i==null || !i.hasExtra(UhdStage.EXTRA))return;
        Bundle e=i.getExtras();Object raw=e==null?null:e.get(UhdStage.EXTRA);
        if(raw instanceof String){
            String z=((String)raw).trim().toLowerCase(Locale.ROOT);
            if("auto".equals(z))UhdStage.choose(this,null);
            else if("true".equals(z)||"1".equals(z)||"on".equals(z))UhdStage.choose(this,true);
            else if("false".equals(z)||"0".equals(z)||"off".equals(z))UhdStage.choose(this,false);
        }else if(raw instanceof Boolean)UhdStage.choose(this,(Boolean)raw);
        else if(raw instanceof Number)UhdStage.choose(this,((Number)raw).intValue()!=0);
    }
    @Override protected void onNewIntent(Intent it){
        super.onNewIntent(it);
        if(Build.VERSION.SDK_INT>=29 && it!=null && it.hasExtra(UhdStage.EXTRA)){uhdChoice(it);setIntent(it);recreate();return;}
        setIntent(it);startIntent(it);cancelZap();cancelPress();offer=null;
        if(current!=null)alignList();else mode=WATCH;
        update();
    }
    boolean subscribed(){return store!=null&&!store.endpoint.isEmpty();}
    String offeredHost(){return offer==null?"":Uri.parse(offer).getHost();}
    boolean updating(){return request!=null;}
    private void schedule(){
        ui.removeCallbacks(automatic);
        if(subscribed() && foreground && !loading)ui.postDelayed(automatic,6500L);
    }
    private void cancelDownload(){
        ui.removeCallbacks(automatic);
        if(request!=null){request.cancel();request=null;}
    }
    private void download(String address,boolean automaticRun){
        if(!foreground||loading||request!=null||!Subscription.accepted(address))return;
        Subscription active=new Subscription();request=active;
        if(!automaticRun)hint("正在检查订阅");
        new Thread(()->{
            byte[] result=null;
            try{result=active.download(address);}catch(IOException|RuntimeException ignored){}
            final byte[] bytes=result;
            ui.post(()->{
                if(request!=active||!foreground||isDestroyed()||isFinishing())return;
                request=null;
                if(bytes==null){
                    if(address.equals(store.endpoint))prefs.edit().putLong("retry",System.currentTimeMillis()).apply();
                    if(!automaticRun)hint("未能更新，请检查订阅地址和网络");
                    update();return;
                }
                read(automaticRun?AUTO:FEED,null,bytes,address);
            });
        },"user-playlist").start();
    }
    private void read(int action,Uri uri){read(action,uri,null,null);}
    private void read(int action,Uri uri,byte[] bytes,String endpoint){
        if(loading)return;
        cancelDownload();cancelZap();cancelPress();
        loading=true;int token=++generation;
        update();
        io.execute(()->{
            try{
                if(store==null)store=new StationStore(this);
                Set<String> likes=new HashSet<>(prefs.getStringSet("stars",Collections.emptySet()));
                Catalog next=switch(action){
                    case IMPORT_FILE -> store.replace(uri,likes);
                    case IMPORT_STAGED -> store.importStaged(likes);
                    case CLEAR -> store.clear();
                    case AUTO, FEED -> store.downloaded(bytes,likes,endpoint);
                    default -> store.load(likes);
                };
                String last=action==CLEAR?"":prefs.getString("last","");
                if(action!=LOAD){
                    SharedPreferences.Editor edit=prefs.edit().remove("retry").putStringSet("stars",new HashSet<>(next.stars));
                    if(!next.byKey.containsKey(last))edit.remove("last");
                    edit.apply();
                }
                ui.post(()->{
                    if(token!=generation||isDestroyed()||isFinishing())return;
                    if(action==AUTO && (mode!=WATCH || engine==null || engine.status!=StreamEngine.FAIL ||
                            current==null || !next.byKey.containsKey(current.key))){
                        // Do not interrupt a working channel or change the list under the user's focus.
                        // The replacement is already durable and will be read at the next cold start.
                        loading=false;begin();update();return;
                    }
                    if(engine!=null){engine.close();engine=null;}
                    if(action!=LOAD)networks.session().book.clear();
                    cover.cancel();loading=false;catalog=next;saved=last;previous=null;
                    current=catalog.remembered(action==AUTO?current.key:last);shelf=catalog.all;setting=cursor=0;
                    if(action!=LOAD && action!=AUTO){mode=LIST;cameForList=false;opened=now();}
                    if(current==null){mode=WATCH;cameForList=false;}
                    else{alignList();begin();}
                    if(action==LOAD)schedule();
                    else if(action!=AUTO)hint(action==CLEAR?"已清除频道和收藏":"已导入 "+next.customCount+" 个频道");
                    update();
                });
            }catch(IOException|RuntimeException ex){
                ui.post(()->{
                    if(token!=generation||isDestroyed()||isFinishing())return;
                    loading=false;
                    if(action==AUTO){
                        prefs.edit().putLong("retry",System.currentTimeMillis()).apply();
                        begin();update();return;
                    }
                    mode=WATCH;setting=0;
                    if(ex instanceof StationStore.Offer && foreground){
                        offer=((StationStore.Offer)ex).address;
                        mode=SUBSCRIBE;setting=0;notice="";hud=false;update();return;
                    }
                    if(action==FEED && endpoint.equals(store.endpoint))
                        prefs.edit().putLong("retry",System.currentTimeMillis()).apply();
                    if(catalog==null){catalog=new Catalog(Collections.emptyList(),Collections.emptySet());shelf=catalog.all;}
                    begin();
                    boolean missing=ex instanceof FileNotFoundException && action==IMPORT_STAGED;
                    hint(missing?"未找到传入的清单，请先从电脑传送":action==LOAD?"无法读取频道，请重新导入":
                            action==CLEAR?"清除失败，请稍后重试":current==null?"清单无效，请检查文件格式":"清单无效，已保留原有频道");
                });
            }
        });
    }
    private void alignList(){
        if(shelf==null || !catalog.shelves.contains(shelf))shelf=catalog.all;
        cursor=shelf.find(current);
    }
    private void browse(){
        cameForList=false;
        if(!shelf.items.contains(current))shelf=catalog.all;
        alignList();mode=LIST;update();
    }
    private void begin(){
        if(!foreground || loading || current==null || engine!=null)return;
        engine=new StreamEngine(this,surface,this,quiet,networks.session());
        engine.fast=near;
        engine.tune(current,opened);
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;networks.start();
        if(opened==0)opened=now();
        begin();update();schedule();
        if(mode==INFO)ui.post(infoRefresh);
    }
    private void cancelPress(){ui.removeCallbacks(star);press=held=false;}
    private void cancelZap(){ui.removeCallbacks(zap);pending=null;}
    @Override protected void onPause(){
        foreground=false;cancelDownload();networks.pause();ui.removeCallbacks(infoRefresh);cancelPress();cancelZap();ui.removeCallbacks(hide);
        opened=0;notice="";hud=false;root.setKeepScreenOn(false);cover.cancel();
        if(engine!=null){engine.close();engine=null;}
        super.onPause();
    }
    @Override protected void onDestroy(){
        generation++;cancelDownload();ui.removeCallbacksAndMessages(null);
        if(engine!=null)engine.close();networks.close();io.shutdownNow();super.onDestroy();
    }
    @Override public void resize(VideoSize size){
        if(size.width<=0||size.height<=0)return;
        int w=root.getWidth(),h=root.getHeight();
        if(w<=0||h<=0)return;
        float ratio=(size.width*size.pixelWidthHeightRatio)/size.height;
        int sw=Math.min(w,Math.round(h*ratio)),sh=Math.min(h,Math.round(w/ratio));
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)surface.getLayoutParams();
        if(sw>0&&sh>0&&(sw!=lp.width||sh!=lp.height)){
            lp.width=sw;lp.height=sh;surface.setLayoutParams(lp);
        }
    }
    @Override public void firstPicture(Catalog.Channel c){
        if(c!=current)return;
        cover.finish();
        if(!c.key.equals(saved)){saved=c.key;prefs.edit().putString("last",saved).apply();}
        if(mode==WATCH)hint("");
    }
    @Override public void update(){
        if(board==null)return;
        int state=engine==null?StreamEngine.START:engine.status;
        root.setKeepScreenOn(foreground && engine!=null && state!=StreamEngine.FAIL && state!=StreamEngine.PAUSED);
        if(state==StreamEngine.FAIL && cover.visible)cover.cancel();
        boolean show=mode!=WATCH || cover.visible || hud || pending!=null || state!=StreamEngine.LIVE;
        board.setVisibility(show?View.VISIBLE:View.INVISIBLE);
        if(show)board.invalidate();
    }
    private void hint(String msg){
        notice=msg;hud=true;ui.removeCallbacks(hide);ui.postDelayed(hide,msg.isEmpty()?2200:2600);update();
    }
    private void choose(Catalog.Channel c,long when){
        cancelZap();cameForList=false;mode=WATCH;
        if(c==current && engine!=null && engine.status!=StreamEngine.FAIL){
            if(engine.status==StreamEngine.PAUSED)engine.resume();
            hint("");return;
        }
        if(c!=current){
            if(engine!=null && engine.status==StreamEngine.LIVE){
                cover.prepare(surface);cover.engage();
            }
            previous=current;changes++;
        }
        current=c;notice="";hud=false;
        if(engine!=null)engine.tune(c,when);
        update();
    }
    private void walk(int delta,boolean repeat){
        long keyTime=now();
        if(engine!=null && engine.status==StreamEngine.LIVE)cover.prepare(surface);
        Catalog.Channel from=pending==null?current:pending;
        pending=catalog.step(from,delta);
        chosen=keyTime;ui.removeCallbacks(zap);ui.postDelayed(zap,repeat?160:TunePolicy.ZAP_MS);update();
    }
    private void favorite(){
        Catalog.Channel c=mode==LIST?shelf.items.get(cursor):current;
        catalog.toggle(c);prefs.edit().putStringSet("stars",new HashSet<>(catalog.stars)).apply();
        if(!catalog.shelves.contains(shelf)){shelf=catalog.all;cursor=shelf.find(c);}
        else cursor=Math.min(cursor,shelf.items.size()-1);
        hint(catalog.stars.contains(c.key)?"已收藏 "+c.name:"已取消收藏 "+c.name);
    }
    private void showInfo(){
        cancelZap();cancelPress();cameForList=false;notice="";hud=false;
        ui.removeCallbacks(hide);ui.removeCallbacks(infoRefresh);
        mode=mode==INFO?WATCH:INFO;
        if(mode==INFO)ui.postDelayed(infoRefresh,1000);
        update();
    }
    private void manage(){
        mode=SETTINGS;setting=0;cameForList=false;update();
    }
    private void pick(){
        cancelDownload();
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        try{startActivityForResult(pick,PICK);}
        catch(RuntimeException unavailable){hint("没有文件选择器，可改用电脑传入清单");}
    }
    private void ok(){
        if(mode==SUBSCRIBE){
            String selected=offer;offer=null;mode=WATCH;
            boolean allow=setting==1;setting=0;
            if(allow)download(selected,false);
            begin();update();return;
        }
        if(mode==INFO){ui.removeCallbacks(infoRefresh);manage();return;}
        if(mode==CONFIRM){
            if(setting==1){mode=WATCH;read(CLEAR,null);update();}
            else manage();
        }else if(mode==SETTINGS){
            if(setting==0){pick();}
            else if(setting==1){
                near=!near;prefs.edit().putBoolean("near",near).apply();
                if(engine!=null)engine.fast=near;
                hint("下次选台生效");
            }else if(setting==2){
                read(IMPORT_STAGED,null);
            }else if(setting==3 && catalog.customCount>0){mode=CONFIRM;setting=0;update();}
            else if(setting==4 && subscribed()){
                if(request!=null)hint("正在更新，请稍候");else download(store.endpoint,false);
            }else{mode=WATCH;update();}
        }else if(mode==LIST)choose(shelf.items.get(cursor),now());
        else if(engine!=null && (engine.status==StreamEngine.FAIL||engine.status==StreamEngine.PAUSED))choose(current,now());
        else browse();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK && result==RESULT_OK && data!=null && data.getData()!=null){
            mode=WATCH;read(IMPORT_FILE,data.getData());
        }
    }
    private void back(){
        cancelPress();cancelZap();
        ui.removeCallbacks(infoRefresh);
        if(mode==SUBSCRIBE){offer=null;mode=WATCH;setting=0;begin();update();}
        else if(mode==CONFIRM)manage();
        else if(mode==WATCH || (cameForList&&mode==LIST))finish();
        else{mode=WATCH;notice="";hud=false;update();}
    }
    @Override public void onBackPressed(){back();}
    private boolean center(int k){
        return k==KeyEvent.KEYCODE_DPAD_CENTER || k==KeyEvent.KEYCODE_ENTER || k==KeyEvent.KEYCODE_NUMPAD_ENTER;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode(),action=e.getAction();
        boolean up=k==KeyEvent.KEYCODE_DPAD_UP || k==KeyEvent.KEYCODE_CHANNEL_UP;
        boolean down=k==KeyEvent.KEYCODE_DPAD_DOWN || k==KeyEvent.KEYCODE_CHANNEL_DOWN;
        boolean left=k==KeyEvent.KEYCODE_DPAD_LEFT,right=k==KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean menu=k==KeyEvent.KEYCODE_MENU||k==KeyEvent.KEYCODE_INFO,back=k==KeyEvent.KEYCODE_BACK||k==KeyEvent.KEYCODE_ESCAPE;
        boolean ok=center(k);
        if(!(up||down||left||right||menu||back||ok))return super.dispatchKeyEvent(e);
        if(!foreground)return true;
        if(back){if(action==KeyEvent.ACTION_UP && !e.isCanceled())back();return true;}
        if(loading||catalog==null)return true;
        if(current==null || mode==SUBSCRIBE){
            if(ok){
                if(action==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0)press=true;
                else if(action==KeyEvent.ACTION_UP){
                    boolean accept=press&&!e.isCanceled();cancelPress();
                    if(accept){
                        if(mode==SUBSCRIBE)ok();
                        else if(setting==0)pick();
                        else if(request==null)read(IMPORT_STAGED,null);
                        else hint("正在检查订阅");
                    }
                }
            }else if(action==KeyEvent.ACTION_DOWN){
                cancelPress();
                if(up||down){setting=up?0:1;update();}
            }
            return true;
        }
        if(ok){
            if(action==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0){
                if(pending!=null){choose(pending,chosen);return true;}
                press=true;held=false;
                if(mode==LIST && shelf.items.get(cursor)!=current && engine!=null && engine.status==StreamEngine.LIVE)cover.prepare(surface);
                if(mode==LIST||mode==WATCH)ui.postDelayed(star,580);
            }else if(action==KeyEvent.ACTION_UP){
                boolean accept=press && !held && !e.isCanceled();cancelPress();if(accept)ok();
            }
            return true;
        }
        if(action!=KeyEvent.ACTION_DOWN)return true;
        cancelPress();
        if(e.getRepeatCount()>0 && (menu || now()-lastMove<90))return true;
        lastMove=now();
        if(menu){showInfo();return true;}
        if(mode==INFO){
            if(left||right){showInfo();return true;}
            showInfo();
        }
        int delta=up||left?-1:1;
        if(mode==LIST){
            if(up||down)cursor=Math.floorMod(cursor+delta,shelf.items.size());
            else{
                int ix=catalog.shelves.indexOf(shelf);
                shelf=catalog.shelves.get(Math.floorMod(ix+delta,catalog.shelves.size()));
                cursor=shelf.find(current);
            }
            update();
        }else if(mode==SETTINGS||mode==CONFIRM){
            int size=mode==CONFIRM?2:subscribed()?6:5;
            setting=Math.floorMod(setting+delta,size);update();
        }else if(up||down)walk(delta,e.getRepeatCount()>0);
        else if(e.getRepeatCount()==0){
            cancelZap();
            if(left&&engine!=null&&engine.status==StreamEngine.FAIL)browse();
            else if(left)showInfo();
            else if(previous!=null)choose(previous,now());
            else hint("切换频道后，按右键可回看上一台");
        }
        return true;
    }
    @Override public void dump(String prefix, FileDescriptor fd,PrintWriter writer,String[] args){
        // Intentionally exclude media titles, history, URLs and user files.
        writer.println(prefix+"QLIVE channel="+(current==null?0:current.index+1)+" count="+(catalog==null?0:catalog.all.items.size())+
                " mode="+mode+" option="+setting+" near="+near+
                " group="+(catalog==null?-1:catalog.shelves.indexOf(shelf))+" focus="+cursor+" changes="+changes+" overlay="+(board!=null&&board.getVisibility()==View.VISIBLE)+
                (engine==null?" released=true":engine.counters())+(cover==null?"":cover.counters())+(networks==null?"":networks.counters()));
        writer.println(prefix+"QLIVE-UHD "+(Build.VERSION.SDK_INT>=29 && uhd!=null?uhd.state():"off"));
    }
}
