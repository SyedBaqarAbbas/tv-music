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
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.SilenceMediaSource;
import androidx.media3.exoplayer.source.WrappingMediaSource;
import java.nio.ByteBuffer;
import java.time.Duration;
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
            player.setMediaSource(new MergingMediaSource(true, new SilenceMediaSource(120_000_000), video));
            player.prepare();
            player.play();
            await(player, "Start audio", player::isPlaying);
            boolean[] interrupted = {false};
            player.addListener(new Player.Listener() {
                @Override public void onIsPlayingChanged(boolean playing) { if (!playing) interrupted[0] = true; }
            });
            engine.handle(NativePlaybackCommands.SET_VIDEO, NativePlaybackCommands.boolArgs(true));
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
}
