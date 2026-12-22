package dev.ytmusictv.nativeapp.playback;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.media.AudioTrack;
import android.media.MediaFormat;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Player;
import androidx.media3.datasource.ByteArrayDataSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.source.SilenceMediaSource;
import androidx.media3.exoplayer.source.WrappingMediaSource;
import java.io.FileNotFoundException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.MediaCodecInfoBuilder;
import org.robolectric.shadows.ShadowAudioTrack;
import org.robolectric.shadows.ShadowMediaCodecList;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE, shadows = ActivePlaybackTest.PacedAudio.class)
public class ActivePlaybackTest {
    // Robolectric normally accepts the entire song in a single render cycle.
    @Implements(AudioTrack.class)
    public static class PacedAudio extends ShadowAudioTrack {
        private long lastWrite = -1;
        @Implementation protected int write(ByteBuffer data, int count, int mode) {
            long now = SystemClock.elapsedRealtime();
            if (lastWrite == now) return 0;
            lastWrite = now;
            int written = super.native_write_native_bytes(data, data.position(), count, C.ENCODING_PCM_16BIT, false);
            data.position(data.position() + written);
            return written;
        }
    }

    private void await(Player player, String stage, BooleanSupplier done) throws Exception {
        for (int i = 0; i < 250 && !done.getAsBoolean(); i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20));
            Thread.sleep(10); // Allow Media3's playback thread to process the clock change.
            if (player.getPlayerError() != null) throw player.getPlayerError();
        }
        assertTrue(stage, done.getAsBoolean());
    }

    @Test public void audioClockAdvancesWhileVideoIsLoading() throws Exception {
        checkAudioWithDelayedPicture(false);
    }

    @Test public void newSongStartsWhileVideoIsStillLoading() throws Exception {
        checkAudioWithDelayedPicture(true);
    }

    private void checkAudioWithDelayedPicture(boolean videoAtStart) throws Exception {
        ShadowMediaCodecList.addCodec(MediaCodecInfoBuilder.newBuilder().setName("OMX.test.video.decoder")
                .setIsHardwareAccelerated(true).setCapabilities(MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder()
                        .setMediaFormat(MediaFormat.createVideoFormat(MimeTypes.VIDEO_H264, 640, 360))
                        .setColorFormats(new int[]{19}).build()).build());
        try (NativePlaybackEngine engine = new NativePlaybackEngine(RuntimeEnvironment.getApplication(),
                (track, video) -> { throw new AssertionError("Unexpected network resolution"); })) {
            engine.handle(NativePlaybackCommands.APP_FOREGROUND, NativePlaybackCommands.boolArgs(true));
            engine.handle(NativePlaybackCommands.VIDEO_VISIBLE, NativePlaybackCommands.boolArgs(true));
            AtomicBoolean loading = new AtomicBoolean();
            OptionalVideoSource video = new OptionalVideoSource(MediaItem.EMPTY,
                    () -> new WrappingMediaSource(new SilenceMediaSource(120_000_000)) {
                        @Override protected void prepareSourceInternal() { loading.set(true); }
                        @Override protected void releaseSourceInternal() {
                            super.releaseSourceInternal();
                            loading.set(false);
                        }
                    }, reason -> fail("Video load failed: " + reason));
            var player = engine.player;
            if (videoAtStart) engine.handle(NativePlaybackCommands.SET_VIDEO, NativePlaybackCommands.boolArgs(true));
            player.setMediaSource(new MergingMediaSource(true, new SilenceMediaSource(120_000_000), video));
            player.prepare();
            player.play();
            await(player, "Start audio", player::isPlaying);
            boolean[] interrupted = {false};
            player.addListener(new Player.Listener() {
                @Override public void onIsPlayingChanged(boolean playing) { if (!playing) interrupted[0] = true; }
            });
            if (!videoAtStart) engine.handle(NativePlaybackCommands.SET_VIDEO, NativePlaybackCommands.boolArgs(true));
            await(player, "Select video", () -> loading.get() && player.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_VIDEO));
            long start = player.getCurrentPosition();
            await(player, "Keep playing", () -> player.getCurrentPosition() > start + 200);
            assertTrue(player.isPlaying());
            engine.handle(NativePlaybackCommands.SET_VIDEO, NativePlaybackCommands.boolArgs(false));
            await(player, "Release video", () -> !loading.get() && !player.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_VIDEO));
            assertTrue(player.isPlaying());
            assertFalse(interrupted[0]);
        }
    }

    private static MediaSource audio(String id, byte[] wave, AtomicInteger opens) {
        return new ProgressiveMediaSource.Factory(() -> new ByteArrayDataSource(uri -> {
            opens.incrementAndGet();
            return wave;
        })).setContinueLoadingCheckIntervalBytes(64 * 1024)
                .createMediaSource(new MediaItem.Builder().setMediaId(id).setUri("memory:///" + id + ".wav").build());
    }

    private static byte[] silentWave() {
        // Two minutes of mono PCM, longer than the active player's 20-second buffer.
        int bytes = 120 * 16_000;
        return ByteBuffer.allocate(bytes + 44).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(bytes + 36)
                .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(8000).putInt(16000)
                .putShort((short) 2).putShort((short) 16)
                .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(bytes).array();
    }

    @Test public void waveformMeasuresDecodedAudioAtThePlaybackPositionAndStopsWhenHidden() throws Exception {
        byte[] wave = silentWave();
        // A silent first half followed by a half-scale signal.
        ByteBuffer signal = ByteBuffer.wrap(wave).order(ByteOrder.LITTLE_ENDIAN);
        signal.position(44 + 60 * 16_000);
        while (signal.hasRemaining()) signal.putShort((short) 16_384);
        try (var engine = new NativePlaybackEngine(RuntimeEnvironment.getApplication(),
                (track, video) -> { throw new AssertionError("Unexpected network resolution"); })) {
            var player = engine.player;
            var levels = engine.setWaveformVisible(true);
            player.setMediaSources(List.of(audio("first", wave, new AtomicInteger()),
                    audio("second", wave, new AtomicInteger())));
            player.prepare();
            player.play();
            await(player, "Measure silence", () -> levels.amplitude(0) == 0);
            assertEquals(-1, levels.amplitude(86), 0);
            // Each of the 160 bins spans 750 ms of this two-minute stream.
            player.seekTo(65_000);
            await(player, "Measure half-scale PCM after seeking", () -> levels.amplitude(86) == .5f);
            assertEquals(0, levels.amplitude(0), 0);
            assertEquals(-1, levels.amplitude(40), 0);
            engine.setWaveformVisible(false);
            player.seekTo(95_000);
            await(player, "Continue with controls hidden", () -> player.getCurrentPosition() > 95_250);
            assertEquals(-1, levels.amplitude(126), 0);
            player.seekToNextMediaItem();
            assertEquals(-1, levels.amplitude(86), 0);
        }
    }

    @Test public void successfulPlayRetryClearsTheFailureOnTheSameItem() throws Exception {
        try (NativePlaybackEngine engine = new NativePlaybackEngine(RuntimeEnvironment.getApplication(),
                (track, video) -> { throw new AssertionError("Unexpected network resolution"); })) {
            var player = engine.player;
            var missing = new AtomicBoolean(true);
            player.setMediaSource(new ProgressiveMediaSource.Factory(() -> new ByteArrayDataSource(uri -> {
                if (missing.get()) throw new FileNotFoundException();
                return silentWave();
            })).createMediaSource(MediaItem.fromUri("memory:///retry.wav")));
            player.prepare();
            for (int i = 0; i < 250 && player.getPlayerError() == null; i++) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20));
                Thread.sleep(10);
            }
            assertNotNull(player.getPlayerError());
            assertFalse(engine.snapshot().getString("error").isEmpty());
            missing.set(false);
            player.prepare();
            player.play();
            await(player, "Resume the same recording", player::isPlaying);
            assertEquals("", engine.snapshot().getString("error"));
        }
    }

    @Test public void preloadOnlyTheNextTrackDuringPlayback() throws Exception {
        byte[] wave = silentWave();
        try (NativePlaybackEngine engine = new NativePlaybackEngine(RuntimeEnvironment.getApplication(),
                (track, video) -> { throw new AssertionError("Unexpected network resolution"); })) {
            engine.handle(NativePlaybackCommands.APP_FOREGROUND, NativePlaybackCommands.boolArgs(true));
            var player = engine.player;
            AtomicInteger next = new AtomicInteger(), later = new AtomicInteger();
            player.setMediaSources(List.of(audio("first", wave, new AtomicInteger()),
                    audio("second", wave, next), audio("third", wave, later)));
            player.prepare();
            await(player, "Prepared while paused", () -> player.getPlaybackState() == Player.STATE_READY);
            assertEquals(0, next.get());
            player.setRepeatMode(Player.REPEAT_MODE_ONE);
            player.play();
            await(player, "Only buffer current track", () -> player.isPlaying() && !player.isLoading());
            assertEquals(0, next.get());
            player.setRepeatMode(Player.REPEAT_MODE_OFF);
            await(player, "Preload while the first song is playing", () -> next.get() == 1);
            assertEquals(0, player.getCurrentMediaItemIndex());
            assertEquals(0, later.get());
            player.seekToNextMediaItem();
            await(player, "Play the prepared track", () -> player.isPlaying()
                    && player.getCurrentMediaItemIndex() == 1 && player.getCurrentPosition() > 100);
            assertEquals(1, next.get());
        }
    }
}
