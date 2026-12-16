package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.view.View;
import android.widget.TextView;
import tv.c3s.guide.forecast.Sky;
import tv.c3s.guide.forecast.CityBook;

/** A single inline header. Opening the forecast uses the space next to the clock. */
final class WeatherView extends View {
    private static final Typeface TEMPERATURE=Typeface.create(Typeface.SANS_SERIF,500,false);
    private final Typeface MEDIUM;
    private static final String[] DAYS={"今天","明天","后天"};
    private final TextPaint ink=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final SkyMark icon=new SkyMark();
    private final String[] low=new String[3],high=new String[3];
    private Sky reading;
    private boolean expanded,waiting,initialized;
    private String temp="",label="",stamp="",access="",detail="";
    private float width,tempWidth;
    private String compact="",hint="";
    private TextView day;
    private int mode;
    private String chosen="";
    WeatherView(Context c){
        super(c);MEDIUM=UiFont.medium(c);setFocusable(true);setClickable(true);setDefaultFocusHighlightEnabled(false);
        ink.setShadowLayer(7,0,2,0x94000000);
        display(null,true);
    }
    private HeaderGlass glass;
    void bind(HeaderGlass view,TextView date){
        glass=view;day=date;positionDay();
    }
    boolean glassVisible(){return isFocused() || expanded;}
    float glassRight(){return expanded?1060:584;}
    float glassBottom(){return expanded?232:160;}
    // Advance the date by the measured width of the temperature, including
    // a possible minus sign. No relayout while focusing or opening details.
    private void positionDay(){
        if(day!=null && getWidth()>0)day.setTranslationX(tempWidth*getWidth()/988f);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){positionDay();}
    void refresh(){
        if(glass!=null)glass.invalidate();
        setContentDescription((expanded?detail:access)+"，左键调整时钟字体");
        invalidate();
    }
    private float type(float size,Typeface face,String s){
        ink.setTypeface(face);ink.setTextSize(size);return ink.measureText(s);
    }
    private String location(String city,String suffix,float max){
        if(type(25,Typeface.DEFAULT,city+suffix)<=max)return city+suffix;
        int end=city.length();
        while(end>0){
            end=city.offsetByCodePoints(end,-1);
            String compact=city.substring(0,end).trim()+"…"+suffix;
            if(ink.measureText(compact)<=max)return compact;
        }
        return suffix.trim();
    }
    boolean hasData(){return reading!=null;}
    void update(Sky data,boolean busy,int key,String name){
        if(key!=mode || !chosen.equals(name))initialized=false;
        mode=key;chosen=name;display(data,busy);
    }
    void display(Sky data,boolean busy){
        if(initialized && reading==data && (waiting==busy || data!=null))return;
        initialized=true;reading=data;waiting=busy;
        if(data==null){
            temp=mode==CityBook.OFF?"天气已关":mode==0?"选择城市":mode==CityBook.NETWORK?"网络定位":chosen;
            label=mode==0?"天气":mode==CityBook.OFF?"按确定开启":busy?"正在获取天气":"稍后自动重试";
            TextPaint title=ink;
            title.setTextSize(33);title.setTypeface(MEDIUM);
            temp=android.text.TextUtils.ellipsize(temp,title,258,android.text.TextUtils.TruncateAt.END).toString();
            compact=mode==CityBook.OFF?"天气已关":mode==CityBook.ASK?"选择城市":
                    busy?"正在获取天气":"暂时无法更新";
            width=type(23,MEDIUM,compact);
            hint="← 时钟字体     确定  选城";
            access=temp+"，"+label+"，按确定选择城市";
            detail=access;stamp="按确定选择城市";
        }else{
            temp=data.temp+"°";
            String suffix="  ·  "+Sky.word(data.code);
            label=location(data.city,suffix,336);
            width=ink.measureText(label);
            compact=width<=225?label:location(data.city,suffix,225);
            hint="← 时钟字体     确定  预报";
            stamp=data.localTime()+" 当地实况    ·    Open-Meteo"+(mode==CityBook.NETWORK?"    ·    IPWhois":"");
            String description=data.city+"，"+data.temp+"摄氏度，"+Sky.word(data.code);
            access=description+"，按确定查看三天预报";
            for(int i=0;i<3;i++){
                low[i]=data.lows[i]+"°";high[i]=data.highs[i]+"°";
                description+="。"+DAYS[i]+Sky.word(data.forecast[i])+
                    "，最低"+data.lows[i]+"度，最高"+data.highs[i]+"度";
            }
            detail=description+"。再次按确定切换城市";
        }
        tempWidth=data==null?type(28,MEDIUM,"天气"):type(38,TEMPERATURE,temp);
        positionDay();
        refresh();
    }
    void expand(boolean open){
        if(expanded==open)return;
        expanded=open;refresh();
    }
    private void text(Canvas c,String s,float x,float baseline,float size,int color,Typeface face,Paint.Align align){
        ink.setTextAlign(align);ink.setTextSize(size);ink.setTypeface(face);ink.setColor(color);
        c.drawText(s,x,baseline,ink);
    }
    @Override protected void onDraw(Canvas c){
        c.save();c.scale(getWidth()/988f,getHeight()/192f);
        final int white=0xfffbfdff;
        final Paint.Align left=Paint.Align.LEFT,right=Paint.Align.RIGHT;
        if(reading==null){
            icon.draw(c,-1,true,167,40,42);
            text(c,"天气",193,51,28,white,MEDIUM,left);
        }else{
            icon.draw(c,reading.code,reading.day,167,40,43);
            text(c,temp,193,54,38,white,TEMPERATURE,left);
        }
        if(expanded){
            if(reading!=null){
                text(c,label,12,107,25,white,Typeface.DEFAULT,left);
                for(int i=0;i<3;i++){
                    float center=550+i*167;
                    icon.draw(c,reading.forecast[i],true,center-36,43,42);
                    text(c,DAYS[i],center,53,26,white,MEDIUM,left);
                    float size=high[i].length()+low[i].length()>7?23:27;
                    text(c,high[i],center-8,107,size,white,MEDIUM,right);
                    text(c,low[i],center+8,107,size,0xdde2eeff,Typeface.DEFAULT,left);
                }
            }else text(c,detail,12,107,25,white,Typeface.DEFAULT,left);
            text(c,stamp,12,163,21,0xe5e7f0ff,Typeface.DEFAULT,left);
            text(c,"确定  切换城市",950,163,23,0xffc1feeb,MEDIUM,right);
        }else if(isFocused()){
            text(c,compact,12,96,23,white,Typeface.DEFAULT,left);
            text(c,hint,480,96,21,0xffe1efff,MEDIUM,right);
        }
        c.restore();
    }
}
