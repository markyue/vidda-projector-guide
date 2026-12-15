package tv.c3s.guide.live;

/** Bound startup and recovery separately. Never loop on a missing/paid channel. */
final class TunePolicy {
    static final long START_TIMEOUT=8200, STALL_TIMEOUT=9500, HEALTHY_AFTER=30000;
    static final int ZAP_MS=85;
    static int next(int count, int start, int attempts, boolean permanent){
        int limit=Math.min(4,Math.max(permanent ? 1 : 2, count));
        if(attempts>=limit || count<1)return -1;
        return (start+attempts)%count;
    }
    static long delay(int count,int attempts) {
        return count>attempts?170:Math.min(2000,attempts*650L);
    }
    private TunePolicy(){}
}
