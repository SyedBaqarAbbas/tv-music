package dev.ytmusictv.nativeapp.playback;

import static dev.ytmusictv.nativeapp.playback.PlaybackDiagnostics.Event.*;

import android.net.Uri;
import android.os.SystemClock;
import androidx.media3.datasource.HttpDataSource;
import dev.ytmusictv.nativeapp.model.PlaybackSource;
import java.io.InterruptedIOException;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** One progressive audio loader's refresh budget. Never changes the queue or calls the player. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
final class AudioRangeRefresh implements RangeMediaDataSource.Refresh {
    private final PlaybackSource initial;
    private final Callable<PlaybackSource> resolve;
    private final ThreadPoolExecutor worker;
    private final PlaybackDiagnostics diagnostics;
    private int attempts;
    private long lastAttempt;

    AudioRangeRefresh(PlaybackSource initial, Callable<PlaybackSource> resolve,
            ThreadPoolExecutor worker, PlaybackDiagnostics diagnostics) {
        this.initial = initial;
        this.resolve = resolve;
        this.worker = worker;
        this.diagnostics = diagnostics;
    }

    @Override public Uri next(Uri rejected, HttpDataSource.InvalidResponseCodeException failure)
            throws InterruptedIOException {
        long elapsed = SystemClock.elapsedRealtime() - lastAttempt;
        if (elapsed > 60_000) attempts = 0;
        if (attempts >= 2) return null;
        Future<PlaybackSource> task = null;
        try {
            if (attempts > 0 && elapsed < StreamRecovery.BACKOFF_MS) {
                Thread.sleep(StreamRecovery.BACKOFF_MS - elapsed);
            }
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            attempts++;
            lastAttempt = SystemClock.elapsedRealtime();
            diagnostics.record(AUDIO_RANGE_REFRESH, failure);
            task = worker.submit(resolve);
            PlaybackSource fresh = task.get(5, TimeUnit.SECONDS);
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            return compatible(initial, rejected, fresh);
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        } catch (ExecutionException | TimeoutException | CancellationException | RejectedExecutionException unavailable) {
            return null;
        } finally {
            if (task != null && !task.isDone()) {
                task.cancel(true);
                if (task instanceof Runnable queued) worker.remove(queued);
            }
        }
    }

    // The same recording can have multiple encodings or be replaced at the provider.
    // Require the same format and revision before using offsets from the previous response.
    static Uri compatible(PlaybackSource initial, Uri rejected, PlaybackSource fresh) {
        if (fresh == null || fresh.audioUrl.isEmpty() || !initial.audioMimeType.equals(fresh.audioMimeType)
                || !initial.headers.equals(fresh.headers)
                || (fresh.expiresAtMillis > 0 && fresh.expiresAtMillis <= System.currentTimeMillis() + 5000)) return null;
        Uri uri = Uri.parse(fresh.audioUrl);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) return null;
        String format = rejected.getQueryParameter("itag");
        String revision = rejected.getQueryParameter("lmt");
        if (format == null || format.isEmpty() || !format.equals(uri.getQueryParameter("itag"))
                || revision == null || revision.isEmpty() || !revision.equals(uri.getQueryParameter("lmt"))) return null;
        return uri;
    }

    @Override public void resumed() {
        diagnostics.record(AUDIO_RANGE_RESUMED);
    }
}
