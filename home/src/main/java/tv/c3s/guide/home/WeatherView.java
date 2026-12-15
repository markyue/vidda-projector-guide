package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.view.View;
import tv.c3s.guide.forecast.Sky;
import tv.c3s.guide.forecast.CityBook;

/** A single inline header. Opening the forecast uses the space next to the clock. */
final class WeatherView extends View {
    private static final Typeface THIN=Typeface.create("sans-serif-light",Typeface.NORMAL);
    private static final Typeface MEDIUM=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private static final String[] DAYS={"今天","明天","后天"};
    private final TextPaint ink=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint shape=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SkyMark icon=new SkyMark();
    private final String[] low=new String[3],high=new String[3];
    private Sky reading;
    private boolean expanded,waiting,initialized;
    private String temp="",label="",stamp="",access="",detail="";
    private float width,separator;
    private int mode;
    private String chosen="";
    WeatherView(Context c){
        super(c);setFocusable(true);setClickable(true);setDefaultFocusHighlightEnabled(false);
        ink.setShadowLayer(6,0,2,0x45000000);
        display(null,true);
    }
    private float type(float size,Typeface face,String s){
        ink.setTypeface(face);ink.setTextSize(size);return ink.measureText(s);
    }
    private String location(String city,String suffix,float max){
        if(type(28,Typeface.DEFAULT,city+suffix)<=max)return city+suffix;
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
            width=Math.max(162,77+type(33,MEDIUM,temp));
            access=temp+"，"+label+"，按确定选择城市";
            detail=access;stamp="按确定选择城市";
        }else{
            temp=data.temp+"°";
            float tempWidth=type(72,THIN,temp);
            label=location(data.city,"  ·  "+Sky.word(data.code),336);
            width=Math.max(78+tempWidth,ink.measureText(label));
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
        separator=Math.min(432,Math.max(298,width+96));
        setContentDescription(expanded?detail:access);invalidate();
    }
    void expand(boolean open){
        if(expanded==open)return;
        expanded=open;setContentDescription(expanded?detail:access);invalidate();
    }
    private void text(Canvas c,String s,float x,float baseline,float size,int color,Typeface face,Paint.Align align){
        ink.setTextAlign(align);ink.setTextSize(size);ink.setTypeface(face);ink.setColor(color);
        c.drawText(s,x,baseline,ink);
    }
    private void line(Canvas c,float x,float y,float w,float h,int color){
        shape.setColor(color);c.drawRoundRect(x,y,x+w,y+h,2,2,shape);
    }
    @Override protected void onDraw(Canvas c){
        c.save();c.scale(getWidth()/1036f,getHeight()/218f);
        line(c,3,24,2,124,0x52ffffff);
        final int white=0xfff9fbff;
        final Paint.Align left=Paint.Align.LEFT,right=Paint.Align.RIGHT;
        if(reading==null){
            icon.draw(c,-1,true,81,61,58);
            text(c,temp,128,73,33,0xf5ffffff,MEDIUM,left);
            text(c,label,50,142,27,0xe5e8f3ff,Typeface.DEFAULT,left);
        }else{
            icon.draw(c,reading.code,reading.day,84,61,68);
            text(c,temp,128,86,72,white,THIN,left);
            text(c,label,50,143,28,0xf2f5f9ff,Typeface.DEFAULT,left);
        }
        if(isFocused())line(c,50,161,width,4,0xf2ffffff);
        if(expanded){
            line(c,separator,24,2,124,0x52ffffff);
            if(reading!=null){
                float pitch=Math.min(223,(1036-separator-12)/3);
                for(int i=0;i<3;i++){
                    float center=separator+(i+.5f)*pitch;
                    icon.draw(c,reading.forecast[i],true,center-40,62,49);
                    text(c,DAYS[i],center+3,73,29,white,MEDIUM,left);
                    float size=high[i].length()+low[i].length()>7?25:30;
                    text(c,high[i],center-8,142,size,white,MEDIUM,right);
                    text(c,low[i],center+9,142,size,0xd9e2eeff,Typeface.DEFAULT,left);
                }
            }else text(c,detail,separator+48,95,30,white,Typeface.DEFAULT,left);
            text(c,stamp,50,201,22,0xe5e7f0ff,Typeface.DEFAULT,left);
            text(c,"确定  ·  切换城市",1000,201,24,0xffb8ffe9,MEDIUM,right);
        }
        c.restore();
    }
}
