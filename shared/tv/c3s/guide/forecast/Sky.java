package tv.c3s.guide.forecast;

import java.util.Locale;
import java.util.regex.Pattern;

/** Fixed, one-way summary. No address, coordinates, arbitrary link or image crosses the process boundary. */
public final class Sky {
    public static final String HOST = "tv.c3s.guide.home";
    public static final String PROVIDER = "tv.c3s.guide.weather";
    public static final String SERVICE = PROVIDER+".WeatherService";
    public static final int READ = 1, RESULT = 2;
    public static final long MIN = 60_000L, REFRESH = 45*MIN, KEEP = 120*MIN;
    public static final long RETRY = 10*MIN, INTERACTIVE_RETRY = MIN;
    public final String city;
    public final int temp, code, offset;
    public final long observed;
    public final boolean day;
    public final int[] lows, highs, forecast;
    private static final Pattern NAME=Pattern.compile("[\\p{L}\\p{M}][\\p{L}\\p{M}\\p{N} .’'·()（）-]{0,39}");

    private Sky(String name,long at,int utc,int t,int sky,boolean daylight,int[] lo,int[] hi,int[] codes) {
        city=name; observed=at; offset=utc;temp=t;code=sky;day=daylight;
        lows=lo;highs=hi;forecast=codes;
    }
    public static boolean nameAllowed(String s){return s!=null && NAME.matcher(s).matches();}
    public static boolean temperature(int t){return t>=-100 && t<=70;}
    public static boolean supported(int code){return word(code)!=null;}
    public static String word(int c){
        switch(c){
            case 0:return "晴";
            case 1:return "晴间多云";
            case 2:return "多云";
            case 3:return "阴";
            case 45:case 48:return "雾";
            case 51:case 53:case 55:return "细雨";
            case 56:case 57:case 66:case 67:return "冻雨";
            case 61:return "小雨";
            case 63:return "中雨";
            case 65:return "大雨";
            case 71:return "小雪";
            case 73:return "中雪";
            case 75:return "大雪";
            case 77:return "雪粒";
            case 80:case 81:case 82:return "阵雨";
            case 85:case 86:return "阵雪";
            case 95:return "雷雨";
            case 96:case 99:return "雷雨冰雹";
            default:return null;
        }
    }

    public static Sky of(String name,long at,int utc,int t,int sky,int daylight,int[] lo,int[] hi,int[] codes){
        if(!nameAllowed(name) || at<946684800000L || at>4102444800000L ||
            !temperature(t) || !supported(sky) || (daylight!=0 && daylight!=1) ||
            utc< -43200 || utc>50400 || lo==null || hi==null || codes==null ||
            lo.length!=3 || hi.length!=3 || codes.length!=3)return null;
        for(int i=0;i<3;i++)if(!temperature(lo[i]) || !temperature(hi[i]) ||
                lo[i]>hi[i] || !supported(codes[i]))return null;
        return new Sky(name,at,utc,t,sky,daylight==1,lo.clone(),hi.clone(),codes.clone());
    }
    private long date(long ms){return Math.floorDiv(ms/1000L+offset,86400);}
    public boolean usable(long now){
        long age=now-observed;
        return age>=-5*MIN && age<KEEP && date(observed)==date(now);
    }
    public String localTime(){
        int seconds=(int)Math.floorMod(observed/1000L+offset,86400L);
        return String.format(Locale.ROOT,"%02d:%02d",seconds/3600,seconds/60%60);
    }
    public String encode(){
        StringBuilder out=new StringBuilder("1|").append(city).append('|').append(observed)
            .append('|').append(offset).append('|').append(temp).append('|').append(code).append('|').append(day?1:0);
        for(int i=0;i<3;i++)out.append('|').append(lows[i]).append('|').append(highs[i]).append('|').append(forecast[i]);
        return out.toString();
    }
    public static Sky read(String value,long now){
        if(value==null || value.length()>224)return null;
        String[] fields=value.split("\\|",-1);
        if(fields.length!=16 || !"1".equals(fields[0]))return null;
        try{
            int[] lo=new int[3],hi=new int[3],codes=new int[3];
            for(int i=0;i<3;i++){
                lo[i]=Integer.parseInt(fields[i*3+7]);
                hi[i]=Integer.parseInt(fields[i*3+8]);
                codes[i]=Integer.parseInt(fields[i*3+9]);
            }
            Sky s=of(fields[1],Long.parseLong(fields[2]),Integer.parseInt(fields[3]),Integer.parseInt(fields[4]),
                Integer.parseInt(fields[5]),Integer.parseInt(fields[6]),lo,hi,codes);
            return s!=null && s.usable(now)?s:null;
        }catch(NumberFormatException bad){return null;}
    }
    public static long until(long now,long fetched,long tried,Sky current,boolean manual) {
        if(current!=null && current.usable(now) && fetched>0 && fetched<=now && now-fetched<REFRESH)
            return REFRESH-(now-fetched);
        long limit=manual?INTERACTIVE_RETRY:RETRY;
        return tried>0 && tried<=now && now-tried<limit?limit-(now-tried):0L;
    }
}
