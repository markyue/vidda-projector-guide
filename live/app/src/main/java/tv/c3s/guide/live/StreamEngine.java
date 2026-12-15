package tv.c3s.guide.live;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.SurfaceView;
import androidx.media3.common.*;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.hls.HlsManifest;
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist;
import androidx.media3.exoplayer.source.LoadEventInfo;
import androidx.media3.exoplayer.source.MediaLoadData;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import java.util.*;

/** One decoder path for the whole foreground session. Nothing runs after close(). */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class StreamEngine implements Player.Listener, AnalyticsListener {
    interface Screen {
        void update();
        void resize(VideoSize size);
        void firstPicture(Catalog.Channel c);
    }
    static final int START=0, LIVE=1, BUFFER=2, RETRY=3, FAIL=4, PAUSED=5;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final Screen screen;
    private final Networks.Session network;
    private long attemptMedia;
    private final Runnable noManifest=()->{
        if(active()&&!this.picture && attemptMedia==0 && this.variants==0)failed("NO_MANIFEST",false);
    };
    private final ExoPlayer player;
    private final HlsMediaSource.Factory hls;
    private final ProgressiveMediaSource.Factory other;
    private final Timeline.Window window=new Timeline.Window();
    private Catalog.Channel current;
    private List<String> routes=Collections.emptyList();
    final StreamStats stats=new StreamStats();
    private long fpsStart;
    private int recentStalls;
    private long firstStallAt;
    private int line, original, attempts, serial;
    private boolean closed, picture, progressive,retryPending;
    boolean fast;
    private long start, attemptStart, goodSince, bufferSince;
    private int previousFrames=-1;
    private final WindowTracker windowStats=new WindowTracker();
    private long mediaBytes,mediaMs,firstMedia,firstBytesTime;
    private int segments,variants;
    private boolean closedPlaylist;
    int status=START;
    String quality="", error="";
    private String codec="-", audio="-";
    private int errors, stalls, underruns, dropped, plays, recoveries, rendered;
    private long first=-1, ready=-1, stallMs, totalFirst=-1;
    private static long now(){return SystemClock.elapsedRealtime();}
    private final Runnable startup=()->failed("START_TIMEOUT",false);
    private final Runnable stuck=()->failed("BUFFER_TIMEOUT",false);
    private final Runnable retry=this::startMedia;
    private final Runnable heartbeat=new Runnable(){
        @Override public void run(){
            if(closed || !picture || status==FAIL || status==RETRY) return;
            if(player.isPlaying()){
                sampleFrames();
                if(windowStats.exhausted(now(),player.getTotalBufferedDuration())==WindowTracker.FROZEN){
                    failed("LIVE_STALE",true);return;
                }
                DecoderCounters video=player.getVideoDecoderCounters();
                if(video!=null){
                    video.ensureUpdated();
                    if(video.renderedOutputBufferCount>0 && previousFrames==video.renderedOutputBufferCount){
                        failed("FROZEN",false);return;
                    }
                    previousFrames=video.renderedOutputBufferCount;
                }
                if(goodSince!=0 && now()-goodSince>TunePolicy.HEALTHY_AFTER){
                    attempts=1;original=line;
                }
            }else previousFrames=-1;
            h.postDelayed(this,7000);
        }
    };
    StreamEngine(Context ctx, SurfaceView surface, Screen host, boolean silent,Networks.Session path){
        network=path;screen=host;
        DefaultHttpDataSource.Factory web=new DefaultHttpDataSource.Factory()
                .setUserAgent("C3S-Live/1.0.0 (Android TV)").setConnectTimeoutMs(3700)
                .setReadTimeoutMs(5200).setAllowCrossProtocolRedirects(false);
        DefaultLoadErrorHandlingPolicy policy=new DefaultLoadErrorHandlingPolicy(1);
        hls=new HlsMediaSource.Factory(web).setAllowChunklessPreparation(true).setLoadErrorHandlingPolicy(policy);
        other=new ProgressiveMediaSource.Factory(web).setLoadErrorHandlingPolicy(policy);
        DefaultLoadControl buffers=new DefaultLoadControl.Builder()
                .setBufferDurationsMs(5500,18000,780,2100)
                .setBackBuffer(0,false).setTargetBufferBytes(12*1024*1024)
                .setPrioritizeTimeOverSizeThresholds(true).build();
        DefaultRenderersFactory renderers=new DefaultRenderersFactory(ctx).setEnableDecoderFallback(true);
        player=new ExoPlayer.Builder(ctx,renderers,hls)
                .setUseLazyPreparation(false).setLoadControl(buffers)
                .setAudioAttributes(AudioAttributes.DEFAULT,true)
                .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
                .build();
        if(silent)player.setVolume(0f);
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setMaxVideoSize(3840,2160).setMaxVideoFrameRate(60)
                .setViewportSize(3840,2160,true)
                .setPreferredAudioLanguages("zh","zho").setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).build());
        player.setVideoSurfaceView(surface);
        player.addListener(this);player.addAnalyticsListener(this);
    }
    void tune(Catalog.Channel c,long requested){
        if(closed)return;
        current=c;
        routes=network.book.order(c.urls,now());
        line=original=0;
        attempts=recentStalls=0;firstStallAt=0;
        start=requested;first=ready=totalFirst=-1;stalls=errors=dropped=underruns=rendered=recoveries=0;
        stallMs=bufferSince=0;error="";quality="";codec=audio="-";
        progressive=false;firstMedia=firstBytesTime=-1;segments=variants=0;mediaBytes=mediaMs=0;
        startMedia();
    }
    void pathChanged(){
        if(!closed&&current!=null&&status==FAIL)tune(current,now());
    }
    private void startMedia(){
        if(closed)return;
        h.removeCallbacksAndMessages(null);retryPending=false;
        picture=false;attemptStart=now();previousFrames=-1;
        windowStats.reset();closedPlaylist=false;
        stats.reset();fpsStart=0;
        codec=audio="-";quality="";
        attempts++;plays++;serial++;attemptMedia=0;variants=0;
        String url=routes.get(line);
        String path=android.net.Uri.parse(url).getLastPathSegment();
        String tail=path==null?"":path.toLowerCase(Locale.ROOT);
        boolean flat=progressive || tail.endsWith(".ts") || tail.endsWith(".mp4") || tail.endsWith(".flv");
        MediaItem.Builder builder=new MediaItem.Builder().setMediaId("s"+serial).setUri(url);
        // LiveWindowSource checks the actual timeline and excludes VOD and low-latency streams.
        boolean tuned=!flat;
        boolean near=fast && attempts==1 && !network.book.hadStall(url);
        if(tuned){
            builder.setLiveConfiguration(new MediaItem.LiveConfiguration.Builder()
                .setTargetOffsetMs(near?11500:22000).setMinPlaybackSpeed(1f).setMaxPlaybackSpeed(1f).build());
        }
        MediaItem item=builder.build();
        MediaSource source=(flat?other:hls).createMediaSource(item);
        if(tuned)source=new LiveWindowSource(source,near);
        status=attempts>1?RETRY:START;
        bufferSince=goodSince=0;
        screen.update();
        // Replacing the source cancels previous playlist/segment loads. No standby player.
        player.setMediaSource(source,true);
        player.prepare();player.play();
        h.postDelayed(startup,TunePolicy.START_TIMEOUT);
        if(routes.size()>1 && attempts==1 && !flat)h.postDelayed(noManifest,1700L);
    }
    private boolean active(){
        return !closed && current!=null && status!=FAIL && !retryPending;
    }
    private boolean here(EventTime t) {
        return active() && !t.timeline.isEmpty() && t.windowIndex>=0 && t.windowIndex<t.timeline.getWindowCount()
            && ("s"+serial).equals(t.timeline.getWindow(t.windowIndex,window).mediaItem.mediaId);
    }
    @Override public void onTimelineChanged(Timeline timeline,int reason){
        if(!active() || timeline.isEmpty() || reason!=Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)return;
        MediaItem media=player.getCurrentMediaItem();
        if(media==null || !media.mediaId.equals("s"+serial))return;
        Object top=player.getCurrentManifest();
        if(!(top instanceof HlsManifest))return;
        HlsManifest manifest=(HlsManifest)top;
        HlsMediaPlaylist list=manifest.mediaPlaylist;
        variants=Math.max(variants,manifest.multivariantPlaylist.variants.size());
        stats.timed=list.hasProgramDateTime;
        if(manifest.multivariantPlaylist.variants.size()==1)
            stats.nominal=Math.max(0,manifest.multivariantPlaylist.variants.get(0).format.bitrate/1000);
        closedPlaylist=windowStats.accept(list.mediaSequence,list.segments.size(),list.targetDurationUs/1000L,
                list.hasEndTag,now())==WindowTracker.ENDED;
        if(closedPlaylist){
            int seq=serial;
            h.post(()->{if(seq==serial && closedPlaylist)failed("NOT_LIVE",true);});
        }
    }
    @Override public void onLoadStarted(EventTime t,LoadEventInfo info,MediaLoadData data){
        if(here(t) && data.dataType==C.DATA_TYPE_MEDIA){
            attemptMedia=now();
            if(firstMedia<0)firstMedia=attemptMedia-start;
        }
    }
    @Override public void onLoadCompleted(EventTime t,LoadEventInfo info,MediaLoadData data){
        if(!here(t) || data.dataType!=C.DATA_TYPE_MEDIA || info.bytesLoaded<=0)return;
        if(firstBytesTime<0)firstBytesTime=now()-start;
        segments++;mediaBytes+=info.bytesLoaded;mediaMs+=info.loadDurationMs;
        if(data.trackType!=C.TRACK_TYPE_AUDIO)stats.add(info.bytesLoaded,data.mediaStartTimeMs,data.mediaEndTimeMs);
    }
    @Override public void onVideoSizeChanged(VideoSize v){
        if(!active() || v.width<=0 || v.height<=0)return;
        quality=v.width>=3800?"4K":v.height+"p";
        screen.resize(v);screen.update();
    }
    @Override public void onRenderedFirstFrame(EventTime t,Object output,long renderMs){
        if(!here(t) || picture || closedPlaylist)return;
        picture=true;rendered++;
        long stamp=now();
        h.removeCallbacks(startup);
        if(first<0){first=stamp-start;totalFirst=stamp-attemptStart;}
        if(player.isPlaying()){status=LIVE;goodSince=stamp;}
        else if(player.getPlaybackState()==Player.STATE_BUFFERING)h.postDelayed(stuck,TunePolicy.STALL_TIMEOUT);
        network.book.seen(routes.get(line),stamp-attemptStart);
        fpsStart=stamp;
        int token=serial;
        h.postDelayed(()->{if(token==serial)sampleFrames();},1650L);
        screen.firstPicture(current);screen.update();
        h.postDelayed(heartbeat,7000);
    }
    @Override public void onAudioDecoderInitialized(EventTime t,String name,long ms,long duration){
        if(here(t))audio=name;
    }
    @Override public void onVideoDecoderInitialized(EventTime t,String name,long ms,long duration){
        if(here(t))codec=name;
    }
    @Override public void onDroppedVideoFrames(EventTime t,int count,long elapsed){
        if(here(t))dropped+=count;
    }
    @Override public void onAudioUnderrun(EventTime t,int bytes,long duration,long elapsed){
        if(here(t) && picture)underruns++;
    }
    @Override public void onPlaybackStateChanged(int state){
        if(!active())return;
        if(state==Player.STATE_ENDED){failed("ENDED",true);return;}
        if(state==Player.STATE_BUFFERING && picture && status==LIVE){
            stalls++;bufferSince=now();stats.frames(0,0,false);
            network.book.stalled(routes.get(line),bufferSince);
            if(bufferSince-firstStallAt>60000L || recentStalls==0){recentStalls=0;firstStallAt=bufferSince;}
            if(++recentStalls>=2 && routes.size()>1 && attempts==1){
                recentStalls=0;failed("SLOW",false);return;
            }status=BUFFER;previousFrames=-1;
            if(windowStats.exhausted(bufferSince,player.getTotalBufferedDuration())==WindowTracker.FROZEN){
                failed("LIVE_STALE",true);return;
            }
            goodSince=0;h.removeCallbacks(stuck);h.postDelayed(stuck,TunePolicy.STALL_TIMEOUT);
            screen.update();
        }
        if(state==Player.STATE_READY){
            h.removeCallbacks(stuck);
            if(ready<0)ready=now()-start;
            if(picture && player.isPlaying())playing();
        }
    }
    @Override public void onIsPlayingChanged(boolean value){
        if(!active())return;
        if(value && picture)playing();
        else if(!value && player.getPlaybackState()==Player.STATE_READY && picture){
            status=PAUSED;previousFrames=-1;screen.update();
        }
    }
    private void playing(){
        if(bufferSince!=0){stallMs+=now()-bufferSince;bufferSince=0;}
        if(status!=LIVE){status=LIVE;goodSince=now();screen.update();}
    }
    void resume(){if(!closed)player.play();}
    @Override public void onPlayerError(PlaybackException ex){
        boolean permanent=false;
        String reason=ex.getErrorCodeName().replace("ERROR_CODE_","");
        for(Throwable t=ex;t!=null;t=t.getCause()) if(t instanceof HttpDataSource.InvalidResponseCodeException){
            int n=((HttpDataSource.InvalidResponseCodeException)t).responseCode;
            permanent=n>=400 && n<500 && n!=408 && n!=429;
            reason="HTTP_"+n;break;
        }
        boolean parse=ex.errorCode==PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                    ex.errorCode==PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED;
        if(parse && !progressive && routes.size()==1 &&
                !routes.get(line).toLowerCase(Locale.ROOT).contains(".m3u8"))progressive=true;
        failed(reason,permanent);
    }
    private void failed(String why,boolean permanent){
        if(!active())return;
        h.removeCallbacksAndMessages(null);
        if(bufferSince!=0){stallMs+=now()-bufferSince;bufferSince=0;}
        network.book.failure(routes.get(line),now(),permanent);
        error=why;errors++;picture=false;
        int next=TunePolicy.next(routes.size(),original,attempts,permanent);
        if(next<0)status=FAIL;
        else{
            line=next;status=RETRY;recoveries++;retryPending=true;
            h.postDelayed(retry,TunePolicy.delay(routes.size(),attempts));
        }
        player.stop();
        screen.update();
    }
    private void sampleFrames(){
        if(closed||!picture||fpsStart==0||now()-fpsStart<1500)return;
        DecoderCounters v=player.getVideoDecoderCounters();if(v==null)return;
        v.ensureUpdated();stats.frames(v.renderedOutputBufferCount,now(),player.isPlaying());
    }
    private static String codecName(Format f){
        String mime=f==null?null:f.sampleMimeType;
        if(mime==null)return "识别中";
        switch(mime){
            case "video/avc":return "H.264";
            case "video/hevc":return "HEVC";
            case "video/av01":return "AV1";
            case "audio/mp4a-latm":return "AAC";
            case "audio/mpeg-L2":return "MP2";
            case "audio/ac3":return "AC-3";
            case "audio/eac3":return "E-AC-3";
            default:return mime.substring(mime.lastIndexOf('/')+1).toUpperCase(Locale.ROOT);
        }
    }
    int audioChannels(){Format f=player.getAudioFormat();return f==null?0:Math.max(0,f.channelCount);}
    private int drops(){
        DecoderCounters v=player.getVideoDecoderCounters();
        if(v!=null)v.ensureUpdated();
        return Math.max(dropped,v==null?0:v.droppedBufferCount);
    }
    String[] info(){
        sampleFrames();
        VideoSize v=player.getVideoSize();
        Format vf=player.getVideoFormat(),af=player.getAudioFormat();
        String resolution=v.width>0?v.width+" × "+v.height:"识别中";
        String fps=stats.fps>0?"渲染约 "+stats.fps+" 帧/秒":vf!=null&&vf.frameRate>0?"标称 "+Math.round(vf.frameRate)+" 帧/秒":"测量帧率中";
        String audioRate=af!=null&&af.sampleRate>0?("   ·   "+String.format(Locale.ROOT,"%.1f kHz",af.sampleRate/1000.0)):"";
        String source=codecName(af)+"   ·   "+StreamStats.audio(audioChannels())+audioRate;
        String rate=stats.rate()>0?StreamStats.mega(stats.rate())+"   ·   近期分片":stats.nominal>0?StreamStats.mega(stats.nominal)+"   ·   标称":"等待完整分片";
        String offset=stats.timed?StreamStats.seconds(player.getCurrentLiveOffset()):"未提供时间戳";
        return new String[]{resolution+"   ·   "+codecName(vf),fps,rate,source,
            StreamStats.seconds(player.getTotalBufferedDuration())+"   ·   停顿 "+stalls+" 次",
            offset,(first<0?"连接中":"首帧 "+first+" ms")+"   ·   丢帧 "+drops()};
    }
    String counters(){
        DecoderCounters v=player.getVideoDecoderCounters(),a=player.getAudioDecoderCounters();
        if(v!=null)v.ensureUpdated();if(a!=null)a.ensureUpdated();
        VideoSize sz=player.getVideoSize();
        return " fps="+(player.getVideoFormat()==null?0:Math.round(player.getVideoFormat().frameRate))+" sampled="+stats.fps+" inKbps="+stats.rate()+" nominalKbps="+stats.nominal+
            " channels="+audioChannels()+" lines="+routes.size()+" clock="+stats.timed+" segmentCount="+segments+" mediaKB="+mediaBytes/1024+" mediaMs="+mediaMs+
            " firstLoad="+firstMedia+" firstSegment="+firstBytesTime+" updates="+windowStats.updates+
            " variants="+variants+" liveOffset="+player.getCurrentLiveOffset()+" state="+status+" playing="+player.isPlaying()+" video="+sz.width+"x"+sz.height+
            " codec="+codec+" audio="+audio+" first="+first+" ready="+ready+" netfirst="+totalFirst+
            " elapsed="+(now()-start)+" position="+player.getCurrentPosition()+" buffered="+player.getTotalBufferedDuration()+
            " frames="+(v==null?0:v.renderedOutputBufferCount)+" sound="+(a==null?0:a.renderedOutputBufferCount)+
            " drops="+Math.max(v==null?0:v.droppedBufferCount,dropped)+" underruns="+underruns+
            " stalls="+stalls+" stallms="+(stallMs+(bufferSince==0?0:now()-bufferSince))+
            " errors="+errors+" last="+(error.isEmpty()?"-":error)+" line="+(line+1)+
            " retried="+recoveries+" plays="+plays+" pictures="+rendered+" silent="+(player.getVolume()==0f);
    }
    void close(){
        if(closed)return;
        closed=true;
        h.removeCallbacksAndMessages(null);
        player.removeListener(this);player.removeAnalyticsListener(this);player.release();
    }
}
