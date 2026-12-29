package dev.ytmusictv.nativeapp.playback;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.net.Uri;
import android.os.Looper;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.source.LoadEventInfo;
import androidx.media3.exoplayer.source.MediaLoadData;
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.model.PlaybackSource;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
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
    private final PlaybackDiagnostics diagnostics = new PlaybackDiagnostics(RuntimeEnvironment.getApplication());
    private static final String SECRET = "https://example.invalid/?private=credential";

    @Test public void transientAudioLookupGetsOneExtraAttempt() throws Exception {
        PlaybackSource fresh = new PlaybackSource(SECRET, "", "audio/mp4", "", null, 0);
        for (Exception first : List.of(new IOException(new SocketTimeoutException()),
                new UnknownHostException(), new SocketException("Connection reset"))) {
            AtomicInteger attempts = new AtomicInteger();
            assertSame(fresh, ResolvingMediaSource.resolveSource(() -> {
                if (attempts.incrementAndGet() == 1) throw first;
                return fresh;
            }, true, diagnostics));
            assertEquals(2, attempts.get());
        }
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(SocketTimeoutException.class, () -> ResolvingMediaSource.resolveSource(() -> {
            attempts.incrementAndGet();
            throw new SocketTimeoutException();
        }, true, diagnostics));
        assertEquals(2, attempts.get());
        attempts.set(0);
        assertThrows(SocketTimeoutException.class, () -> ResolvingMediaSource.resolveSource(() -> {
            if (attempts.incrementAndGet() == 1) return new PlaybackSource(SECRET, "", "", "", null, 1);
            throw new SocketTimeoutException();
        }, true, diagnostics));
        assertEquals(2, attempts.get());
    }

    @Test public void optionalVideoAndNonTransientFailuresDoNotRetry() {
        for (Exception failure : List.of(new SSLHandshakeException(SECRET), new InterruptedException(),
                new IOException(SECRET), new SignInConfirmNotBotException(SECRET), new SocketTimeoutException())) {
            AtomicInteger attempts = new AtomicInteger();
            boolean audio = !(failure instanceof SocketTimeoutException);
            assertSame(failure, assertThrows(Exception.class, () -> ResolvingMediaSource.resolveSource(() -> {
                attempts.incrementAndGet();
                throw failure;
            }, audio, diagnostics)));
            assertEquals(1, attempts.get());
        }
    }

    @Test public void aRejectedUrlTriggersRefreshWithoutRepeatingTheSameHttpRequest() {
        DataSpec spec = new DataSpec(Uri.parse(SECRET));
        for (int status : new int[]{403, 410, 503}) {
            IOException error = new HttpDataSource.InvalidResponseCodeException(
                    status, null, null, Collections.emptyMap(), spec, new byte[0]);
            LoadErrorInfo info = new LoadErrorInfo(new LoadEventInfo(1, spec, 0),
                    new MediaLoadData(C.DATA_TYPE_MEDIA), new IOException(error), 1);
            long delay = ResolvingMediaSource.LOAD_POLICY.getRetryDelayMsFor(info);
            if (status == 503) assertTrue(delay >= 0);
            else assertEquals(C.TIME_UNSET, delay);
        }
    }

    @Test public void recordsFailedAudioRetryWithoutProviderTextOrTrackIdentity() throws Exception {
        diagnostics.setEnabled(true);
        try (NativePlaybackEngine engine = new NativePlaybackEngine(RuntimeEnvironment.getApplication(),
                (track, video) -> { throw new UnknownHostException(SECRET); })) {
            NativeTrack song = new NativeTrack("song_id_102", "Private title", "Private artist", "", 60, "", false);
            engine.handle(NativePlaybackCommands.PLAY_NOW, NativePlaybackCommands.trackArgs(song));
            for (int i = 0; i < 250 && engine.player.getPlayerError() == null; i++) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20));
                Thread.sleep(10);
            }
            assertNotNull(engine.player.getPlayerError());
            String history = diagnostics.read();
            assertFalse(history.contains(SECRET));
            assertFalse(history.contains(song.videoId));
            assertFalse(history.contains("Private"));
            String[] lines = history.split("\n");
            assertEquals(5, lines.length);
            assertTrue(lines[1].endsWith(" AUDIO_REQUESTED"));
            assertTrue(lines[2].endsWith(" AUTO_RETRY cause=DNS"));
            assertTrue(lines[3].endsWith(" AUDIO_RESOLUTION_FAILED cause=DNS"));
            assertTrue(lines[4].contains(" PLAYBACK_FAILED media3="));
            assertTrue(lines[4].endsWith(" cause=DNS"));
            assertTrue(engine.snapshot().getString("error").contains("network"));
        }
    }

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
