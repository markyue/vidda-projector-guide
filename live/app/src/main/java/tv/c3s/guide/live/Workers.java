package tv.c3s.guide.live;

import java.util.concurrent.*;

/** No threads at rest. A short burst of key presses reuses the same worker. */
final class Workers {
    static ExecutorService serial(){
        return new ThreadPoolExecutor(0,1,8L,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    }
    private Workers(){}
}
