package tv.c3s.guide.live;

import androidx.media3.common.Timeline;
import androidx.media3.exoplayer.hls.HlsManifest;
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist;
import androidx.media3.exoplayer.source.ForwardingTimeline;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.WrappingMediaSource;

/** Limit start position on long, complete-segment live feeds. No extra requests.
 * An entire segment can arrive late if the server just rolled its playlist.
 * At the previous keyframe, decoding can still start as soon as bytes arrive.
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class LiveWindowSource extends WrappingMediaSource {
    private final boolean fast;
    LiveWindowSource(MediaSource child,boolean fast){super(child);this.fast=fast;}
    @Override protected void onChildSourceInfoRefreshed(Timeline timeline){
        refreshSourceInfo(new ForwardingTimeline(timeline){
            @Override public Timeline.Window getWindow(int index,Timeline.Window w,long projectionUs){
                super.getWindow(index,w,projectionUs);
                if(projectionUs!=0 || !w.isDynamic || !(w.manifest instanceof HlsManifest))return w;
                HlsMediaPlaylist h=((HlsManifest)w.manifest).mediaPlaylist;
                if(h.hasEndTag || !h.trailingParts.isEmpty() || h.segments.size()<4 || h.targetDurationUs<5000000L)return w;
                int pos=h.segments.size()-(fast?1:2);
                HlsMediaPlaylist.Segment s=h.segments.get(pos);
                long at=s.relativeStartTimeUs;
                if(!s.hasGapTag && at>0 && at<w.durationUs && s.durationUs>0 &&
                   Math.abs(w.durationUs-h.durationUs)<500000L)w.defaultPositionUs=at;
                return w;
            }
        });
    }
}
