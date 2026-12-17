package tv.c3s.guide.home;
import tv.c3s.guide.display.UhdStage;
import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.provider.Settings;
public final class Main extends Activity {
    private TextView state,note,pause,stop,autoExit,exitNote,returnHome;
    private SharedPreferences prefs;
    private TextView aerial;
    private float scale;
    private int px(int n){return Math.round(scale*n);}
    private int color(String s){return Color.parseColor(s);}
    private LinearLayout.LayoutParams box(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    private TextView label(String s,int size,String c,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(0,px(size));v.setTextColor(color(c));
        v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    private GradientDrawable bg(String hex,int r){
        GradientDrawable d=new GradientDrawable();d.setColor(color(hex));d.setCornerRadius(px(r));return d;
    }
    private TextView button(LinearLayout row,String name,Runnable action){
        TextView b=label(name,30,"#E9F0F5",true);
        StateListDrawable fill=new StateListDrawable();
        fill.addState(new int[]{android.R.attr.state_focused},bg("#83E6C2",19));
        fill.addState(new int[]{android.R.attr.state_pressed},bg("#60CDA6",19));
        fill.addState(new int[]{},bg("#253951",19));
        b.setBackground(fill);
        b.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused},{}},new int[]{color("#092524"),color("#F0F4F9")}));
        b.setDefaultFocusHighlightEnabled(false);b.setFilterTouchesWhenObscured(true);b.setFocusableInTouchMode(true);b.setFocusable(true);b.setClickable(true);b.setGravity(Gravity.CENTER);b.setOnClickListener(v->action.run());
        b.setOnFocusChangeListener((v,f)->v.animate().scaleX(f?1.04f:1).scaleY(f?1.04f:1).setDuration(120).start());
        LinearLayout.LayoutParams lp=box(0,px(108));lp.weight=1;lp.rightMargin=px(26);row.addView(b,lp);return b;
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void toggle(){
        if(SkipService.running==null){
            if(Startup.granted(this)){
                toast(Startup.refresh(this)?"正在请求系统重新连接":"请在系统无障碍设置中重新连接");
                return;
            }
            Intent it=new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            if(it.resolveActivity(getPackageManager())==null){toast("请在系统设置的无障碍服务中选择轻桌面");return;}
            try{startActivity(it);}catch(RuntimeException e){toast("请在系统设置中开启服务。");}
            return;
        }
        boolean active=!prefs.getBoolean("active",true);
        prefs.edit().putBoolean("active",active).apply();
        if(!active)SkipService.stopWatching();refresh();
    }
    private void remove(){
        if(SkipService.running==null){finish();return;}
        new android.app.AlertDialog.Builder(this).setTitle("关闭开屏助手的无障碍服务？")
            .setMessage("将撤销助手权限，同时关闭自动确认退出。再次使用需要重新授权。")
            .setNegativeButton("取消",null).setPositiveButton("关闭服务",(d,w)->{
                prefs.edit().putBoolean(ExitAgent.OPT,false).apply();
                SkipService.stopWatching();
                if(SkipService.running!=null)SkipService.running.disableSelf();
                state.postDelayed(this::refresh,650);
            }).show();
    }
    private void setExit(boolean on){
        if(on && (SkipService.running==null || !prefs.getBoolean("active",true))){
            toast("请先开启并运行助手");return;
        }
        prefs.edit().putBoolean(ExitAgent.OPT,on).apply();
        SkipService.stopWatching();
        refresh();
    }
    private void chooseExit(){
        if(prefs.getBoolean(ExitAgent.OPT,false)){setExit(false);return;}
        if(SkipService.running==null || !prefs.getBoolean("active",true)){
            toast("请先开启并运行助手，再开启自动确认退出");pause.requestFocus();return;
        }
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("开启自动确认退出？")
            .setMessage("短按返回后，助手只在支持的视频应用里点击明确的退出按钮。可能出现误判。\n\n"
                +"系统会把按键事件交给无障碍服务，可能包括其他应用的按键。助手只判断返回动作，其他按键会取消本次操作。按键照常传递，不保存、不上传。\n\n"
                +"可随时在这里单独关闭。")
            .setNegativeButton("暂不开启",null)
            .setPositiveButton("开启",(d,w)->setExit(true)).create();
        dialog.setOnShowListener(d->{
            android.widget.Button yes=dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
            yes.setFilterTouchesWhenObscured(true);
            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).requestFocus();
        });
        dialog.show();
    }
    private void refresh(){
        boolean bound=SkipService.running!=null,on=bound&&prefs.getBoolean("active",true);
        boolean authorized=!bound&&Startup.granted(this);
        boolean automatic=prefs.getBoolean(ExitAgent.OPT,false);
        state.setText(bound?(on?"正在运行":"已暂停"):(authorized?"等待连接":"服务未开启"));
        state.setTextColor(color(on?"#84E9C5":"#FFD998"));
        note.setText("开屏操作  "+prefs.getInt("sent",0)+" 次     ·     退出操作  "+prefs.getInt(ExitAgent.COUNT,0)+" 次");
        pause.setText(bound?(on?"暂停助手":"继续运行"):(authorized?"重新连接":"开启服务"));
        stop.setVisibility(bound?View.VISIBLE:View.GONE);
        autoExit.setText(automatic?"关闭自动确认":"开启自动确认");
        exitNote.setText(automatic?(on?"已开启":"随助手暂停"):"已关闭");
        exitNote.setTextColor(color(automatic&&on?"#84E9C5":"#B9CDDE"));
    }
    private final Runnable sync=new Runnable(){ public void run(){refresh();state.postDelayed(this,1600);} };
    @Override protected void onPause(){state.removeCallbacks(sync);super.onPause();}
    @Override protected void onResume(){super.onResume();SkipService.stopWatching();Startup.refresh(this);refresh();state.postDelayed(sync,780);}
    private LinearLayout line(LinearLayout stack,int height){
        LinearLayout r=new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(px(48),0,px(22),0);r.setBackground(bg("#20364B",27));
        LinearLayout.LayoutParams lp=box(-1,px(height));lp.rightMargin=px(26);
        stack.addView(r,lp);return r;
    }
    @Override protected void onCreate(Bundle s){
        super.onCreate(s);
        prefs=getSharedPreferences(SkipService.PREF,0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        scale=Math.min(getResources().getDisplayMetrics().widthPixels/1920f,getResources().getDisplayMetrics().heightPixels/1080f);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{color("#112D3B"),color("#111E31"),color("#0C1423")}));
        content.setPadding(px(144),px(77),px(118),px(56));
        UhdStage stage=new UhdStage(this);
        stage.addView(content,new LinearLayout.LayoutParams(-1,-1));
        setContentView(stage);
        if(stage.active())getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
        int full=LinearLayout.LayoutParams.MATCH_PARENT;
        content.addView(label("轻桌面     /     辅助功能",27,"#97B9C7",true),box(full,px(55)));
        content.addView(label("开屏助手",77,"#F4F8FB",true),box(full,px(124)));
        content.addView(label("应用启动时，识别清晰的关闭提示并尝试跳过广告。",33,"#C1D5E3",false),box(full,px(72)));
        content.addView(new Space(this),box(full,px(36)));
        LinearLayout summary=line(content,148);
        state=label("",43,"#7BE2BF",true);note=label("",31,"#CBDEEA",false);
        note.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);note.setPadding(0,0,px(24),0);
        summary.addView(state,new LinearLayout.LayoutParams(0,full,1));summary.addView(note,box(px(820),full));
        content.addView(new Space(this),box(full,px(25)));
        LinearLayout prompt=line(content,194);
        LinearLayout words=new LinearLayout(this);words.setOrientation(LinearLayout.VERTICAL);
        words.setGravity(Gravity.CENTER_VERTICAL);prompt.addView(words,box(px(900),full));
        words.addView(label("自动确认退出",42,"#F1F8FB",true),box(full,px(74)));
        words.addView(label("短按返回，出现应用退出提示时自动确认。",30,"#BED4E4",false),box(full,px(57)));
        exitNote=label("",30,"#BED4E4",true);exitNote.setGravity(Gravity.CENTER);
        prompt.addView(exitNote,box(px(226),full));
        autoExit=button(prompt,"开启自动确认",this::chooseExit);
        content.addView(new Space(this),box(full,px(48)));
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);content.addView(row,box(full,px(123)));
        returnHome=button(row,"返回桌面",this::finish);
        aerial=button(row,"",()->{
            boolean auto=!prefs.getBoolean(Aerial.PREF,true);
            prefs.edit().putBoolean(Aerial.PREF,auto).apply();
            aerial.setText(auto?"自动屏保 · 开":"自动屏保 · 关");
            toast(auto?"主页闲置 1 分钟后进入屏保":"已关闭自动播放，仍可在主页按返回进入屏保");
        });
        aerial.setText(prefs.getBoolean(Aerial.PREF,true)?"自动屏保 · 开":"自动屏保 · 关");
        button(row,"系统设置",()->{try{startActivity(new Intent(Settings.ACTION_SETTINGS));}catch(Exception ex){toast("系统设置无法打开");}});
        pause=button(row,"暂停助手",this::toggle);stop=button(row,"关闭服务",this::remove);
        content.addView(new Space(this),box(full,px(36)));
        content.addView(label("自动确认退出开启后，系统会向助手提供按键事件。按键照常传递。",28,"#A5BDCC",false),box(full,px(49)));
        content.addView(label("助手不联网，不保存按键、界面文字或画面。按返回离开。",28,"#A5BDCC",false),box(full,px(49)));
        refresh();
        if(SkipService.running!=null)autoExit.requestFocus();else pause.requestFocus();
    }
}
