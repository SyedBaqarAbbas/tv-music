package dev.ytmusictv.nativeapp.remote;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ServerSocketFactory;
import org.json.JSONObject;

/** A single-request HTTP/1.1 listener. Only bundled assets and same-origin JSON are addressable. */
public final class LanServer implements AutoCloseable {
    public interface Api {
        JSONObject call(String token, JSONObject request) throws Exception;
        byte[] asset(String name) throws IOException;
    }
    private final Api api;
    private final ServerSocket socket;
    private final String host;
    public final String origin;
    private final Set<Socket> open = ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(0, 10, 12, TimeUnit.SECONDS,
            new SynchronousQueue<>(), r -> new Thread(r, "PhoneRequest"));

    public LanServer(InetAddress address, ServerSocketFactory factory, String dns, Api api) throws IOException {
        this.api = api;
        socket = factory.createServerSocket();
        try {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(address, 8787), 12);
        } catch (IOException e) { socket.close(); throw e; }
        host = (dns.isEmpty() ? address.getHostAddress() : dns) + ":" + socket.getLocalPort();
        origin = (dns.isEmpty() ? "http://" : "https://") + host;
    }
    public void start() {
        new Thread(() -> {
            while (!socket.isClosed()) {
                try {
                    Socket client = socket.accept();
                    if (!client.getInetAddress().isSiteLocalAddress() && !client.getInetAddress().isLoopbackAddress()) {
                        client.close(); continue;
                    }
                    open.add(client);
                    try { workers.execute(() -> serve(client)); }
                    catch (RejectedExecutionException full) { open.remove(client); client.close(); }
                } catch (IOException error) { close(); }
            }
        }, "PhoneListener").start();
    }
    private static String line(InputStream in) throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c; (c = in.read()) != -1 && s.length() < 4096;) {
            if (c == '\r' && in.read() == '\n') return s.toString();
            if (c < 32 || c > 126) break;
            s.append((char)c);
        }
        throw new IOException("Bad line");
    }
    private void serve(Socket client) {
        try (Socket c = client) {
            c.setSoTimeout(4500);
            c.setTcpNoDelay(true);
            InputStream in = new BufferedInputStream(c.getInputStream());
            String first = line(in);
            Map<String,String> headers = new HashMap<>();
            int total = 0;
            for (String s; !(s = line(in)).isEmpty();) {
                int colon = s.indexOf(':');
                if (colon < 1 || (total += s.length()) > 16384 || headers.size() > 60) return;
                String key = s.substring(0, colon).toLowerCase(Locale.ROOT);
                if (!key.matches("[a-z0-9_-]+") || headers.put(key, s.substring(colon+1).trim()) != null) return;
            }
            if (!host.equalsIgnoreCase(headers.get("host")) || headers.containsKey("transfer-encoding")
                    || (headers.containsKey("origin") && !origin.equals(headers.get("origin")))) {
                reply(c, 403, "text/plain", new byte[0]); return;
            }
            switch (first) {
                case "GET / HTTP/1.1": reply(c, 200, "text/html", api.asset("index.html")); return;
                case "GET /spotify-import.js HTTP/1.1": reply(c, 200, "text/javascript", api.asset("spotify-import.js")); return;
                case "GET /remote.js HTTP/1.1": reply(c, 200, "text/javascript", api.asset("remote.js")); return;
                case "GET /remote.css HTTP/1.1": reply(c, 200, "text/css", api.asset("remote.css")); return;
                case "POST /api HTTP/1.1": break;
                default: reply(c,404,"text/plain",new byte[0]); return;
            }
            if (!origin.equals(headers.get("origin")) || !"1".equals(headers.get("x-tv-remote"))
                    || !"application/json".equalsIgnoreCase(headers.get("content-type"))) {
                reply(c,403,"text/plain",new byte[0]); return;
            }
            int size = Integer.parseInt(headers.getOrDefault("content-length","0"));
            if (size < 2 || size > 32768) { reply(c,413,"text/plain",new byte[0]); return; }
            byte[] body = new byte[size];
            new DataInputStream(in).readFully(body);
            JSONObject result;
            try {
                String json = new String(body, StandardCharsets.UTF_8);
                // Bound nesting before Android's recursive JSON parser runs.
                boolean quoted=false;
                int depth=0;
                for (int i=0;i<json.length();i++) {
                    char ch=json.charAt(i);
                    if (quoted && ch=='\\') { i++; continue; }
                    if (ch=='"') quoted=!quoted;
                    if (!quoted && (ch=='{'||ch=='[') && ++depth>8) return;
                    if (!quoted && (ch=='}'||ch==']') && --depth<0) return;
                }
                result = api.call(headers.getOrDefault("x-session",""), new JSONObject(json));
            } catch (Problem p) { result = new JSONObject().put("error",p.getMessage()); }
            catch (Exception invalid) { result = new JSONObject().put("error","Request failed. Refresh and try again."); }
            reply(c,200,"application/json",result.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { /* Malformed request, closed tab or idle connection. */ }
        finally { open.remove(client); }
    }
    private static void reply(Socket c,int code,String type,byte[] bytes) throws IOException {
        String head = "HTTP/1.1 "+code+(code==200?" OK":" Rejected")+"\r\nContent-Type: "+type+
                "; charset=utf-8\r\nContent-Length: "+bytes.length+"\r\nConnection: close\r\nCache-Control: no-store\r\n"+
                "X-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\n"+
                "Content-Security-Policy: default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'; "+
                "img-src data:\r\n\r\n";
        OutputStream out = new BufferedOutputStream(c.getOutputStream());
        out.write(head.getBytes(StandardCharsets.US_ASCII)); out.write(bytes); out.flush();
    }
    @Override public void close() {
        try { socket.close(); } catch (IOException ignored) {}
        workers.shutdownNow();
        for (Socket c : open) try { c.close(); } catch (IOException ignored) {}
    }
}
