package tv.c3s.guide.home;

/** Same window and same instruction twice. Contains no screen data. */
final class Repeat {
    private int window=-1, signal;
    private long at;
    void clear(){window=-1;signal=0;at=0;}
    boolean waiting(int id,long now){return id==window && id>=0 && now>=at && now-at<1700;}
    boolean confirm(int id,int token,long now) {
        if(id<0 || token<=0 || now<0){clear();return false;}
        if(id==window && token==signal && now>=at){
            long delta=now-at;
            if(delta<295)return false;
            if(delta<1700){clear();return true;}
        }
        window=id;signal=token;at=now;
        return false;
    }
}
