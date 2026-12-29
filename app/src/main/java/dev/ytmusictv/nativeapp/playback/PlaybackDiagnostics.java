package dev.ytmusictv.nativeapp.playback;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.media3.common.PlaybackException;
import androidx.media3.datasource.HttpDataSource;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Instant;
import javax.net.ssl.SSLException;
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException;

/** Opt-in, app-private history shared by the TV, playback service and paired phone reader. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
public final class PlaybackDiagnostics {
    public enum Event {
        AUDIO_REQUESTED, AUDIO_RESOLVED, AUDIO_RESOLUTION_FAILED, READY,
        VIDEO_FALLBACK, AUTO_RETRY, MANUAL_RETRY, PLAYBACK_FAILED
    }

    private static final int LIMIT = 100;
    private static final Object LOCK = new Object();
    private final SharedPreferences records;

    public PlaybackDiagnostics(Context context) {
        records = context.getSharedPreferences("playback_diagnostics", Context.MODE_PRIVATE);
    }

    public boolean isEnabled() {
        return records.getBoolean("enabled", false);
    }

    public void setEnabled(boolean enabled) {
        synchronized (LOCK) {
            if (enabled) records.edit().putBoolean("enabled", true).apply();
            else records.edit().clear().apply();
        }
    }

    public void record(Event event) {
        record(event, null);
    }

    public void record(Event event, Throwable failure) {
        synchronized (LOCK) {
            if (!isEnabled()) return;
            String line = Instant.now() + " " + event.name();
            if (failure instanceof PlaybackException media) line += " media3=" + media.errorCode;
            if (failure != null) line += " cause=" + category(failure);
            // Rotate one slot at a time. apply() updates readers now and writes to disk asynchronously.
            int next = records.getInt("next", 0);
            records.edit().putString("line" + next, line).putInt("next", (next + 1) % LIMIT).apply();
        }
    }

    /** Oldest to newest, empty when disabled or no events have arrived. */
    public String read() {
        synchronized (LOCK) {
            if (!isEnabled()) return "";
            int next = records.getInt("next", 0);
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < LIMIT; i++) {
                String line = records.getString("line" + ((next + i) % LIMIT), null);
                if (line == null) continue;
                if (result.length() == 0) result.append("Playback events · ISO 8601 UTC");
                result.append('\n').append(line);
            }
            return result.toString();
        }
    }

    // Never persist provider text, stack traces, URLs, headers, track details or device identifiers.
    private static String category(Throwable error) {
        String fallback = "OTHER";
        for (int depth = 0; error != null && depth < 12; depth++, error = error.getCause()) {
            if (error instanceof HttpDataSource.InvalidResponseCodeException response) {
                int status = response.responseCode;
                return status >= 100 && status <= 599 ? "HTTP_" + status : "HTTP";
            }
            if (error instanceof UnknownHostException) return "DNS";
            if (error instanceof SocketTimeoutException) return "TIMEOUT";
            if (error instanceof ConnectException) return "CONNECT";
            if (error instanceof SSLException) return "TLS";
            if (error instanceof SignInConfirmNotBotException || error instanceof ReCaptchaException)
                return "VERIFICATION_REQUIRED";
            if (error instanceof ContentNotAvailableException) return "CONTENT_UNAVAILABLE";
            if (error instanceof ParsingException) fallback = "PARSING";
            else if (error instanceof ExtractionException) fallback = "EXTRACTION";
            else if (error instanceof IOException) fallback = "IO";
        }
        return fallback;
    }
}
