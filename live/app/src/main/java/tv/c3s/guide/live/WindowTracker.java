package tv.c3s.guide.live;

/** Detect a frozen live playlist without additional requests or URL logging. */
final class WindowTracker {
    static final int KEEP=0, ENDED=1, FROZEN=2;
    int updates;
    long edge=-1, advancedAt, segmentMs=6000;
    void reset(){updates=0;edge=-1;advancedAt=0;segmentMs=6000;}
    int accept(long seq, int segments, long duration, boolean ended, long time) {
        if(ended)return ENDED;
        if(segments<=0||seq<0)return KEEP;
        long end=seq+segments;
        segmentMs=Math.max(1200,Math.min(20000,duration));
        if(edge!=end){
            if(edge!=-1 && end>edge)updates++;
            edge=end;advancedAt=time;
        }
        return KEEP;
    }
    int exhausted(long time,long bufferedMs) {
        // Wait for more than two target intervals. Do not abandon playable data.
        return edge>=0 && bufferedMs<1100 && time-advancedAt>Math.max(5500,2*segmentMs+1100)?FROZEN:KEEP;
    }
}
