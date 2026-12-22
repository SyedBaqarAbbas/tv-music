package dev.ytmusictv.nativeapp.playback;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.datasource.ByteArrayDataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.exoplayer.FormatHolder;
import androidx.media3.exoplayer.analytics.PlayerId;
import androidx.media3.exoplayer.source.MediaPeriod;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.SampleStream;
import androidx.media3.exoplayer.source.SilenceMediaSource;
import androidx.media3.exoplayer.source.SingleSampleMediaSource;
import androidx.media3.exoplayer.source.WrappingMediaSource;
import androidx.media3.exoplayer.trackselection.ExoTrackSelection;
import androidx.media3.exoplayer.trackselection.FixedTrackSelection;
import androidx.media3.exoplayer.upstream.DefaultAllocator;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.model.PlaybackSource;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class VideoSwitchTest {
    @Test public void switchingDoesNotReplaceThePlaylistOrChangePlayIntent() {
        try (NativePlaybackEngine engine = new NativePlaybackEngine(RuntimeEnvironment.getApplication(),
                (track, video) -> { throw new AssertionError("Unexpected network resolution"); })) {
            for (int i = 0; i < 2; i++) {
                NativeTrack track = new NativeTrack("song_id_10" + i, "Track " + i, "Artist", "", 60, "", false);
                engine.handle(NativePlaybackCommands.ADD_END, NativePlaybackCommands.trackArgs(track));
            }
            engine.player.seekTo(1, 12_345);
            engine.handle(NativePlaybackCommands.APP_FOREGROUND, NativePlaybackCommands.boolArgs(true));
            engine.handle(NativePlaybackCommands.VIDEO_VISIBLE, NativePlaybackCommands.boolArgs(true));
            Bundle before = engine.snapshot();
            for (boolean playing : new boolean[]{true, false}) {
                engine.player.setPlayWhenReady(playing);
                for (boolean video : new boolean[]{true, false}) {
                    Bundle after = engine.handle(NativePlaybackCommands.SET_VIDEO, NativePlaybackCommands.boolArgs(video));
                    assertEquals(video, after.getBoolean("video"));
                    assertEquals(before.getStringArrayList("baseOrder"), after.getStringArrayList("baseOrder"));
                    assertEquals(before.getString("currentId"), after.getString("currentId"));
                    assertEquals(12_345, engine.player.getCurrentPosition());
                    assertEquals(playing, engine.player.getPlayWhenReady());
                    assertEquals(Player.STATE_IDLE, engine.player.getPlaybackState());
                }
            }
        }
    }

    @Test public void muxedRecordingUsesOneSourceForBothTracks() throws Exception {
        ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1));
        String url = "https://example.invalid/combined.mp4";
        MediaSource extraVideo = new WrappingMediaSource(new SilenceMediaSource(60_000_000)) {
            @Override protected void prepareSourceInternal() { fail("Muxed playback opened a second source"); }
        };
        MediaSource source = new ResolvingMediaSource(RuntimeEnvironment.getApplication(), MediaItem.EMPTY, worker,
                () -> new PlaybackSource("", url, "", "video/mp4", null, 0), extraVideo);
        Timeline.Window window = new Timeline.Window();
        MediaSource.MediaSourceCaller caller = (sender, timeline) -> timeline.getWindow(0, window);
        try {
            // Preparing the timeline does not fetch any bytes until a period is created.
            source.prepareSource(caller, null, PlayerId.UNSET);
            worker.submit(() -> { }).get(5, TimeUnit.SECONDS);
            shadowOf(Looper.getMainLooper()).idle();
            source.maybeThrowSourceInfoRefreshError();
            assertEquals(Uri.parse(url), window.mediaItem.localConfiguration.uri);
        } finally {
            source.releaseSource(caller);
            worker.shutdownNow();
        }
    }

    @Test public void selectingAndReleasingVideoRetainsTheAudioStream() throws Exception {
        // A real Media3 merged period, with an in-memory audio track and a delayed video source.
        class DelayedVideo extends WrappingMediaSource {
            boolean failed, released;
            int status;
            DelayedVideo() {
                super(new SingleSampleMediaSource.Factory(() -> new ByteArrayDataSource(new byte[]{1}))
                        .createMediaSource(new MediaItem.SubtitleConfiguration.Builder(Uri.EMPTY)
                                .setMimeType(MimeTypes.VIDEO_VP9).build(), 60_000_000));
            }
            @Override protected void prepareSourceInternal() { }
            void finish() { prepareChildSource(); }
            @Override public void maybeThrowSourceInfoRefreshError() throws IOException {
                if (failed) throw new IOException("Video unavailable");
                if (status != 0) throw new HttpDataSource.InvalidResponseCodeException(status, null, null,
                        Collections.emptyMap(), new DataSpec(Uri.EMPTY), new byte[0]);
            }
            @Override protected void releaseSourceInternal() { super.releaseSourceInternal(); released = true; }
        }
        DelayedVideo[] video = new DelayedVideo[1];
        List<String> errors = new ArrayList<>();
        MediaSource source = new MergingMediaSource(true, new SilenceMediaSource(60_000_000),
                new OptionalVideoSource(MediaItem.EMPTY, () -> video[0] = new DelayedVideo(), errors::add));
        MediaPeriod[] ready = new MediaPeriod[1];
        MediaSource.MediaSourceCaller caller = (sender, timeline) -> {
            MediaPeriod period = sender.createPeriod(new MediaSource.MediaPeriodId(timeline.getUidOfPeriod(0)),
                    new DefaultAllocator(true, 8192), 0);
            period.prepare(new MediaPeriod.Callback() {
                @Override public void onPrepared(MediaPeriod prepared) { ready[0] = prepared; }
                @Override public void onContinueLoadingRequested(MediaPeriod ignored) { }
            }, 0);
        };
        source.prepareSource(caller, null, PlayerId.UNSET);
        MediaPeriod period = ready[0];
        ExoTrackSelection audio = new FixedTrackSelection(period.getTrackGroups().get(0), 0);
        ExoTrackSelection picture = new FixedTrackSelection(period.getTrackGroups().get(1), 0);
        SampleStream[] streams = new SampleStream[2];
        period.selectTracks(new ExoTrackSelection[]{audio, null}, new boolean[2], streams, new boolean[2], 0);
        SampleStream originalAudio = streams[0];
        assertNull(video[0]);
        FormatHolder format = new FormatHolder();
        DecoderInputBuffer buffer = new DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL);
        for (boolean success : new boolean[]{true, false}) {
            boolean[] reset = new boolean[2];
            assertEquals(12_000_000, period.selectTracks(new ExoTrackSelection[]{audio, picture},
                    new boolean[]{true, false}, streams, reset, 12_000_000));
            assertSame(originalAudio, streams[0]);
            assertFalse(reset[0]);
            assertTrue(streams[0].isReady());
            assertEquals(C.RESULT_NOTHING_READ, streams[1].readData(format, buffer, 0));
            if (success) {
                // A rejected URL gets one fresh video source within the original join deadline.
                DelayedVideo rejected = video[0];
                rejected.status = 403;
                streams[1].maybeThrowError();
                assertTrue(rejected.released);
                assertNotSame(rejected, video[0]);
                assertTrue(errors.isEmpty());
                assertTrue(originalAudio.isReady());
                video[0].finish();
                assertEquals(C.RESULT_FORMAT_READ, streams[1].readData(format, buffer, 0));
                assertEquals(MimeTypes.VIDEO_VP9, format.format.sampleMimeType);
                assertTrue(errors.isEmpty());
            } else {
                video[0].failed = true;
                streams[1].maybeThrowError();
                assertEquals(List.of("source-IOException"), errors);
                assertTrue(streams[0].isReady());
            }
            period.selectTracks(new ExoTrackSelection[]{audio, null}, new boolean[]{true, false},
                    streams, reset, 13_000_000);
            assertTrue(video[0].released);
            assertNull(streams[1]);
            assertSame(originalAudio, streams[0]);
            assertFalse(reset[0]);
        }
        // A new selection has its own retry budget. Repeated failures fall back to audio.
        period.selectTracks(new ExoTrackSelection[]{audio, picture},
                new boolean[]{true, false}, streams, new boolean[2], 14_000_000);
        DelayedVideo first = video[0];
        first.status = 410;
        streams[1].maybeThrowError();
        assertTrue(first.released);
        assertNotSame(first, video[0]);
        DelayedVideo retry = video[0];
        retry.status = 403;
        streams[1].maybeThrowError();
        assertTrue(retry.released);
        assertSame(retry, video[0]);
        assertEquals(List.of("source-IOException", "source-http-403"), errors);
        assertSame(originalAudio, streams[0]);
        assertTrue(originalAudio.isReady());
        // Refreshing never extends the join deadline or allows an abandoned load to continue.
        period.selectTracks(new ExoTrackSelection[]{audio, picture},
                new boolean[]{true, false}, streams, new boolean[2], 15_000_000);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        video[0].status = 403;
        streams[1].maybeThrowError();
        assertFalse(video[0].released);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(OptionalVideoSource.JOIN_TIMEOUT_MS - 5000));
        streams[1].readData(format, buffer, 0);
        assertTrue(video[0].released);
        assertEquals("resolution-timeout", errors.get(2));
        assertTrue(originalAudio.isReady());
        source.releasePeriod(period);
        source.releaseSource(caller);
    }
}
