package tv.c3s.guide.live;

import java.util.Locale;

/** Segment bitrate includes multiplexed audio and container overhead, not download speed. */
final class StreamStats {
    private final long[] bytes=new long[4],durations=new long[4];
    private int next,framesAt=-1;
    private long when;
    int fps,nominal;
    boolean timed;
    void reset(){
        java.util.Arrays.fill(bytes,0);java.util.Arrays.fill(durations,0);
        fps=nominal=next=0;framesAt=-1;timed=false;
    }
    void add(long size,long start,long end){
        if(size<=0||start<0||end<=start||end-start>90000)return;
        bytes[next]=size;durations[next]=end-start;
        next=(next+1)%bytes.length;
    }
    int rate(){
        long b=0,t=0;
        for(int i=0;i<bytes.length;i++){b+=bytes[i];t+=durations[i];}
        return t==0?0:(int)(b*8/t);
    }
    void frames(int count,long at,boolean playing){
        if(!playing){framesAt=-1;return;}
        if(framesAt!=-1 && framesAt<=count && at-when<1700)return;
        if(framesAt>=0 && count>framesAt && at>when){
            int value=(int)Math.round(1000.0*(count-framesAt)/(at-when));
            if(value>0&&value<150)fps=value;
        }
        framesAt=count;when=at;
    }
    static String audio(int n){
        switch(n){
            case 1:return "单声道";
            case 2:return "双声道";
            case 6:return "6 声道";
            case 8:return "8 声道";
            default:return n>0?n+" 声道":"声道待识别";
        }
    }
    static String mega(int kbps){
        return kbps>0?String.format(Locale.ROOT,"%.1f Mbps",kbps/1000.0):"正在测量";
    }
    static String seconds(long ms){
        return ms<0||ms>86400000L?"未知":String.format(Locale.ROOT,"%.1f 秒",ms/1000.0);
    }
}
