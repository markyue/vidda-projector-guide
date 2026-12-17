package tv.c3s.guide.home;
import tv.c3s.guide.display.UhdStage;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import tv.c3s.guide.forecast.CityBook;

/** D-pad first. The whole selector, including the city data, is released on exit. */
public final class Cities extends Activity {
    private static final int COLS=6, PAGE=36;
    private static final int WHITE=0xfff5fbff, SOFT=0xffbfd3e1, MINT=0xff86f5d6;
    private static final int AUTO=-2, DISABLE=-1;
    private int area=-1, page, preset;
    private int returnAt, index;
    private boolean painted, leaving;
    private float scale;
    private FrameLayout root;
    private CityBook book;
    private CityBook.City pinned;
    private final List<TextView> tiles=new ArrayList<>();
    private TextView auto,off,footer;
    private int px(float n){return Math.round(scale*n);}
    private TextView text(String caption,float x,float y,float w,float h,float size,
                          int color,boolean bold,int align){
        TextView v=new TextView(this);
        v.setTextSize(0,px(size));v.setTextColor(color);
        v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        v.setIncludeFontPadding(false);v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setGravity(Gravity.CENTER_VERTICAL|align);v.setText(caption);
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(px(w),px(h));
        p.leftMargin=px(x);p.topMargin=px(y);root.addView(v,p);
        return v;
    }
    private String summary(){
        if(preset==CityBook.NETWORK)return "按网络估算";
        if(preset==CityBook.OFF)return "天气已关闭";
        if(pinned==null)return "尚未选择";
        return pinned.area.equals(pinned.name)?pinned.name:pinned.area+"  ·  "+pinned.name;
    }
    private boolean active(int k){
        if(k==AUTO)return preset==CityBook.NETWORK;
        if(k==DISABLE)return preset==CityBook.OFF;
        if(pinned==null || book==null)return false;
        if(area<0)return pinned.area.equals(book.areas.get(k));
        return book.cities.get(area).get(k).key==preset;
    }
    private void decorate(TextView t,boolean focus,boolean selected){
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(px(21));
        bg.setColor(focus?WHITE:(selected?0x3639d9b0:0x16e8f5ff));
        bg.setStroke(px(selected?2:1),focus?WHITE:(selected?MINT:0x18ffffff));
        t.setBackground(bg);t.setTextColor(focus?0xff0d2234:selected?MINT:WHITE);
        t.setScaleX(focus?1.028f:1);t.setScaleY(focus?1.045f:1);
    }
    private TextView button(int k,String caption,float x,float y,float w,float h){
        boolean set=active(k);
        TextView t=text(caption+(set?"  ✓":""),x,y,w,h,31,WHITE,true,Gravity.CENTER);
        t.setFocusable(true);t.setFocusableInTouchMode(true);t.setClickable(true);
        t.setContentDescription(caption+(set?"，当前所选":""));
        t.setDefaultFocusHighlightEnabled(false);
        t.setOnFocusChangeListener((v,f)->{
            if(f){index=k;describe();}
            decorate(t,f,set);
        });
        t.setOnClickListener(v->{if(painted)select(k);});
        decorate(t,false,set);return t;
    }
    private void describe(){
        if(footer==null)return;
        String label;
        if(index==AUTO)label="按公网 IP 估算城市，网络出口可能与所在地不同";
        else if(index==DISABLE)label="关闭后不再请求天气，随时可以重新选择";
        else if(area<0)label="方向键选择省区或直辖市      确定进入      返回取消";
        else label="确定保存城市      返回上一级      仅使用城市中心的粗略网格";
        footer.setText(label);
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        scale=Math.min(getResources().getDisplayMetrics().widthPixels/1920f,
                       getResources().getDisplayMetrics().heightPixels/1080f);
        FrameLayout base=new FrameLayout(this);
        base.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xff173e50,0xff0e2238,0xff0d1427}));
        root=new FrameLayout(this);
        base.addView(root,new FrameLayout.LayoutParams(px(1920),px(1080),Gravity.CENTER));
        UhdStage stage=new UhdStage(this);
        stage.addView(base,new FrameLayout.LayoutParams(-1,-1));
        setContentView(stage);
        if(stage.active())getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
        preset=getIntent().getIntExtra("current",CityBook.ASK);
        text("选择天气城市",110,64,1000,88,61,WHITE,true,Gravity.START);
        new Thread(()->{
            CityBook result=null;
            try{result=CityBook.read(getAssets().open("cities.tsv"));}catch(Exception ignored){}
            final CityBook list=result;
            runOnUiThread(()->{
                if(isDestroyed() || isFinishing())return;
                book=list;pinned=list==null?null:list.get(preset);
                int pos=book==null || preset==CityBook.NETWORK?AUTO:preset==CityBook.OFF?DISABLE:
                    pinned==null?0:book.areas.indexOf(pinned.area);
                render(-1,pos);
            });
        },"City-list").start();
    }
    private int count(){
        if(book==null)return 0;
        return area<0?book.areas.size():book.cities.get(area).size();
    }
    private void render(int group,int desired){
        painted=false;area=group;
        if(desired>=count())desired=count()==0?AUTO:0;
        page=Math.max(0,desired)/PAGE;
        root.removeAllViews();tiles.clear();footer=null;
        text(area<0?"天气城市":"选择城市",110,58,920,88,63,WHITE,true,Gravity.START);
        text("当前    "+summary(),930,73,874,66,31,MINT,true,Gravity.END);
        if(area<0){
            auto=button(AUTO,"按网络估算",110,181,291,77);
            off=button(DISABLE,"关闭天气",418,181,259,77);
            text("也可以从下方选择固定城市",700,184,1106,72,29,SOFT,false,Gravity.END);
        }else{
            text("全部省区    /    "+book.areas.get(area),110,176,1280,78,35,SOFT,true,Gravity.START);
            text("返回可重选省区",1370,181,435,76,28,SOFT,false,Gravity.END);
        }
        int n=count();
        for(int i=0;i<Math.min(PAGE,n-PAGE*page);i++){
            int key=page*PAGE+i;
            String tag=area<0?book.areas.get(key):book.cities.get(area).get(key).name;
            tiles.add(button(key,tag,110+(i%6)*286,309+(i/6)*101,269,84));
        }
        if(book==null)text("本地城市名单不可用",110,470,1699,75,39,SOFT,false,Gravity.CENTER);
        if(n>PAGE)text((page+1)+" / "+((n+PAGE-1)/PAGE),1400,904,402,42,23,MINT,false,Gravity.END);
        footer=text("",110,963,1170,64,27,SOFT,false,Gravity.START);
        text("城市数据   Wikidata  ·  GeoNames",1202,964,602,64,24,0xffa8bdca,false,Gravity.END);
        painted=true;move(desired);
    }
    private void move(int k){
        if(k<0 && area>=0 || k>=count())return;
        if(k>=0 && k/PAGE!=page){render(area,k);return;}
        TextView item=k==AUTO?auto:k==DISABLE?off:tiles.get(k%PAGE);
        index=k;item.requestFocus();describe();
    }
    private void arrow(int key){
        int n=count();
        if(index<0){
            if(key==KeyEvent.KEYCODE_DPAD_RIGHT)move(DISABLE);
            else if(key==KeyEvent.KEYCODE_DPAD_LEFT)move(AUTO);
            else if(key==KeyEvent.KEYCODE_DPAD_DOWN && n>0)move(index==AUTO?0:Math.min(n-1,1));
            return;
        }
        switch(key){
            case KeyEvent.KEYCODE_DPAD_UP:
                if(index>=COLS)move(index-COLS);
                else if(area<0)move(index<=1?AUTO:DISABLE);
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if((index/COLS+1)*COLS<n)move(Math.min(index+COLS,n-1));
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT: if(index>0)move(index-1);break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if(index+1<n)move(index+1);break;
        }
    }
    private void choose(int code,String place){
        if(leaving)return;
        leaving=true;
        setResult(RESULT_OK,new Intent().putExtra("key",code).putExtra("name",place));finish();
    }
    private void select(int k){
        if(leaving)return;
        if(k==AUTO){choose(CityBook.NETWORK,"");return;}
        if(k==DISABLE){choose(CityBook.OFF,"");return;}
        if(book==null || k<0 || k>=count())return;
        if(area<0){
            returnAt=k;
            List<CityBook.City> local=book.cities.get(k);
            if(local.size()==1){CityBook.City c=local.get(0);choose(c.key,c.name);return;}
            int current=local.indexOf(pinned);
            render(k,Math.max(0,current));
        }else{
            CityBook.City c=book.cities.get(area).get(k);choose(c.key,c.name);
        }
    }
    private void back(){if(area>=0)render(-1,returnAt);else finish();}
    @Override public void onBackPressed(){back();}
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int key=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(key==KeyEvent.KEYCODE_BACK){if(down && e.getRepeatCount()==0)back();return true;}
        boolean ok=key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER;
        if(ok || (key>=19&&key<=22)){
            if(painted && down && !leaving){
                if(!ok)arrow(key);else if(e.getRepeatCount()==0)select(index);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
}
