package dev.ytmusictv.nativeapp.playback;

import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Timeline;
import androidx.media3.common.TrackGroup;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.exoplayer.FormatHolder;
import androidx.media3.exoplayer.LoadingInfo;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.exoplayer.source.BaseMediaSource;
import androidx.media3.exoplayer.source.EmptySampleStream;
import androidx.media3.exoplayer.source.MediaPeriod;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.SampleStream;
import androidx.media3.exoplayer.source.SinglePeriodTimeline;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.trackselection.ExoTrackSelection;
import androidx.media3.exoplayer.trackselection.FixedTrackSelection;
import androidx.media3.exoplayer.upstream.Allocator;
import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Optional second input to MergingMediaSource. Publish a selectable video track immediately
 * so audio can prepare on its own. Only resolve and load video while Media3 selects it.
 * All methods run on the playback looper.
 */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
final class OptionalVideoSource extends BaseMediaSource {
    static final int JOIN_TIMEOUT_MS = 12_000;
    // This describes the renderer to select. The stream supplies its actual codec before any samples.
    private static final TrackGroupArray VIDEO = new TrackGroupArray(new TrackGroup(
            new Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build()));
    private final MediaItem item;
    private final Supplier<MediaSource> video;
    private final Consumer<String> unavailable;
    private TransferListener listener;

    OptionalVideoSource(MediaItem item, Supplier<MediaSource> video, Consumer<String> unavailable) {
        this.item = item;
        this.video = video;
        this.unavailable = unavailable;
    }

    @Override public MediaItem getMediaItem() { return item; }
    @Override protected void prepareSourceInternal(TransferListener listener) {
        this.listener = listener;
        refreshSourceInfo(new SinglePeriodTimeline(C.TIME_UNSET, true, false, false, null, item));
    }
    @Override protected void releaseSourceInternal() { listener = null; }
    @Override public void maybeThrowSourceInfoRefreshError() { }
    @Override public MediaPeriod createPeriod(MediaPeriodId id, Allocator allocator, long startUs) {
        return new VideoPeriod(id, allocator);
    }
    @Override public void releasePeriod(MediaPeriod period) { ((VideoPeriod) period).release(); }

    private final class VideoPeriod implements MediaPeriod, MediaSourceCaller, MediaPeriod.Callback, SampleStream {
        private final MediaPeriodId id;
        private final Allocator allocator;
        private Callback callback;
        private MediaSource source;
        private MediaPeriod child;
        private SampleStream samples;
        private long positionUs, deadlineMs;
        private boolean refreshed;

        VideoPeriod(MediaPeriodId id, Allocator allocator) {
            this.id = id;
            this.allocator = allocator;
        }

        @Override public void prepare(Callback callback, long startUs) {
            this.callback = callback;
            callback.onPrepared(this);
        }
        @Override public void maybeThrowPrepareError() { }
        @Override public TrackGroupArray getTrackGroups() { return VIDEO; }

        @Override public long selectTracks(ExoTrackSelection[] selections, boolean[] retain,
                SampleStream[] streams, boolean[] reset, long startUs) {
            for (int i = 0; i < streams.length; i++) {
                if (streams[i] != null && (!retain[i] || selections[i] == null)) {
                    release();
                    streams[i] = null;
                }
                if (selections[i] != null && streams[i] == null) {
                    positionUs = startUs;
                    deadlineMs = SystemClock.elapsedRealtime() + JOIN_TIMEOUT_MS;
                    streams[i] = this;
                    reset[i] = true;
                    refreshed = false;
                    prepareVideo();
                }
            }
            return startUs;
        }

        private void prepareVideo() {
            source = video.get();
            source.prepareSource(this, listener, getPlayerId());
        }

        @Override public void onSourceInfoRefreshed(MediaSource sender, Timeline timeline) {
            if (sender != source || child != null || timeline.isEmpty()) return;
            child = source.createPeriod(id.copyWithPeriodUid(timeline.getUidOfPeriod(0)), allocator, positionUs);
            child.prepare(this, positionUs);
        }

