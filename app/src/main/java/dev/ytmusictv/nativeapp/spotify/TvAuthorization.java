package dev.ytmusictv.nativeapp.spotify;

import dev.ytmusictv.nativeapp.remote.Problem;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/** One browser authorization. Only a local process on this TV can reach the callback. */
public final class TvAuthorization implements Closeable {
    static final String CLIENT = "df82402f354b4ca1868f75f3ee7c707e";
    static final String REDIRECT = "http://127.0.0.1:8765/callback";
    private final ServerSocket listener = new ServerSocket();
    private final String state = random();
    final String verifier = random();

    public TvAuthorization() throws IOException {
        listener.setReuseAddress(true);
        listener.bind(new InetSocketAddress("127.0.0.1", 8765), 2);
    }

    private static String random() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return encode(bytes);
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String form(String... fields) throws IOException {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < fields.length; i += 2) {
            if (i > 0) out.append('&');
            out.append(fields[i]).append('=').append(URLEncoder.encode(fields[i+1], "UTF-8"));
        }
        return out.toString();
    }

    public String url() throws Exception {
        String challenge = encode(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        return "https://accounts.spotify.com/authorize?" + form("client_id", CLIENT, "redirect_uri", REDIRECT,
                "scope", "user-library-read playlist-read-private", "response_type", "code",
                "state", state, "code_challenge_method", "S256", "code_challenge", challenge,
                "show_dialog", "true");
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder text = new StringBuilder();
        for (int c; text.length() < 8192 && (c = in.read()) >= 0;) {
            if (c == '\r' && in.read() == '\n') return text.toString();
            if (c < 32 || c > 126) break;
            text.append((char)c);
        }
        throw new IOException();
    }

    private String code(Socket client) throws IOException {
        client.setSoTimeout(2500);
        InputStream in = new BufferedInputStream(client.getInputStream());
        String[] request = line(in).split(" ");
        if (request.length != 3 || !"GET".equals(request[0]) || !request[1].startsWith("/callback?")) return null;
        boolean host = false;
        for (int i = 0;; i++) {
            if (i > 60) return null;
            String header = line(in);
            if (header.isEmpty()) break;
            if (header.regionMatches(true, 0, "Host:", 0, 5)) {
                if (host || !header.substring(5).trim().equals("127.0.0.1:8765")) return null;
                host = true;
            }
        }
        if (!host) return null;
        String received = null, code = null;
        boolean denied = false;
        for (String pair : request[1].substring(10).split("&")) {
            String[] item = pair.split("=", 2);
            if (item.length != 2) continue;
            String value = URLDecoder.decode(item[1], "UTF-8");
            if ("state".equals(item[0])) {
                if (received != null) return null;
                received = value;
            } else if ("code".equals(item[0])) {
                if (code != null) return null;
                code = value;
            } else if ("error".equals(item[0])) denied = true;
        }
        if (!state.equals(received) || (!denied && code == null)) return null;
        return denied ? "" : code;
    }

    public String await() throws IOException {
        long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(5);
        while (!listener.isClosed()) {
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining <= 0) break;
            listener.setSoTimeout((int)remaining);
            Socket socket;
            try { socket = listener.accept(); } catch (SocketTimeoutException timeout) { break; }
            try (Socket client = socket) {
                String answer = code(client);
                if (answer == null) continue;
                String html = "<!doctype html><meta name=viewport content='width=device-width'><title>TV Music</title>"
                        + "<body style='background:#10131b;color:white;font:28px sans-serif;padding:10%'>"
                        + (answer.isEmpty() ? "Spotify sign-in cancelled." : "Spotify approval received.")
                        + "<p>Return to TV Music with Back, or open TV Music from Home.</p></body>";
                try {
                    client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n"
                            + "Connection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n"
                            + "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'\r\n\r\n"
                            + html).getBytes(StandardCharsets.UTF_8));
                } catch (IOException ignored) { /* The browser may close before the response arrives. */ }
                if (answer.isEmpty()) throw new Problem("Spotify sign-in cancelled.");
                return answer;
            } catch (IOException | IllegalArgumentException ignored) { /* Ignore unrelated requests. */ }
        }
        throw new Problem("Spotify sign-in expired. Please try again.");
    }

    @Override public void close() {
        try { listener.close(); } catch (IOException ignored) { }
    }
}
