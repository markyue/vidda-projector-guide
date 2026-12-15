package tv.c3s.guide.home;

/** Reserve request slots using actual window capture time, independently of
 * app events and node traversal. No persistent work or content is retained. */
final class CapturePace {
    private static final long GAP=490;
    private long after;
    long waitMs(long now){return Math.max(0,after-now);}
    void sent(long now){after=Math.max(after,now+GAP);}
    void limited(long now){after=Math.max(after,now+660);}
    long next(long time,long lastScan){
        return Math.max(25,Math.max(waitMs(time),lastScan+355-time));
    }
}
