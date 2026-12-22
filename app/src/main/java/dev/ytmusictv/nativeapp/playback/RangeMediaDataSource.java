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
import java.util.List;
import java.util.Map;

/**
 * Some progressive sources throttle or reject open-ended HTTP reads. Present Media3
 * with a single seekable stream, opening each byte range only as its loader needs it.
 */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
final class RangeMediaDataSource implements DataSource {
    private final HttpDataSource http;
    private final int firstBytes, chunkBytes;
    private DataSpec range;
    private long consumed, remaining;

    RangeMediaDataSource(HttpDataSource http, int firstBytes, int chunkBytes) {
        this.http = http;
        this.firstBytes = firstBytes;
        this.chunkBytes = chunkBytes;
    }

    @Override public long open(DataSpec spec) throws IOException {
        range = null;
        if (spec.length != C.LENGTH_UNSET || spec.httpMethod != DataSpec.HTTP_METHOD_GET) {
            return http.open(spec);
        }
        return openRange(spec, firstBytes);
    }

    private long openRange(DataSpec spec, long size) throws IOException {
        range = null;
        try {
            http.open(spec.subrange(0, size));
            if (http.getResponseCode() == 206) {
                for (Map.Entry<String, List<String>> header : http.getResponseHeaders().entrySet()) {
                    if (!"Content-Range".equalsIgnoreCase(header.getKey()) || header.getValue().isEmpty()) continue;
                    String value = header.getValue().get(0);
                    long total = HttpUtil.getDocumentSize(value);
                    if (total > spec.position && value.startsWith("bytes " + spec.position + "-")) {
                        range = spec;
                        consumed = 0;
                        remaining = total - spec.position;
                        return remaining;
                    }
                }
            }
        } catch (HttpDataSource.InvalidResponseCodeException e) {
            if (e.responseCode != 400 && e.responseCode != 403 && e.responseCode != 416) throw e;
        }
        // A server without range support must not truncate the song at the first chunk.
        http.close();
        return http.open(spec);
    }

    @Override public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (range != null && remaining == 0) return C.RESULT_END_OF_INPUT;
        int count = http.read(buffer, offset, length);
        if (range != null && count == C.RESULT_END_OF_INPUT) {
            if (consumed == 0) throw new EOFException("Empty media range");
            http.close();
            openRange(range.subrange(consumed), Math.min(chunkBytes, remaining));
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
    @Override public Uri getUri() { return http.getUri(); }
    @Override public Map<String, List<String>> getResponseHeaders() { return http.getResponseHeaders(); }
    @Override public void close() throws IOException {
        range = null;
        http.close();
    }
}
