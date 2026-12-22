package dev.ytmusictv.nativeapp.playback;

import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import androidx.media3.datasource.DefaultHttpDataSource;
import dev.ytmusictv.nativeapp.model.NativeStreamResolver;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.model.PlaybackSource;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One speculative request at a time. The player never queues behind unrelated tracks. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
final class PlaybackPreloader implements AutoCloseable {
    // The TCL exhausted a 256 KiB video start in under a second on a busy scene.
    // 12 starts x (64 + 768) KiB keeps cached payloads below 10 MiB.
    private static final int AUDIO_KIB = 64, VIDEO_KIB = 768;
    private static final int MAX_ENTRIES = 12;
    private static final long TTL_MS = 10 * 60_000L;
    private static final class Entry {
        final int quality;
        final boolean video;
        final long started = SystemClock.elapsedRealtime();
        final CompletableFuture<PlaybackSource> source = new CompletableFuture<>();
        volatile RangeMediaDataSource.Prefix prefix, picture;
        boolean pictureClaimed;
        volatile boolean rejected;

        Entry(int quality, boolean video) { this.quality = quality; this.video = video; }

        boolean usable(int requestedQuality) {
            PlaybackSource ready = source.getNow(null);
            if (ready != null && ready.expiresAtMillis > 0
                    && ready.expiresAtMillis <= System.currentTimeMillis() + 30_000) return false;
            long ttl = rejected || (source.isDone() && ready == null) ? 30_000 : TTL_MS;
            return quality == requestedQuality && SystemClock.elapsedRealtime() - started < ttl;
        }
    }

