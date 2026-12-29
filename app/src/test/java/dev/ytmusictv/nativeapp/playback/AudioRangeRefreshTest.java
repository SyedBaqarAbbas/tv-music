package dev.ytmusictv.nativeapp.playback;

import static org.junit.Assert.*;

import android.net.Uri;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import dev.ytmusictv.nativeapp.model.PlaybackSource;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class AudioRangeRefreshTest {
    private static final Uri OLD = Uri.parse("https://old.invalid/audio?itag=140&lmt=803&token=private");
    private static final String NEW = "https://new.invalid/audio?itag=140&lmt=803&token=fresh";
    private final PlaybackDiagnostics diagnostics = new PlaybackDiagnostics(RuntimeEnvironment.getApplication());
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 15,
            TimeUnit.SECONDS, new ArrayBlockingQueue<>(2));
    private final HttpDataSource.InvalidResponseCodeException denied =
            new HttpDataSource.InvalidResponseCodeException(403, null, null, Map.of(),
                    new DataSpec(OLD).subrange(851968, 262144), new byte[0]);

    private static PlaybackSource source(String url) {
        return new PlaybackSource(url, "", "audio/mp4", "", null, 0);
    }

    @After public void close() {
        worker.shutdownNow();
        diagnostics.setEnabled(false);
    }

    @Test public void refreshOnResolverWorkerIsBoundedAndKeepsSignedUrlsOutOfLogs() throws Exception {
        diagnostics.setEnabled(true);
        Thread caller = Thread.currentThread();
        AtomicInteger attempts = new AtomicInteger();
        var refresh = new AudioRangeRefresh(source(OLD.toString()), () -> {
            assertNotSame(caller, Thread.currentThread());
            attempts.incrementAndGet();
            return source(NEW);
        }, worker, diagnostics);
        assertEquals(Uri.parse(NEW), refresh.next(OLD, denied));
        refresh.resumed();
        String history = diagnostics.read();
        assertTrue(history.contains("AUDIO_RANGE_REFRESH cause=HTTP_403"));
        assertTrue(history.endsWith(" AUDIO_RANGE_RESUMED"));
        assertFalse(history.contains("token"));
        assertFalse(history.contains("https"));
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5));
        assertNotNull(refresh.next(OLD, denied));
        assertNull(refresh.next(OLD, denied));
        assertEquals(2, attempts.get());
        ShadowSystemClock.advanceBy(Duration.ofSeconds(61));
        assertNotNull(refresh.next(OLD, denied));
        assertEquals(3, attempts.get());
    }

    @Test public void rejectChangesToEncodingRevisionHeadersOrTransport() {
        var initial = source(OLD.toString());
        for (PlaybackSource other : List.of(source(""), source(NEW.replace("140", "251")),
                source(NEW.replace("803", "899")), source(NEW.replace("lmt=", "missing=")),
                source(NEW.replace("https:", "http:")), source(NEW.replace("new.", "user@new.")),
                new PlaybackSource(NEW, "", "audio/webm", "", null, 0),
                new PlaybackSource(NEW, "", "audio/mp4", "", Map.of("Authorization", "private"), 0),
                new PlaybackSource(NEW, "", "audio/mp4", "", null, 1))) {
            assertNull(AudioRangeRefresh.compatible(initial, OLD, other));
        }
        assertNull(AudioRangeRefresh.compatible(initial, Uri.parse("https://old.invalid"), source(NEW)));
    }

    @Test public void cancellingLoaderInterruptsPendingLookupAndCannotResumePlayback() throws Exception {
        CountDownLatch running = new CountDownLatch(1);
        CountDownLatch cancelled = new CountDownLatch(1);
        var refresh = new AudioRangeRefresh(source(OLD.toString()), () -> {
            running.countDown();
            try {
                Thread.sleep(15_000);
                return source(NEW);
            } catch (InterruptedException stopped) {
                cancelled.countDown();
                throw stopped;
            }
        }, worker, diagnostics);
        var loader = new FutureTask<>(() -> {
            assertThrows(InterruptedIOException.class, () -> refresh.next(OLD, denied));
            return Thread.currentThread().isInterrupted();
        });
        var thread = new Thread(loader);
        thread.start();
        assertTrue(running.await(3, TimeUnit.SECONDS));
        thread.interrupt();
        assertTrue(loader.get(3, TimeUnit.SECONDS));
        assertTrue(cancelled.await(3, TimeUnit.SECONDS));
    }

    @Test public void lookupFailureReturnsControlToExistingPlayerRecovery() throws Exception {
        var refresh = new AudioRangeRefresh(source(OLD.toString()), () -> {
            throw new IOException(NEW);
        }, worker, diagnostics);
        assertNull(refresh.next(OLD, denied));
        worker.shutdownNow();
        assertNull(new AudioRangeRefresh(source(OLD.toString()), () -> source(NEW),
                worker, diagnostics).next(OLD, denied));
    }
}
