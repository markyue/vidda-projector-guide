package tv.c3s.guide.home;
import tv.c3s.guide.display.UhdStage;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A private, user-initiated route picker. No media, account or history data crosses this page. */
public final class WatchHub extends Activity {
    private static final int LEFT=130, SPAN=1920-2*LEFT, TOP=516;
    private static final int GAP=54, GROUP_GAP=18, HEIGHT=216, MAX_WIDTH=318;
    // Keep both edges inside the TV safe area. Let partial installations use
    // wider cards, without distorting their glyphs or stretching a lone card.
    private static int group(int key){return key<3?0:1;}
    private static int cardWidth(List<WatchRoutes.Entry> routes){
        int count=0,groups=0;
        for(WatchRoutes.Entry entry:routes){
            count+=1;
            groups|=1<<group(entry.key);
        }
        if(count==0)return MAX_WIDTH;
        int spaces=(count-1)*GAP+(Integer.bitCount(groups)-1)*GROUP_GAP;
        return Math.min(MAX_WIDTH,(SPAN-spaces)/count);
    }
    private static final String[] LABEL={"观看记录","我的收藏","影片分类","看直播","频道列表"};
    private static final String[] DETAIL={"从上次看到的地方继续","查看在聚好看收藏的影片","在聚好看中按分类找片","继续收看上次播放的频道","浏览全部频道和收藏"};
    private static final int[] CHANNEL_ID={3,1,4};
    private static final String[] CHANNEL_NAME={"电影","电视剧","综艺"};
    private int genre;
    private static WeakReference<Bitmap> cached=new WeakReference<>(null);
    static void background(Bitmap wallpaper){cached=new WeakReference<>(wallpaper);}
    private final Handler ui=new Handler(Looper.getMainLooper());
    private ExecutorService worker;
    private float factor;
    private int order,selected=-1,wanted;
    private boolean visible,opening;
    private List<WatchRoutes.Entry> entries=Collections.emptyList();
    private final Item[] items=new Item[5];
    private TextView status,left,right;
    private FrameLayout root;
    private final Runnable unlock=()->opening=false;
    // A category launch keeps this page drawn until the vendor window covers it
    // (onStop), so the self-built Home is never exposed during a cold start.
    private boolean leaving;
    private final Runnable leave=()->{if(leaving && !isFinishing())finish();};

