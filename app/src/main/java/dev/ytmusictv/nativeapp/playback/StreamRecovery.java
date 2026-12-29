package dev.ytmusictv.nativeapp.playback;

/** A fresh link gets one delayed follow-up only if it became playable before failing again. */
final class StreamRecovery {
    static final long BACKOFF_MS = 4_000;
    private String entry = "";
    private long lastAttempt;
    private boolean refreshedReady, finalAttempt;

    void reset() { entry = ""; }

    void ready(String id) {
        if (id.equals(entry)) refreshedReady = true;
    }

    long rejected(String id, long now, long position, boolean playing) {
        if (id.isEmpty()) return -1;
        if (!id.equals(entry) || now - lastAttempt > 60_000) {
            entry = id;
            lastAttempt = now;
            refreshedReady = finalAttempt = false;
            return 0;
        }
        if (!playing || position <= 0 || !refreshedReady || finalAttempt) return -1;
        finalAttempt = true;
        lastAttempt = now + BACKOFF_MS;
        return BACKOFF_MS;
    }
}
