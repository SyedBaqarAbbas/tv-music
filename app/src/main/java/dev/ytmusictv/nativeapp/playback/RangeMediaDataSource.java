package dev.ytmusictv.nativeapp.playback;

import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.HttpUtil;
import androidx.media3.datasource.TransferListener;
import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.List;
import java.util.Map;

/**
 * Some progressive sources throttle or reject open-ended HTTP reads. Present Media3
 * with a single seekable stream, opening each byte range only as its loader needs it.
 */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
final class RangeMediaDataSource implements DataSource {
    interface Refresh {
        Uri next(Uri rejected, HttpDataSource.InvalidResponseCodeException failure) throws InterruptedIOException;
        default void resumed() {}
    }

    private final HttpDataSource http;
    private final int firstBytes, chunkBytes;
    private final Prefix prefix;
    private final Refresh refresh;
    private Uri original, replacement;
    private boolean readingPrefix;
    private DataSpec range;
    private long consumed, remaining;

    RangeMediaDataSource(HttpDataSource http, int firstBytes, int chunkBytes) {
        this(http, firstBytes, chunkBytes, null);
    }

    RangeMediaDataSource(HttpDataSource http, int firstBytes, int chunkBytes, Prefix prefix) {
        this(http, firstBytes, chunkBytes, prefix, null);
    }

    RangeMediaDataSource(HttpDataSource http, int firstBytes, int chunkBytes, Prefix prefix, Refresh refresh) {
        this.refresh = refresh;
        this.prefix = prefix;
        this.http = http;
        this.firstBytes = firstBytes;
        this.chunkBytes = chunkBytes;
    }

    /** A verified first range of one exact stream, with its original seekable length. */
    static final class Prefix {
        final Uri uri;
        final byte[] bytes;
        final long total;

        private Prefix(Uri uri, byte[] bytes, long total) {
            this.uri = uri;
            this.bytes = bytes;
            this.total = total;
        }

        static Prefix fetch(HttpDataSource http, Uri uri, int limit) throws IOException {
            try {
                http.open(new DataSpec(uri).subrange(0, limit));
                long total = rangeLength(http, 0);
                if (total <= 0) return null; // Never fall back to a full download during speculation.
                byte[] bytes = new byte[(int) Math.min(total, limit)];
                for (int offset = 0; offset < bytes.length;) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                    int read = http.read(bytes, offset, bytes.length - offset);
                    if (read <= 0) return null;
                    offset += read;
                }
                return new Prefix(uri, bytes, total);
            } finally {
                http.close();
            }
        }
    }

    private static long rangeLength(HttpDataSource http, long start) {
        if (http.getResponseCode() != 206) return C.LENGTH_UNSET;
        for (Map.Entry<String, List<String>> header : http.getResponseHeaders().entrySet()) {
            if (!"Content-Range".equalsIgnoreCase(header.getKey()) || header.getValue().isEmpty()) continue;
            String value = header.getValue().get(0);
            if (value.startsWith("bytes " + start + "-")) return HttpUtil.getDocumentSize(value);
        }
        return C.LENGTH_UNSET;
    }

    @Override public long open(DataSpec spec) throws IOException {
        readingPrefix = false;
        range = null;
        // Media3 reopens the original item URI after a seek.
        if (replacement != null && spec.uri.equals(original)) spec = spec.withUri(replacement);
        if (spec.length != C.LENGTH_UNSET || spec.httpMethod != DataSpec.HTTP_METHOD_GET) {
            return http.open(spec);
        }
        if (prefix != null && spec.uri.equals(prefix.uri) && spec.position < prefix.bytes.length) {
            readingPrefix = true;
            range = spec;
            consumed = 0;
            remaining = prefix.total - spec.position;
            return remaining;
        }
        return openRange(spec, firstBytes);
    }

    private long openRange(DataSpec spec, long size) throws IOException {
        range = null;
        try {
            http.open(spec.subrange(0, size));
            long total = rangeLength(http, spec.position);
            if (total > spec.position) {
                range = spec;
                consumed = 0;
                remaining = total - spec.position;
                return remaining;
            }
        } catch (HttpDataSource.InvalidResponseCodeException e) {
            // A forbidden link needs a fresh resolution, not a second read on the same URL.
            if (e.responseCode != 400 && e.responseCode != 416) throw e;
        }
        // A server without range support must not truncate the song at the first chunk.
        http.close();
        return http.open(spec);
    }

    /** Recover on Media3's loader while the renderer still has samples from the previous range. */
    private void openNextRange() throws IOException {
        DataSpec next = range.subrange(consumed);
        long size = Math.min(chunkBytes, remaining);
        try {
            openRange(next, size);
        } catch (HttpDataSource.InvalidResponseCodeException denied) {
            if (refresh == null || !ResolvingMediaSource.rejectedUrl(denied)) throw denied;
            Uri rejected = next.uri;
            for (int attempt = 0; attempt < 2; attempt++) {
                http.close();
                Uri fresh = refresh.next(rejected, denied);
                if (fresh == null) break;
                if (fresh.equals(rejected)) continue;
                DataSpec candidate = next.withUri(fresh);
                try {
                    http.open(candidate.subrange(0, size));
                } catch (HttpDataSource.InvalidResponseCodeException failure) {
                    if (!ResolvingMediaSource.rejectedUrl(failure)) break;
                    rejected = fresh;
                    continue;
                } catch (IOException failure) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                    break;
                }
                // Never splice a full response, a different offset or a different length into the stream.
                if (rangeLength(http, next.position) != next.position + remaining) break;
                if (original == null) original = next.uri;
                replacement = fresh;
                range = candidate;
                consumed = 0;
                refresh.resumed();
                return;
            }
            // Keep the original rejection so the player can still rebuild at the saved position.
            throw denied;
        }
    }

    @Override public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (range != null && remaining == 0) return C.RESULT_END_OF_INPUT;
        if (readingPrefix) {
            int start = (int) (range.position + consumed);
            int copied = Math.min(length, prefix.bytes.length - start);
            if (copied > 0) {
                System.arraycopy(prefix.bytes, start, buffer, offset, copied);
                consumed += copied;
                remaining -= copied;
                return copied;
            }
            readingPrefix = false;
            openNextRange();
        }
        int count = http.read(buffer, offset, length);
        if (range != null && count == C.RESULT_END_OF_INPUT) {
            if (consumed == 0) throw new EOFException("Empty media range");
            http.close();
            openNextRange();
            count = http.read(buffer, offset, length);
        }
        if (range != null) {
            if (count == C.RESULT_END_OF_INPUT) throw new EOFException("Empty media range");
            consumed += count;
            remaining -= count;
        }
        return count;
    }

    @Override public void addTransferListener(TransferListener listener) { http.addTransferListener(listener); }
    @Override public Uri getUri() { return readingPrefix ? prefix.uri : http.getUri(); }
    @Override public Map<String, List<String>> getResponseHeaders() { return http.getResponseHeaders(); }
    @Override public void close() throws IOException {
        readingPrefix = false;
        range = null;
        http.close();
    }
}
