package dev.ytmusictv.nativeapp.playback;

import static org.junit.Assert.*;

import android.net.Uri;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DataSourceUtil;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class RangeMediaDataSourceTest {
    private static String serve(Socket client, byte[] song) throws IOException {
        try (Socket socket = client) {
            socket.setSoTimeout(3000);
            var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            String path = reader.readLine().split(" ")[1];
            String range = null;
            for (String line; (line = reader.readLine()) != null && !line.isEmpty();) {
                if (line.regionMatches(true, 0, "Range:", 0, 6)) range = line.substring(6).trim();
            }
            int start = 0, end = song.length - 1;
            String status = "200 OK";
            if (path.equals("/stall") && "bytes=851968-1114111".equals(range)) {
                status = "403 Forbidden";
                end = -1;
            } else if (path.equals("/gone")) {
                status = "410 Gone";
                end = -1;
            } else if (path.equals("/forbidden") && (range == null || !range.startsWith("bytes=0-"))) {
                status = "403 Forbidden";
                end = -1;
            } else if (path.equals("/reject") && range != null) {
                status = "416 Range Not Satisfiable";
                end = -1;
            } else if (!path.equals("/ignore") && range != null) {
                String[] parts = range.substring(6).split("-");
                start = Integer.parseInt(parts[0]);
                end = Math.min(end, Integer.parseInt(parts[1]));
                int offset = path.equals("/wrong-offset") ? start - 1 : start;
                int total = path.equals("/wrong-total") ? song.length + 1 : song.length;
                status = "206 Partial Content\r\nContent-range: bytes " + offset + "-" + end + "/" + total;
            }
            String headers = "HTTP/1.1 " + status + "\r\nConnection: close\r\nContent-Length: " + (end - start + 1) + "\r\n\r\n";
            socket.getOutputStream().write(headers.getBytes(StandardCharsets.US_ASCII));
            try {
                socket.getOutputStream().write(song, start, end - start + 1);
            } catch (IOException closed) {
                // The client discards the first response when the host ignores Range.
                if (range == null || !path.equals("/ignore")) throw closed;
            }
            return range == null ? "full" : range;
        }
    }

    @Test public void readsContiguousRangesAndSupportsSeeksAndServersWithoutRanges() throws Exception {
        byte[] song = new byte[160_000];
        new Random(1).nextBytes(song);
        var expected = List.of("bytes=0-65535", "bytes=65536-147455", "bytes=147456-159999",
                "bytes=0-65535", "full", "bytes=0-65535", "full", "bytes=9000-74535",
                "bytes=74536-156455", "bytes=156456-159999");
        try (var server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(5000);
            var requests = new FutureTask<>(() -> {
                List<String> result = new ArrayList<>();
                while (result.size() < expected.size()) result.add(serve(server.accept(), song));
                return result;
            });
            new Thread(requests).start();
            String url = "http://127.0.0.1:" + server.getLocalPort();
            var source = new RangeMediaDataSource(new DefaultHttpDataSource.Factory().createDataSource(), 64 * 1024, 80 * 1024);
            try {
                for (String path : List.of("/range", "/ignore", "/reject")) {
                    assertEquals(song.length, source.open(new DataSpec(Uri.parse(url + path))));
                    assertArrayEquals(song, DataSourceUtil.readToEnd(source));
                    source.close();
                }
                assertEquals(song.length - 9000, source.open(new DataSpec(Uri.parse(url + "/range")).subrange(9000)));
                assertArrayEquals(Arrays.copyOfRange(song, 9000, song.length), DataSourceUtil.readToEnd(source));
                assertEquals(expected, requests.get(5, TimeUnit.SECONDS));
            } finally {
                source.close();
            }
        }
    }

    @Test public void midSongForbiddenStopsAtTheFirstRejectedRange() throws Exception {
        byte[] song = new byte[90_000];
        try (var server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(3000);
            List<String> requests = java.util.Collections.synchronizedList(new ArrayList<>());
            var responder = new Thread(() -> {
                try {
                    while (!server.isClosed()) requests.add(serve(server.accept(), song));
                } catch (IOException done) { /* The test closes the listener after the failed read. */ }
            });
            responder.start();
            var source = new RangeMediaDataSource(new DefaultHttpDataSource.Factory().createDataSource(), 65536, 81920);
            try {
                source.open(new DataSpec(Uri.parse("http://127.0.0.1:" + server.getLocalPort() + "/forbidden")));
                assertEquals(65536, DataSourceUtil.readExactly(source, 65536).length);
                var denied = assertThrows(HttpDataSource.InvalidResponseCodeException.class,
                        () -> source.read(new byte[1], 0, 1));
                assertEquals(403, denied.responseCode);
                assertEquals(65536, denied.dataSpec.position);
            } finally {
                source.close();
                server.close();
                responder.join(3000);
            }
            assertEquals(List.of("bytes=0-65535", "bytes=65536-89999"), requests);
        }
    }

    @Test public void refreshesTheRejected832KiBRangeInPlaceAndRetainsItForSeeks() throws Exception {
        // Same 64 + 3 x 256 KiB boundary as the 52-second stall on the TCL.
        byte[] song = new byte[1_200_000];
        new Random(52).nextBytes(song);
        var expected = List.of("bytes=0-65535", "bytes=65536-327679", "bytes=327680-589823",
                "bytes=589824-851967", "bytes=851968-1114111", "bytes=851968-1114111",
                "bytes=851968-1114111", "bytes=1114112-1199999", "bytes=1170000-1235535");
        try (var server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(5000);
            var requests = new FutureTask<>(() -> {
                List<String> result = new ArrayList<>();
                while (result.size() < expected.size()) result.add(serve(server.accept(), song));
                return result;
            });
            new Thread(requests).start();
            String base = "http://127.0.0.1:" + server.getLocalPort();
            Uri original = Uri.parse(base + "/stall");
            var factory = new DefaultHttpDataSource.Factory();
            var prefix = RangeMediaDataSource.Prefix.fetch(factory.createDataSource(), original, 65536);
            AtomicInteger attempts = new AtomicInteger();
            var source = new RangeMediaDataSource(factory.createDataSource(), 65536, 262144, prefix,
                    (uri, error) -> Uri.parse(base + (attempts.incrementAndGet() == 1 ? "/gone" : "/fresh")));
            try {
                assertEquals(song.length, source.open(new DataSpec(original)));
                assertArrayEquals(song, DataSourceUtil.readToEnd(source));
                assertEquals(2, attempts.get());
                source.close();
                source.open(new DataSpec(original).subrange(1170000));
                assertEquals(Uri.parse(base + "/fresh"), source.getUri());
                assertArrayEquals(Arrays.copyOfRange(song, 1170000, song.length), DataSourceUtil.readToEnd(source));
                assertEquals(expected, requests.get(5, TimeUnit.SECONDS));
            } finally {
                source.close();
            }
        }
    }

    @Test public void refusesToSpliceMismatchedResponsesOrRetryForever() throws Exception {
        byte[] song = new byte[90_000];
        for (String path : List.of("/wrong-offset", "/wrong-total", "/ignore", "/gone", "/forbidden")) {
            try (var server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
                server.setSoTimeout(3000);
                List<String> requests = java.util.Collections.synchronizedList(new ArrayList<>());
                var responder = new Thread(() -> {
                    try {
                        while (!server.isClosed()) requests.add(serve(server.accept(), song));
                    } catch (IOException done) { /* Closed below. */ }
                });
                responder.start();
                String base = "http://127.0.0.1:" + server.getLocalPort();
                AtomicInteger attempts = new AtomicInteger();
                var source = new RangeMediaDataSource(new DefaultHttpDataSource.Factory().createDataSource(),
                        65536, 81920, null, (uri, error) -> {
                            attempts.incrementAndGet();
                            return Uri.parse(base + path);
                        });
                try {
                    source.open(new DataSpec(Uri.parse(base + "/forbidden")));
                    assertEquals(65536, DataSourceUtil.readExactly(source, 65536).length);
                    var failure = assertThrows(HttpDataSource.InvalidResponseCodeException.class,
                            () -> source.read(new byte[1], 0, 1));
                    assertEquals(403, failure.responseCode);
                } finally {
                    source.close();
                    server.close();
                    responder.join(3000);
                }
                assertEquals(path, path.equals("/forbidden") ? 2 : 3, requests.size());
                assertEquals(path, path.equals("/gone") || path.equals("/forbidden") ? 2 : 1, attempts.get());
            }
        }
    }

    @Test public void cachedStartIsSeekableAndContinuesWithoutRequestingTheSameBytes() throws Exception {
        byte[] song = new byte[90_000];
        new Random(2).nextBytes(song);
        try (var server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(5000);
            var requests = new FutureTask<>(() -> List.of(serve(server.accept(), song), serve(server.accept(), song),
                    serve(server.accept(), song), serve(server.accept(), song)));
            new Thread(requests).start();
            String base = "http://127.0.0.1:" + server.getLocalPort();
            Uri uri = Uri.parse(base + "/range");
            var factory = new DefaultHttpDataSource.Factory();
            var prefix = RangeMediaDataSource.Prefix.fetch(factory.createDataSource(), uri, 65536);
            assertNotNull(prefix);
            var source = new RangeMediaDataSource(factory.createDataSource(), 65536, 81920, prefix);
            try {
                assertEquals(song.length, source.open(new DataSpec(uri)));
                assertEquals(uri, source.getUri());
                assertArrayEquals(Arrays.copyOf(song, 65536), DataSourceUtil.readExactly(source, 65536));
                source.close();
                assertEquals(song.length - 123, source.open(new DataSpec(uri).subrange(123)));
                assertArrayEquals(Arrays.copyOfRange(song, 123, song.length), DataSourceUtil.readToEnd(source));
                source.close();
                // Another URL must never inherit the first response.
                source.open(new DataSpec(Uri.parse(base + "/different")));
                assertArrayEquals(Arrays.copyOf(song, 10), DataSourceUtil.readExactly(source, 10));
                source.close();
                assertNull(RangeMediaDataSource.Prefix.fetch(factory.createDataSource(), Uri.parse(base + "/ignore"), 65536));
                assertEquals(List.of("bytes=0-65535", "bytes=65536-89999", "bytes=0-65535", "bytes=0-65535"),
                        requests.get(5, TimeUnit.SECONDS));
            } finally {
                source.close();
            }
        }
    }
}