        @Override public void onPrepared(MediaPeriod period) {
            if (period != child) return;
            TrackGroupArray groups = period.getTrackGroups();
            for (int i = 0; i < groups.length; i++) {
                TrackGroup group = groups.get(i);
                if (group.type != C.TRACK_TYPE_VIDEO) continue; // Ignore audio in muxed files.
                SampleStream[] output = new SampleStream[1];
                period.selectTracks(new ExoTrackSelection[]{new FixedTrackSelection(group, 0)},
                        new boolean[1], output, new boolean[1], positionUs);
                samples = output[0];
                callback.onContinueLoadingRequested(this);
                return;
            }
            fail("no-video-track");
        }

        @Override public void onContinueLoadingRequested(MediaPeriod period) {
            if (period == child) callback.onContinueLoadingRequested(this);
        }
        void release() {
            if (child != null) source.releasePeriod(child);
            if (source != null) source.releaseSource(this);
            source = null;
            child = null;
            samples = null;
        }
        private void fail(String reason) {
            release();
            samples = new EmptySampleStream();
            unavailable.accept(reason);
        }

        // A failed or stalled video request must never become a player-wide audio error.
        @Override public void maybeThrowError() {
            if (source == null) return;
            try {
                if (child == null) source.maybeThrowSourceInfoRefreshError();
                else if (samples == null) child.maybeThrowPrepareError();
                else samples.maybeThrowError();
            } catch (IOException failed) {
                // Refresh only the picture before its first sample. Keep the original join
                // deadline, audio clock, and selection. Old callbacks check source/child identity.
                if (!refreshed && SystemClock.elapsedRealtime() < deadlineMs
                        && ResolvingMediaSource.rejectedUrl(failed)) {
                    refreshed = true;
                    release();
                    prepareVideo();
                    return;
                }
                String stage = child == null ? "source" : samples == null ? "prepare" : "read";
                // Never report exception messages, which can include signed playback URLs.
                String code = failed instanceof HttpDataSource.InvalidResponseCodeException
                        ? "http-" + ((HttpDataSource.InvalidResponseCodeException) failed).responseCode
                        : failed.getClass().getSimpleName();
                fail(stage + "-" + code);
            }
        }
        @Override public int readData(FormatHolder holder, DecoderInputBuffer buffer, int flags) {
            if (samples == null || !samples.isReady()) {
                maybeThrowError();
                if (source != null && deadlineMs != 0 && SystemClock.elapsedRealtime() >= deadlineMs) {
                    fail(child == null ? "resolution-timeout" : samples == null ? "prepare-timeout" : "sample-timeout");
                }
            }
            if (samples == null) return C.RESULT_NOTHING_READ;
            int result = samples.readData(holder, buffer, flags);
            if (result == C.RESULT_BUFFER_READ) deadlineMs = 0;
            return result;
        }
        @Override public boolean isReady() { return samples != null && samples.isReady(); }
        @Override public int skipData(long timeUs) { return samples == null ? 0 : samples.skipData(timeUs); }
        @Override public long seekToUs(long timeUs) {
            positionUs = timeUs;
            if (child != null && samples != null) child.seekToUs(timeUs);
            return timeUs;
        }
        @Override public long getAdjustedSeekPositionUs(long timeUs, SeekParameters params) { return timeUs; }
        @Override public long readDiscontinuity() {
            // A retry can reset the video extractor. Never seek the audio clock back with it.
            if (child != null && samples != null && child.readDiscontinuity() != C.TIME_UNSET) fail("discontinuity");
            return C.TIME_UNSET;
        }
        @Override public void discardBuffer(long timeUs, boolean keyframe) {
            if (child != null && samples != null) child.discardBuffer(timeUs, keyframe);
        }
        @Override public void reevaluateBuffer(long timeUs) {
            if (child != null && samples != null) child.reevaluateBuffer(timeUs);
        }
        @Override public long getBufferedPositionUs() {
            if (source == null) return C.TIME_END_OF_SOURCE;
            return samples == null ? positionUs : child.getBufferedPositionUs();
        }
        @Override public long getNextLoadPositionUs() {
            if (child == null) return C.TIME_END_OF_SOURCE;
            return samples == null ? positionUs : child.getNextLoadPositionUs();
        }
        @Override public boolean continueLoading(LoadingInfo info) {
            return child != null && child.continueLoading(info);
        }
        @Override public boolean isLoading() { return source != null && (child == null || child.isLoading()); }
    }
}
