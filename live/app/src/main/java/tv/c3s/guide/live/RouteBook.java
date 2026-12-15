package tv.c3s.guide.live;

import java.util.*;

/** In memory, scoped to the current Android network. No location or network names. */
final class RouteBook {
    static final long EXPIRE=300000L;
    private static final class Result {
        int first,failures,stalls;
        long penaltyUntil;
        void expire(long time){if(time>=penaltyUntil){failures=stalls=0;}}
        void seen(int ms){
            first=first==0?ms:(first*2+ms)/3;
            failures=0;
        }
        int penalty(long now,boolean exact){
            expire(now);
            int latency=first==0?0:Math.min(1700,Math.max(0,first-600));
            return latency+(failures>=(exact?1:2)?8000:failures*350)+(stalls>=(exact?1:3)?3000:stalls*200);
        }
    }
    private final Map<String,Result> groups=new HashMap<>(), urls=new HashMap<>();
    private final Set<String> slow=new HashSet<>();
    private static String group(String url){
        int start=url.indexOf("://");
        int end=start<0?-1:url.indexOf('/',start+3);
        return end<0?url:url.substring(0,end);
    }
    private Result item(String u){return urls.computeIfAbsent(u,k->new Result());}
    private Result provider(String u){return groups.computeIfAbsent(group(u),k->new Result());}
    boolean hadStall(String url){return slow.contains(url);}
    void seen(String url,long ms){
        int sample=(int)Math.min(12000,Math.max(1,ms));
        item(url).seen(sample);provider(url).seen(sample);
    }
    void failure(String url,long now,boolean permanent){
        Result exact=item(url);exact.expire(now);exact.failures++;exact.penaltyUntil=now+EXPIRE;
        if(permanent)return;
        Result host=provider(url);host.expire(now);host.failures++;host.penaltyUntil=now+90000L;
    }
    void stalled(String url,long now){
        slow.add(url);
        Result exact=item(url);exact.expire(now);exact.stalls++;exact.penaltyUntil=now+EXPIRE;
        Result host=provider(url);host.expire(now);host.stalls++;host.penaltyUntil=now+90000;
    }
    int cost(String url,long now){
        return item(url).penalty(now,true)+provider(url).penalty(now,false)/2;
    }
    List<String> order(List<String> original,long now){
        if(original.size()<2)return original;
        ArrayList<String> next=new ArrayList<>(original);
        Map<String,Integer> scores=new HashMap<>();
        for(int i=0;i<original.size();i++){
            String u=original.get(i);
            // Prefer the higher-quality channel when both options start quickly.
            scores.put(u,cost(u,now)+i*850);
        }
        next.sort(Comparator.comparingInt(scores::get));
        return next;
    }
    void clear(){groups.clear();urls.clear();slow.clear();}
}