    private final android.window.OnBackInvokedCallback backCallback=this::exitToHome;
    private void exitToHome(){
        if(isFinishing() || isDestroyed())return;
        ++order;leaving=false;opening=false;
        ui.removeCallbacks(leave);ui.removeCallbacks(unlock);
        SkipService.endRoute();
        // Pop this picker and any stale content above our own Home. Never issue
        // a generic HOME intent, which the TV may route to a different launcher.
        Intent home=new Intent(this,Home.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try{startActivity(home);}catch(android.content.ActivityNotFoundException|SecurityException ignored){}
        finish();
    }
    @Override public void onBackPressed(){exitToHome();}

    private int px(float n){return Math.round(n*factor);}
    private FrameLayout.LayoutParams pos(float x,float y,float w,float h){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(px(w),px(h));
        p.leftMargin=px(x);p.topMargin=px(y);return p;
    }
    private TextView label(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setSingleLine(true);v.setGravity(Gravity.CENTER_VERTICAL);
        v.setTypeface(bold?Typeface.create(Typeface.SANS_SERIF,700,false):Typeface.SANS_SERIF);
        v.setTextSize(0,px(size));v.setTextColor(color);v.setIncludeFontPadding(false);
        v.setShadowLayer(px(8),0,px(2),0xa8000000);return v;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(state!=null){
            wanted=state.getInt("entry",0);
            genre=Math.max(0,Math.min(CHANNEL_ID.length-1,state.getInt("genre",0)));
        }
        factor=Math.min(getResources().getDisplayMetrics().widthPixels/1920f,getResources().getDisplayMetrics().heightPixels/1080f);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        root=new FrameLayout(this);root.setClipChildren(false);root.setBackgroundColor(0xffcbd9e5);
        root.addView(new Scene(cached.get()),new FrameLayout.LayoutParams(-1,-1));
        root.addView(label("影视直达",76,TvTheme.TEXT,true),pos(LEFT-4,140,760,110));
        status=label("正在查找可用入口",32,0xdfeff4ff,false);
        root.addView(status,pos(LEFT,276,SPAN,65));
        left=label("聚好看",34,0xfff2f7fb,true);right=label("电视直播",34,0xfff2f7fb,true);
        left.setVisibility(View.GONE);right.setVisibility(View.GONE);
        root.addView(left,pos(LEFT,405,380,64));root.addView(right,pos(1180,405,380,64));
        for(int i=0;i<items.length;i++){
            items[i]=new Item(i);root.addView(items[i],pos(LEFT,TOP,MAX_WIDTH,HEIGHT));
        }
        UhdStage stage=new UhdStage(this);
        stage.addView(root,new FrameLayout.LayoutParams(-1,-1));
        setContentView(stage);
        if(stage.active())getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,backCallback);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        b.putInt("entry",wanted);b.putInt("genre",genre);super.onSaveInstanceState(b);
    }
    // Query an implicit, package-restricted action first. Never let a generic
    // resolver choose the vendor launcher or another app with the same action.
    static Intent action(WatchRoutes.Entry e){
        Intent i=new Intent(e.action).setPackage(e.pkg);
        if(e.category!=null)i.addCategory(e.category);
        return i;
    }
    // These entries forward their extras to a second page. A bare action
    // resolves yet immediately finishes, without ever drawing its contents.
    private Intent destination(WatchRoutes.Entry e){
        Intent out=action(e).setComponent(new ComponentName(e.pkg,e.activity));
        if(e.key==0 || e.key==1)out.putExtra("action",e.action);
        if(e.key==2)out.putExtra("New_Category_Id",CHANNEL_ID[genre]);
        return out;
    }
    // The same explicit category intent, for the in-app re-dispatch after a cold bounce.
    static Intent categoryIntent(int item){
        WatchRoutes.Entry e=WatchRoutes.byKey(2);
        if(e==null || item<2 || item>4)return null;
        return action(e).setComponent(new ComponentName(e.pkg,e.activity)).putExtra("New_Category_Id",CHANNEL_ID[item-2]);
    }
    private void explain(){
        if(wanted==2)status.setText(CHANNEL_NAME[genre]+"     ·     按上下键切换电影、电视剧和综艺，按确定打开");
        else if(wanted==1 && !SkipService.canSelectTab())status.setText("进入观看历史后，按下键选择「我的收藏」");
        else status.setText(DETAIL[wanted]);
    }
    static boolean usable(WatchRoutes.Entry e,ActivityInfo a){
        return a!=null && a.exported && a.enabled && a.applicationInfo!=null && a.applicationInfo.enabled &&
            e.pkg.equals(a.packageName) && e.activity.equals(a.name) && e.pkg.equals(a.applicationInfo.packageName) &&
            (a.applicationInfo.flags&ApplicationInfo.FLAG_SUSPENDED)==0 &&
            (a.permission==null || a.permission.isEmpty());
    }
    private boolean resolves(WatchRoutes.Entry e){
        int flags=e.category==null?PackageManager.MATCH_DEFAULT_ONLY:0;
        for(ResolveInfo r:getPackageManager().queryIntentActivities(action(e),flags))
            if(r!=null && usable(e,r.activityInfo))return true;
        return false;
    }
    private boolean current(int token){return visible && token==order && !isFinishing() && !isDestroyed();}
    private void discover(){
        int token=++order;
        worker.execute(()->{
            List<WatchRoutes.Entry> valid=WatchRoutes.available(this::resolves);
            ui.post(()->{if(current(token))render(valid);});
        });
    }
    private void render(List<WatchRoutes.Entry> routes){
        int preferred=wanted;entries=routes;selected=-1;
        left.setVisibility(View.GONE);right.setVisibility(View.GONE);
        int last=-1,x=LEFT,width=cardWidth(routes);
        for(int i=0;i<items.length;i++){
            Item item=items[i];item.setVisibility(View.GONE);
            if(i>=routes.size()){item.entry=null;continue;}
            WatchRoutes.Entry e=routes.get(i);int group=group(e.key);
            if(group!=last){
                if(last>=0)x+=GROUP_GAP;
                TextView heading=group==0?left:right;
                heading.setLayoutParams(pos(x,405,width,64));heading.setVisibility(View.VISIBLE);last=group;
            }
            item.entry=e;item.setContentDescription(LABEL[e.key]);
            item.setLayoutParams(pos(x,TOP,width,HEIGHT));item.setVisibility(View.VISIBLE);item.invalidate();x+=width+GAP;
        }
        if(entries.isEmpty()){status.setText("未找到可用入口，按返回键回到桌面");return;}
        select(WatchRoutes.focus(entries,preferred));
    }
    private void select(int i){
        if(opening || i<0 || i>=entries.size())return;
        items[i].requestFocus();
        selected=i;wanted=entries.get(i).key;explain();
    }
    private void open(int i){
        if(!visible || !hasWindowFocus() || opening || i<0 || i>=entries.size())return;
        select(i);
        final WatchRoutes.Entry route=entries.get(i);
        opening=true;int token=++order;
        worker.execute(()->{
            boolean ok=WatchRoutes.allowed(route,this::resolves);
            ui.post(()->{
                if(!current(token))return;
                if(!hasWindowFocus()){opening=false;return;}
                if(ok){
                    Intent launch=destination(route);
                    SkipService.stopWatching();
                    try{
                        startActivity(launch);
                        if(route.key==1)SkipService.selectFavorite();
                        // A category launch stays drawn until the vendor window covers it.
                        if(route.key==2){
                            SkipService.beginRoute(genre+2);leaving=true;
                            status.setText("正在打开"+CHANNEL_NAME[genre]+"…");
                            ui.postDelayed(leave,8000);
                        }else if(route.key>=3)finish();
                        else ui.postDelayed(unlock,750);
                        return;
                    }catch(RuntimeException changed){ SkipService.stopWatching(); }
                }
                opening=false;
                Toast.makeText(this,"入口暂不可用，已刷新",Toast.LENGTH_SHORT).show();
                discover();
            });
        });
    }
    @Override protected void onResume(){
        super.onResume();visible=true;opening=false;
        if(leaving){leaving=false;ui.removeCallbacks(leave);}
        SkipService.stopWatching();
        if(worker==null)worker=Executors.newSingleThreadExecutor(r->new Thread(r,"VideoShortcuts"));
        discover();
    }
    @Override protected void onPause(){
        visible=false;opening=false;order++;ui.removeCallbacks(unlock);super.onPause();
    }
    @Override protected void onStop(){
        if(leaving && !isFinishing()){ui.removeCallbacks(leave);finish();}
        if(worker!=null){worker.shutdownNow();worker=null;}
        super.onStop();
    }
    @Override protected void onDestroy(){
        getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        if(worker!=null){worker.shutdownNow();worker=null;}
        ui.removeCallbacksAndMessages(null);super.onDestroy();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(k==KeyEvent.KEYCODE_BACK){
            if(down && e.getRepeatCount()==0)exitToHome();
            return true;
        }
        if(k==KeyEvent.KEYCODE_DPAD_LEFT || k==KeyEvent.KEYCODE_DPAD_RIGHT){
            if(down && selected>=0)select(selected+(k==KeyEvent.KEYCODE_DPAD_LEFT?-1:1));return true;
        }
        if(k==KeyEvent.KEYCODE_DPAD_UP || k==KeyEvent.KEYCODE_DPAD_DOWN){
            if(down && e.getRepeatCount()==0 && !opening && selected>=0 && wanted==2){
                genre=(genre+CHANNEL_ID.length+(k==KeyEvent.KEYCODE_DPAD_DOWN?1:-1))%CHANNEL_ID.length;
                explain();items[selected].invalidate();
            }
            return true;
        }
        if(k==KeyEvent.KEYCODE_DPAD_CENTER || k==KeyEvent.KEYCODE_ENTER || k==KeyEvent.KEYCODE_NUMPAD_ENTER){
            if(down && e.getRepeatCount()==0)open(selected);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    private final class Scene extends View {
        final Bitmap coast;
        final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
        final Rect bounds=new Rect();
        Shader shade;
        Scene(Bitmap b){super(WatchHub.this);coast=b;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
            bounds.set(0,0,w,h);
            shade=new LinearGradient(0,0,w*.48f,h,new int[]{0x28000000,0x1c000000,0x04000000},null,Shader.TileMode.CLAMP);
        }
        @Override protected void onDraw(Canvas c){
            if(coast!=null && !coast.isRecycled()){paint.setShader(null);c.drawBitmap(coast,null,bounds,paint);}
            paint.setShader(shade);c.drawRect(bounds,paint);paint.setShader(null);
        }
    }
    private final class Item extends View {
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
        private final Path triangle=new Path();
        private final Path bookmark=new Path();
        private WatchRoutes.Entry entry;
        Item(int index){
            super(WatchHub.this);setFocusable(true);setFocusableInTouchMode(true);setClickable(true);
            setDefaultFocusHighlightEnabled(false);setVisibility(GONE);
            setOnClickListener(v->open(index));
            setOnFocusChangeListener((v,focused)->{
                TvTheme.scale(v,focused?TvTheme.SCALE:1f);
                if(focused && entry!=null){selected=index;wanted=entry.key;explain();}
                invalidate();
            });
            triangle.moveTo(-8,-14);triangle.lineTo(14,0);triangle.lineTo(-8,14);triangle.close();
            bookmark.moveTo(-25,-36);bookmark.lineTo(25,-36);bookmark.lineTo(25,36);bookmark.lineTo(0,18);
            bookmark.lineTo(-25,36);bookmark.close();
            pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setTypeface(Typeface.create(Typeface.SANS_SERIF,700,false));pen.setTextAlign(Paint.Align.CENTER);
        }
        @Override protected void onDraw(Canvas c){
            if(entry==null)return;
            boolean on=isFocused();int id=entry.key;
            float w=getWidth()/factor,h=getHeight()/factor,cx=w*.5f;
            c.save();c.scale(factor,factor);
            TvTheme.shadow(c,pen,w,h,TvTheme.RADIUS,on);
            pen.setColor(on?0xf5ffffff:0xdaf6faff);
            c.drawRoundRect(0,0,w,h,TvTheme.RADIUS,TvTheme.RADIUS,pen);
            TvTheme.finish(c,pen,w,h,TvTheme.RADIUS,on);
            pen.setStyle(Paint.Style.STROKE);
            c.save();c.translate(cx,h*.35f);
            float iconScale=h/246f;
            c.scale(iconScale,iconScale);
            pen.setColor(on?0xff243953:0xff344558);pen.setStrokeWidth(6);
            switch(id){
                case 0:
                    c.drawArc(-35,-35,35,35,-143,292,false,pen);
                    c.drawLine(-29,-20,-30,-38,pen);c.drawLine(-29,-20,-11,-21,pen);
                    c.drawLine(0,-19,0,1,pen);c.drawLine(0,1,15,10,pen);break;
                case 1:c.drawPath(bookmark,pen);break;
                case 2:
                    for(int y=0;y<2;y++)for(int x=0;x<2;x++)c.drawRoundRect(-33+39*x,-33+39*y,-6+39*x,-6+39*y,6,6,pen);break;
                case 3:
                    c.drawRoundRect(-42,-31,42,25,10,10,pen);c.drawLine(-15,38,15,38,pen);
                    pen.setStyle(Paint.Style.FILL);c.translate(0,-3);c.drawPath(triangle,pen);break;
                default:
                    for(int i=-1;i<=1;i++){c.drawLine(-12,24*i,34,24*i,pen);c.drawCircle(-34,24*i,2,pen);}break;
            }
            c.restore();pen.setStyle(Paint.Style.FILL);pen.setColor(on?0xff142033:0xff2d3948);
            pen.setTextSize(36);c.drawText(LABEL[id],cx,h*(id==2 && on?.715f:.785f),pen);
            if(id==2 && on){
                pen.setColor(0xff286282);pen.setTextSize(24);
                c.drawText("↑   "+CHANNEL_NAME[genre]+"   ↓",cx,h*.89f,pen);
            }
            c.restore();
        }
    }
}