    private final NativeStreamResolver resolver;
    private final boolean debug;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1));
    private final Map<String, Entry> cache = new LinkedHashMap<>();
    private Map<String, NativeTrack> wanted = Collections.emptyMap();
    private final Map<String, NativeTrack> pending = new LinkedHashMap<>();
    private int quality;
    private boolean video;
    private Future<?> running;
    private int generation;

    PlaybackPreloader(NativeStreamResolver resolver, boolean debug) {
        this.resolver = resolver;
        this.debug = debug;
    }

    // Use traversal IDs for order, recording IDs for sharing identical bytes across lists.
    static Map<String, NativeTrack> targets(List<String> order, String current, Map<String, NativeTrack> tracks,
            boolean repeatAll, List<NativeTrack> search, NativeTrack focused) {
        return targets(order, current, tracks, repeatAll, search, focused, Collections.emptyList(), null);
    }

    static Map<String, NativeTrack> targets(List<String> order, String current, Map<String, NativeTrack> tracks,
            boolean repeatAll, List<NativeTrack> search, NativeTrack focused,
            List<NativeTrack> phones, NativeTrack phoneFocus) {
        Map<String, NativeTrack> result = new LinkedHashMap<>();
        int start = order.indexOf(current) + 1;
        int count = repeatAll && start > 0 ? order.size() - 1 : order.size() - start;
        add(result, focused);
        add(result, phoneFocus);
        if (count > 0) add(result, tracks.get(order.get(start % order.size())));
        for (int i = 0; i < Math.min(3, search.size()); i++) add(result, search.get(i));
        Map<String, NativeTrack> upcoming = new LinkedHashMap<>();
        for (int i = 1; i < Math.min(count, 3); i++) add(upcoming, tracks.get(order.get((start + i) % order.size())));
        for (int i = Math.max(3, count - 3); i < count; i++) add(upcoming, tracks.get(order.get((start + i) % order.size())));
        upcoming.keySet().removeAll(result.keySet());
        // Reserve queue slots before admitting speculative hints from up to four phones.
        for (NativeTrack row : phones) {
            if (result.size() + upcoming.size() >= MAX_ENTRIES) break;
            if (!upcoming.containsKey(row.videoId)) add(result, row);
        }
        result.putAll(upcoming);
        return result;
    }

    private static void add(Map<String, NativeTrack> result, NativeTrack track) {
        if (track != null && !track.videoId.isEmpty()) result.putIfAbsent(track.videoId, track);
    }

    synchronized void update(Map<String, NativeTrack> targets, int requestedQuality, boolean includeVideo) {
        wanted = targets;
        quality = requestedQuality;
        video = includeVideo;
        // A slow or failed pass must terminate even if earlier entries expire during it.
        pending.clear();
        for (NativeTrack track : targets.values()) {
            Entry entry = cache.get(track.videoId);
            if (entry == null || !entry.usable(quality) || (video && !entry.video)) {
                pending.put(track.videoId, track);
            }
        }
        if (running == null && !pending.isEmpty()) {
            int expected = generation;
            running = worker.submit(() -> drain(expected));
        }
    }

    private void drain(int expected) {
        while (!Thread.currentThread().isInterrupted()) {
            NativeTrack track;
            Entry entry;
            synchronized (this) {
                if (expected != generation || Thread.currentThread().isInterrupted()) return;
                if (pending.isEmpty()) {
                    running = null;
                    return;
                }
                track = pending.values().iterator().next();
                pending.remove(track.videoId);
                entry = new Entry(quality, video);
                cache.put(track.videoId, entry);
                if (cache.size() > MAX_ENTRIES) {
                    for (String id : cache.keySet()) {
                        if (!wanted.containsKey(id)) {
                            cache.remove(id);
                            break;
                        }
                    }
                }
            }
            warm(track, entry);
        }
    }

    private void warm(NativeTrack track, Entry entry) {
        try {
            PlaybackSource source = resolver.resolveForPreload(track, entry.video, entry.quality);
            if (source == null || Thread.currentThread().isInterrupted()) return;
            if (source.expiresAtMillis > 0 && source.expiresAtMillis <= System.currentTimeMillis() + 30_000) return;
            entry.source.complete(source); // Playback may take over before the first range arrives.
            synchronized (this) {
                if (!wanted.containsKey(track.videoId) || cache.get(track.videoId) != entry) return;
            }
            boolean muxed = source.audioUrl.isEmpty();
            entry.prefix = fetch(source, muxed ? source.videoUrl : source.audioUrl, muxed ? VIDEO_KIB : AUDIO_KIB);
            if (!muxed && entry.video && source.hasVideo() && !Thread.currentThread().isInterrupted()) {
                synchronized (this) {
                    if (!video || !wanted.containsKey(track.videoId) || cache.get(track.videoId) != entry) return;
                }
                try {
                    entry.picture = fetch(source, source.videoUrl, VIDEO_KIB);
                } catch (IOException failure) {
                    // Leave audio usable. A rejected picture must resolve afresh on selection.
                    if (ResolvingMediaSource.rejectedUrl(failure)) {
                        synchronized (this) { entry.pictureClaimed = true; }
                    }
                }
            }
            if (debug) Log.d("NativePlayback", "preload-ready bytes=" + (entry.prefix == null ? 0 : entry.prefix.bytes.length)
                    + " videoBytes=" + (entry.picture == null ? 0 : entry.picture.bytes.length)
                    + " ms=" + (SystemClock.elapsedRealtime() - entry.started));
        } catch (Exception failure) {
            // A speculative failure must never interrupt playback or expose a signed URL.
            entry.rejected = ResolvingMediaSource.rejectedUrl(failure);
            if (debug) Log.d("NativePlayback", "preload-miss reason=" + failure.getClass().getSimpleName());
        } finally {
            entry.source.complete(null);
        }
    }

    private static RangeMediaDataSource.Prefix fetch(PlaybackSource source, String url, int kib) throws IOException {
        Uri uri = Uri.parse(url);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) return null;
        var http = new DefaultHttpDataSource.Factory().setConnectTimeoutMs(4000).setReadTimeoutMs(4000)
                .setDefaultRequestProperties(source.headers).createDataSource();
        return RangeMediaDataSource.Prefix.fetch(http, uri, kib * 1024);
    }

    PlaybackSource resolve(NativeTrack track, int requestedQuality) throws Exception {
        Entry entry;
        synchronized (this) { entry = cache.get(track.videoId); }
        if (entry != null && entry.usable(requestedQuality)) {
            PlaybackSource source = entry.source.get();
            if (source != null && !entry.rejected && entry.usable(requestedQuality)) {
                if (debug) Log.d("NativePlayback", "preload-hit bytes=" + (entry.prefix == null ? 0 : entry.prefix.bytes.length));
                return source;
            }
        }
        return resolver.resolve(track, false, requestedQuality);
    }

    PlaybackSource resolvePicture(NativeTrack track, int requestedQuality) throws Exception {
        synchronized (this) {
            Entry entry = cache.get(track.videoId);
            if (entry != null && !entry.pictureClaimed && entry.usable(requestedQuality)) {
                PlaybackSource source = entry.source.getNow(null);
                if (source != null && !source.audioUrl.isEmpty() && source.hasVideo()) {
                    // An OptionalVideoSource retry after 403/410 must get a fresh URL.
                    entry.pictureClaimed = true;
                    if (debug) Log.d("NativePlayback", "preload-video-hit bytes="
                            + (entry.picture == null ? 0 : entry.picture.bytes.length));
                    return source;
                }
            }
        }
        return resolver.resolve(track, true, requestedQuality);
    }

    synchronized RangeMediaDataSource.Prefix prefix(PlaybackSource source, boolean picture) {
        for (Entry entry : cache.values()) {
            if (entry.source.getNow(null) == source) return picture ? entry.picture : entry.prefix;
        }
        return null;
    }

    synchronized void invalidate(NativeTrack track) {
        if (track != null) cache.remove(track.videoId);
    }

    synchronized void pause() {
        wanted = Collections.emptyMap();
        pending.clear();
        if (running != null) {
            generation++;
            running.cancel(true);
            running = null;
            worker.purge();
            cache.values().removeIf(entry -> !entry.source.isDone());
        }
    }

    @Override public synchronized void close() {
        pause();
        worker.shutdownNow();
        cache.clear();
    }
}
