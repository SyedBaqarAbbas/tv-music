package dev.ytmusictv.nativeapp.playback;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.net.Uri;
import android.os.Looper;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLHandshakeException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException;
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class PlaybackRecoveryTest {
    private static final String SECRET = "https://example.invalid/?private=credential";

    @Test public void aRestrictedSongSurfacesSafeGuidanceThroughMedia3() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        try (NativePlaybackEngine engine = new NativePlaybackEngine(RuntimeEnvironment.getApplication(),
                (track, video) -> {
                    attempts.incrementAndGet();
                    throw new ContentNotAvailableException(SECRET);
                })) {
            NativeTrack song = new NativeTrack("song_id_101", "Track", "Artist", "", 60, "", false);
            engine.handle(NativePlaybackCommands.PLAY_NOW, NativePlaybackCommands.trackArgs(song));
            for (int i = 0; i < 250 && engine.player.getPlayerError() == null; i++) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20));
                Thread.sleep(10);
            }
            Throwable failure = engine.player.getPlayerError();
            assertNotNull(failure);
            assertEquals("CONTENT_UNAVAILABLE", PlaybackIssue.category(failure));
            assertTrue(engine.snapshot().getString("error").contains("unavailable"));
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                assertFalse(cause.toString().contains(SECRET));
            }
            assertEquals(1, attempts.get());
        }
    }

    @Test public void categoriesSurviveSanitizingAndWrappingWithoutRetainingProviderErrors() {
        for (Object[] example : new Object[][]{
                {new UnknownHostException(SECRET), "DNS"},
                {new IOException(SECRET, new SocketTimeoutException(SECRET)), "TIMEOUT"},
                {new SSLHandshakeException(SECRET), "TLS"},
                {new SignInConfirmNotBotException(SECRET), "VERIFICATION_REQUIRED"},
                {new IOException(SECRET), "IO"},
                {new HttpDataSource.InvalidResponseCodeException(403, SECRET, null,
                        Collections.emptyMap(), new DataSpec(Uri.parse(SECRET)), new byte[0]), "HTTP_403"}
        }) {
            PlaybackIssue safe = new PlaybackIssue((Throwable) example[0]);
            assertNull(safe.getCause());
            assertFalse(safe.toString().contains(SECRET));
            IOException wrapped = new IOException(safe);
            assertEquals(example[1], PlaybackIssue.category(wrapped));
            assertFalse(PlaybackIssue.forTv(wrapped).contains(SECRET));
        }
    }
}
