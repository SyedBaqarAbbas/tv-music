package dev.ytmusictv.nativeapp.playback;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import static org.robolectric.util.ReflectionHelpers.getField;

import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.datasource.ByteArrayDataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class StreamRecoveryTest {
    @Test public void recoveredPlaybackGetsOneDelayedRefreshWithinTheWindow() {
        StreamRecovery policy = new StreamRecovery();
        assertEquals(0, policy.rejected("first", 0, 52000, true));
        policy.ready("first");
        assertEquals(4000, policy.rejected("first", 4200, 53810, true));
        policy.ready("first");
        assertEquals(-1, policy.rejected("first", 9000, 54000, true));
        assertEquals(-1, policy.rejected("first", 64000, 70000, true));
        assertEquals(0, policy.rejected("first", 69000, 120000, true));
        assertEquals(0, policy.rejected("second", 69100, 0, true));
    }

    @Test public void noExtraRefreshForStartupPausedOrNeverReadyLinks() {
        StreamRecovery policy = new StreamRecovery();
        assertEquals(0, policy.rejected("entry", 0, 0, true));
        policy.ready("other");
        assertEquals(-1, policy.rejected("entry", 10, 100, true));
        policy.ready("entry");
        assertEquals(-1, policy.rejected("entry", 20, 0, true));
        assertEquals(-1, policy.rejected("entry", 30, 100, false));
        policy.reset();
        assertEquals(0, policy.rejected("entry", 40, 100, true));
    }

    private void exercise(boolean delayed, String action) throws Exception {
        AtomicInteger fresh = new AtomicInteger();
        var context = RuntimeEnvironment.getApplication();
        var diagnostics = new PlaybackDiagnostics(context);
        diagnostics.setEnabled(true);
        try (NativePlaybackEngine engine = new NativePlaybackEngine(context, (track, video) -> {
            fresh.incrementAndGet();
            throw new IOException("Stop after counting the fresh lookup");
        })) {
            var track = new NativeTrack("song_id_100", "Song", "Artist", "", 277, "", false);
            var item = new MediaItem.Builder().setMediaId("same").setUri("memory:///denied")
                    .setMediaMetadata(new MediaMetadata.Builder().setExtras(track.toBundle()).build()).build();
            if (delayed) {
                StreamRecovery policy = getField(engine, "recovery");
                policy.rejected("same", SystemClock.elapsedRealtime(), 52000, true);
                policy.ready("same");
            }
            var source = new ProgressiveMediaSource.Factory(() -> new ByteArrayDataSource(uri -> {
                throw new HttpDataSource.InvalidResponseCodeException(403, null, null, Collections.emptyMap(),
                        new DataSpec(uri), new byte[0]);
            })).setLoadErrorHandlingPolicy(ResolvingMediaSource.LOAD_POLICY).createMediaSource(item);
            var player = engine.player;
            player.setMediaSource(source, 53810L);
            player.prepare();
            player.play();
            var main = shadowOf(Looper.getMainLooper());
            for (int i=0; i<250 && player.getPlayerError()==null && fresh.get()==0; i++) {
                main.idleFor(Duration.ofMillis(20));
                Thread.sleep(10);
            }
            if (delayed) {
                assertNotNull(player.getPlayerError());
                assertTrue(engine.snapshot().getString("error").contains("Retrying"));
                main.idleFor(Duration.ofSeconds(3));
                assertEquals(0, fresh.get());
                if (action.equals("pause")) player.pause();
                if (action.equals("skip")) player.clearMediaItems();
                main.idleFor(Duration.ofSeconds(2));
                if (!action.isEmpty()) {
                    assertEquals(0, fresh.get());
                    assertFalse(diagnostics.read().contains("AUTO_RETRY"));
                    return;
                }
            }
            for (int i=0; i<150 && fresh.get()==0; i++) {
                main.idleFor(Duration.ofMillis(20));
                Thread.sleep(10);
            }
            assertEquals(1, fresh.get());
            assertEquals(53810L, player.getCurrentPosition());
            assertTrue(diagnostics.read().contains("AUTO_RETRY media3=2004 cause=HTTP_403"));
        } finally { diagnostics.setEnabled(false); }
    }

    @Test public void firstRejectionRefreshesAndRetainsPosition() throws Exception { exercise(false, ""); }
    @Test public void secondRejectionWaitsAndRetainsPosition() throws Exception { exercise(true, ""); }
    @Test public void pauseDuringBackoffPreventsReload() throws Exception { exercise(true, "pause"); }
    @Test public void leavingTrackDuringBackoffPreventsReload() throws Exception { exercise(true, "skip"); }
}
