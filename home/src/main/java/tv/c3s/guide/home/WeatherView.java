package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.view.View;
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
    private String condition="";
    private float width;
    private int mode;
    private String chosen="";
    WeatherView(Context c){
        super(c);MEDIUM=UiFont.medium(c);setFocusable(true);setClickable(true);setDefaultFocusHighlightEnabled(false);
        ink.setShadowLayer(7,0,2,0x94000000);
        display(null,true);
    }
    void refresh(){
        setContentDescription(expanded?detail:access);invalidate();
    }
    private float type(float size,Typeface face,String s){
        ink.setTypeface(face);ink.setTextSize(size);return ink.measureText(s);
    }
    private String location(String city,String suffix,float max){
        if(type(32,Typeface.DEFAULT,city+suffix)<=max)return city+suffix;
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
        condition=data==null?"":Sky.word(data.code);
        if(data==null){
            temp=mode==CityBook.OFF?"天气已关":mode==0?"选择城市":mode==CityBook.NETWORK?"网络定位":chosen;
            label=mode==0?"天气":mode==CityBook.OFF?"已关闭":busy?"正在获取天气":"稍后自动重试";
            TextPaint title=ink;
            title.setTextSize(33);title.setTypeface(MEDIUM);
            temp=android.text.TextUtils.ellipsize(temp,title,258,android.text.TextUtils.TruncateAt.END).toString();
            access=temp+"，"+label;
            detail=access;stamp="";
        }else{
            temp=data.temp+"°";
            String suffix="";
            label=location(data.city,suffix,336);width=ink.measureText(label);
            stamp=data.localTime()+"  ·  Open-Meteo"+(mode==CityBook.NETWORK?"    ·    IPWhois":"");
            String description=data.city+"，"+data.temp+"摄氏度，"+Sky.word(data.code);
            access=description;
            for(int i=0;i<3;i++){
                low[i]=data.lows[i]+"°";high[i]=data.highs[i]+"°";
                description+="。"+DAYS[i]+Sky.word(data.forecast[i])+
                    "，最低"+data.lows[i]+"度，最高"+data.highs[i]+"度";
            }
            detail=description;
        }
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
        c.save();c.scale(getWidth()/990f,getHeight()/450f);
        final int white=TvTheme.TEXT;
        final Paint.Align left=Paint.Align.LEFT,right=Paint.Align.RIGHT;
        icon.draw(c,reading==null?-1:reading.code,reading==null || reading.day,334,56,TvTheme.ICON);
        text(c,reading==null?"天气":temp,382,reading==null?70:77,reading==null?38:TvTheme.TEMP,white,TEMPERATURE,left);
        if(reading!=null)text(c,condition,307,157,TvTheme.DATE,0xd4e8eef9,MEDIUM,left);
        if(expanded){
            if(reading!=null){
                text(c,label,7,252,30,white,MEDIUM,left);
                text(c,stamp,7,309,24,TvTheme.MUTED,Typeface.DEFAULT,left);
                for(int i=0;i<3;i++){
                    float center=469+i*190;
                    icon.draw(c,reading.forecast[i],true,center-42,240,50);
                    text(c,DAYS[i],center,250,28,white,MEDIUM,left);
                    float size=high[i].length()+low[i].length()>7?26:32;
                    text(c,high[i],center-8,314,size,white,MEDIUM,right);
                    text(c,low[i],center+8,314,size,TvTheme.MUTED,Typeface.DEFAULT,left);
                }
            }else text(c,detail,8,254,28,white,Typeface.DEFAULT,left);
        }
        c.restore();
    }
}
