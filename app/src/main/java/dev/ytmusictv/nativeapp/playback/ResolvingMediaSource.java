package dev.ytmusictv.nativeapp.playback;

import static dev.ytmusictv.nativeapp.playback.PlaybackDiagnostics.Event.*;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Timeline;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;
import androidx.media3.exoplayer.source.CompositeMediaSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaPeriod;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.upstream.Allocator;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import dev.ytmusictv.nativeapp.model.PlaybackSource;
import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;

/** Resolve only a prepared entry, on one bounded worker; attach on playback looper. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
final class ResolvingMediaSource extends CompositeMediaSource<Void> {
    static boolean rejectedUrl(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpDataSource.InvalidResponseCodeException) {
                int status = ((HttpDataSource.InvalidResponseCodeException) cause).responseCode;
                return status == 403 || status == 410;
            }
        }
        return false;
    }

    // Once range recovery is exhausted, let the engine or optional picture resolve anew.
    static final DefaultLoadErrorHandlingPolicy LOAD_POLICY = new DefaultLoadErrorHandlingPolicy() {
        @Override public long getRetryDelayMsFor(LoadErrorInfo info) {
            return rejectedUrl(info.exception) ? C.TIME_UNSET : super.getRetryDelayMsFor(info);
        }
    };

    private final Context context;
    private final MediaItem item;
    private final ThreadPoolExecutor worker;
    private final Callable<PlaybackSource> resolve;
    private final Callable<PlaybackSource> refreshAudio;
    private final MediaSource optionalVideo;
    private final PlaybackPreloader preloader;
    private final PlaybackDiagnostics diagnostics;
    private MediaSource child;
    private Future<?> pending;
    private IOException failure;
    private long generation;

    ResolvingMediaSource(Context context, MediaItem item, ThreadPoolExecutor worker,
            Callable<PlaybackSource> resolve, MediaSource optionalVideo) {
        this(context, item, worker, resolve, optionalVideo, null, new PlaybackDiagnostics(context), null);
    }

    ResolvingMediaSource(Context context, MediaItem item, ThreadPoolExecutor worker,
            Callable<PlaybackSource> resolve, MediaSource optionalVideo, PlaybackPreloader preloader,
            PlaybackDiagnostics diagnostics, Callable<PlaybackSource> refreshAudio) {
        this.refreshAudio = refreshAudio;
        this.diagnostics = diagnostics;
        this.preloader = preloader;
        this.context = context;
        this.item = item;
        this.worker = worker;
        this.resolve = resolve;
        this.optionalVideo = optionalVideo;
    }
    @Override public MediaItem getMediaItem() { return item; }

    @Override protected void prepareSourceInternal(TransferListener listener) {
        super.prepareSourceInternal(listener);
        Handler playback = new Handler(Looper.myLooper());
        long expected = ++generation;
        try {
            pending = worker.submit(() -> {
                try {
                    // The main source (audio or muxed) has an optional picture child.
                    boolean mainSource = optionalVideo != null;
                    if (mainSource) diagnostics.record(AUDIO_REQUESTED);
                    PlaybackSource resolved = resolveSource(resolve, mainSource, diagnostics);
                    if (Thread.currentThread().isInterrupted()) return;
                    if (resolved == null) throw new IOException("No playable source");
                    playback.post(() -> {
                        if (expected != generation) return;
                        try {
                            DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                                    .setConnectTimeoutMs(10000).setReadTimeoutMs(15000)
                                    .setAllowCrossProtocolRedirects(false).setDefaultRequestProperties(resolved.headers);
                            if (optionalVideo != null && !resolved.audioUrl.isEmpty()) {
                                // A 32 KiB check interval limits overshoot of the audio preload target.
                                MediaSource audio = new ProgressiveMediaSource.Factory(() -> new RangeMediaDataSource(
                                        http.createDataSource(), 64 * 1024, 256 * 1024, prefix(resolved),
                                        refreshAudio == null ? null : new AudioRangeRefresh(
                                                resolved, refreshAudio, worker, diagnostics)))
                                        .setLoadErrorHandlingPolicy(LOAD_POLICY)
                                        .setContinueLoadingCheckIntervalBytes(32 * 1024)
                                        .createMediaSource(sourceItem(resolved.audioUrl, resolved.audioMimeType));
                                child = new MergingMediaSource(true, audio, optionalVideo);
                            } else {
                                // A muxed recording already has both tracks. Let Media3 switch video in place.
                                DefaultMediaSourceFactory factory = new DefaultMediaSourceFactory(new DefaultDataSource.Factory(
                                        context, () -> new RangeMediaDataSource(http.createDataSource(),
                                                512 * 1024, 1024 * 1024, prefix(resolved))));
                                factory.setLoadErrorHandlingPolicy(LOAD_POLICY);
                                child = factory.createMediaSource(sourceItem(resolved.videoUrl, resolved.videoMimeType));
                            }
                            prepareChildSource(null, child);
                            if (mainSource) diagnostics.record(AUDIO_RESOLVED);
                        } catch (Exception error) { failure = safeFailure(error); }
                    });
                } catch (Exception error) {
                    playback.post(() -> { if (expected == generation) failure = safeFailure(error); });
                }
            });
        } catch (RuntimeException busy) { failure = safeFailure(busy); }
    }

    // A failed lookup occurs before Media3 has a loader to retry it. Share one extra
    // attempt with the expiry check, and leave the optional video's join deadline alone.
    static PlaybackSource resolveSource(Callable<PlaybackSource> resolve, boolean audio,
            PlaybackDiagnostics diagnostics) throws Exception {
        PlaybackSource source;
        try {
            source = resolve.call();
        } catch (Exception failure) {
            if (!audio || Thread.currentThread().isInterrupted() || failure instanceof InterruptedException)
                throw failure;
            return switch (PlaybackIssue.category(failure)) {
                case "DNS", "TIMEOUT", "CONNECT" -> {
                    diagnostics.record(AUTO_RETRY, failure);
                    yield resolve.call();
                }
                default -> throw failure;
            };
        }
        if (source != null && source.expiresAtMillis > 0
                && source.expiresAtMillis <= System.currentTimeMillis() + 5000
                && !Thread.currentThread().isInterrupted()) {
            if (audio) diagnostics.record(AUTO_RETRY);
            return resolve.call();
        }
        return source;
    }

    private RangeMediaDataSource.Prefix prefix(PlaybackSource source) {
        return preloader == null ? null : preloader.prefix(source, optionalVideo == null);
    }

    private MediaItem sourceItem(String url, String mime) throws IOException {
        Uri uri = Uri.parse(url);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            throw new IOException("The source did not provide a secure media URL");
        }
        return item.buildUpon().setUri(uri).setMimeType(mime == null || mime.isEmpty() ? null : mime).build();
    }
    private IOException safeFailure(Exception error) {
        diagnostics.record(optionalVideo == null ? VIDEO_RESOLUTION_FAILED : AUDIO_RESOLUTION_FAILED, error);
        if (optionalVideo == null && (context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            android.util.Log.d("NativePlayback", "video-resolution error=" + error.getClass().getSimpleName());
        }
        // Provider exceptions can contain signed URLs; never surface/log their raw messages.
        return new PlaybackIssue(error);
    }
    @Override public void maybeThrowSourceInfoRefreshError() throws IOException {
        if (failure != null) throw failure;
        super.maybeThrowSourceInfoRefreshError();
    }
    @Override protected void onChildSourceInfoRefreshed(Void id, MediaSource source, Timeline timeline) {
        refreshSourceInfo(timeline);
    }
    @Override public MediaPeriod createPeriod(MediaSource.MediaPeriodId id, Allocator allocator, long positionUs) {
        if (child == null) throw new IllegalStateException("Source has not been resolved");
        return child.createPeriod(id, allocator, positionUs);
    }
    @Override public void releasePeriod(MediaPeriod period) { if (child != null) child.releasePeriod(period); }
    @Override protected void releaseSourceInternal() {
        generation++;
        if (pending != null) {
            pending.cancel(true);
            if (pending instanceof Runnable) worker.remove((Runnable) pending);
            pending = null;
        }
        super.releaseSourceInternal(); child = null; failure = null;
    }
}
