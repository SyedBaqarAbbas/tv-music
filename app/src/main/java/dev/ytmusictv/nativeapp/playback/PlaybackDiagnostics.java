package dev.ytmusictv.nativeapp.playback;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.media3.common.PlaybackException;
import java.time.Instant;

/** Opt-in, app-private history shared by the TV, playback service and paired phone reader. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
public final class PlaybackDiagnostics {
    public enum Event {
        AUDIO_REQUESTED, AUDIO_RESOLVED, AUDIO_RESOLUTION_FAILED, READY,
        AUDIO_RANGE_REFRESH, AUDIO_RANGE_RESUMED,
        VIDEO_RESOLUTION_FAILED, VIDEO_FALLBACK, AUTO_RETRY, MANUAL_RETRY, PLAYBACK_FAILED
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
            if (failure != null) line += " cause=" + PlaybackIssue.category(failure);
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
}
