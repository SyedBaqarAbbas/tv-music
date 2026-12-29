package dev.ytmusictv.nativeapp.spotify;

import android.content.Context;
import dev.ytmusictv.nativeapp.remote.Problem;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import static dev.ytmusictv.nativeapp.spotify.TvAuthorization.*;

/** Read-only Spotify connection. Run on one worker and fetch only the selected list's current part. */
public final class SpotifyApi {
    interface Credentials {
        String read() throws Exception;
        void save(String token) throws Exception;
        void clear() throws Exception;
    }
    interface Transport {
        JSONObject request(String path, String access, String form) throws Exception;
    }
    public static final class Source {
        public final String name, path;
        Source(String title, String endpoint) { name = title; path = endpoint; }
    }
    public static final class Song {
        public final String title, artist, album;
        Song(String title, String artist, String album) { this.title = title; this.artist = artist; this.album = album; }
    }
    public static final class Part {
        public final List<Song> songs = new ArrayList<>();
        public final int start;
        public int total, skipped;
        Part(int offset) { start = offset; }
        public boolean more() { return total > start + 200; }
    }
    private final Credentials credentials;
    private final Transport transport;
    private String access = "";
    private long validUntil;

    public SpotifyApi(Context tv) { this(new SpotifyCredentials(tv), SpotifyApi::request); }
    SpotifyApi(Credentials credentials, Transport transport) { this.credentials = credentials; this.transport = transport; }

    public void disconnect() throws Exception {
        access = "";
        credentials.clear();
    }

    public boolean connected() throws Exception {
        try { return !credentials.read().isEmpty(); }
        catch (Exception unavailable) {
            disconnect();
            throw new Problem("Could not unlock the Spotify account. Please reconnect.");
        }
    }

    public void connect(TvAuthorization attempt, String code) throws Exception {
        authorize(form("client_id", CLIENT, "grant_type", "authorization_code", "redirect_uri", REDIRECT,
                "code", code, "code_verifier", attempt.verifier), true);
    }

    private void authorize(String body, boolean first) throws Exception {
        JSONObject reply = transport.request("/api/token", "", body);
        if ("invalid_grant".equals(reply.optString("error"))) {
            if (!first) disconnect();
            throw new Problem("Spotify approval expired. Please reconnect.");
        }
        String token = reply.optString("access_token", ""), refresh = reply.optString("refresh_token", "");
        List<String> scopes = Arrays.asList(reply.optString("scope").split(" "));
        if (token.isEmpty() || first && refresh.isEmpty()
                || (first || reply.has("scope")) && !(scopes.contains("user-library-read") && scopes.contains("playlist-read-private")))
            throw new Problem("Spotify did not grant library access. Please reconnect.");
        if (first && Thread.currentThread().isInterrupted()) throw new InterruptedException();
        if (!refresh.isEmpty()) credentials.save(refresh);
        access = token;
        validUntil = System.currentTimeMillis() + 1000L * Math.max(0, reply.optInt("expires_in", 3600) - 60);
    }

    private JSONObject get(String path) throws Exception {
        for (int i=0; i<2; i++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            if (access.isEmpty() || System.currentTimeMillis() >= validUntil) {
                String refresh = credentials.read();
                if (refresh.isEmpty()) throw new Problem("Connect Spotify first.");
                authorize(form("client_id", CLIENT, "grant_type", "refresh_token", "refresh_token", refresh), false);
            }
            JSONObject data = transport.request(path, access, null);
            if (data != null) return data;
            access = ""; // One retry for an early 401.
        }
        throw new Problem("Spotify sign-in expired. Disconnect and try again.");
    }

    private interface Row { void accept(JSONObject item); }
    private int rows(String path, int start, int count, Row receive) throws Exception {
        int offset = start, total = -1;
        do {
            JSONObject page = get(path+"?limit=50&offset="+offset);
            JSONArray items = page.getJSONArray("items");
            if (total < 0) total = page.getInt("total");
            int size = items.length();
            if (page.getInt("total") != total || page.getInt("offset") != offset || size>50
                    || offset+size > total || (offset+size<total && (size==0 || page.isNull("next"))))
                throw new Problem("Spotify returned an incomplete list. Please retry.");
            for (int i=0; i<size && offset<start+count; i++,offset++) receive.accept(items.optJSONObject(i));
        } while (offset<total && offset<start+count);
        return total;
    }

    public static Source likes() { return new Source("Liked Songs", "/me/tracks"); }
    public List<Source> playlists() throws Exception {
        String owner = get("/me").getString("id");
        if (owner.isEmpty()) throw new Problem("Could not verify Spotify playlist ownership.");
        List<Source> choices = new ArrayList<>();
        int total = rows("/me/playlists", 0, 5000, item -> {
            if (item == null || item.optJSONObject("owner") == null || !owner.equals(item.optJSONObject("owner").optString("id"))) return;
            String id = item.optString("id"), name = clean(item, "name");
            if (id.matches("[A-Za-z0-9]+") && !name.isEmpty()) choices.add(new Source(name, "/playlists/"+id+"/items"));
        });
        if (total > 5000) throw new Problem("Too many Spotify playlists. Try the phone remote.");
        return choices;
    }

    private static String clean(JSONObject item, String key) {
        return item == null || item.isNull(key) ? "" : item.optString(key).replaceAll("[\\p{Cc}\\p{Cf}]", " ").trim();
    }

    public Part songs(Source list, int start) throws Exception {
        Part part = new Part(start);
        part.total = rows(list.path, start, 200, item -> {
            JSONObject song = item==null ? null : item.optJSONObject(item.has("item") ? "item" : "track");
            if (song != null && "track".equals(song.optString("type")) && !song.optBoolean("is_local")
                    && !item.optBoolean("is_local") && song.optJSONArray("artists") != null) {
                String title = clean(song, "name"), artist = clean(song.optJSONArray("artists").optJSONObject(0), "name");
                if (!title.isEmpty() && !artist.isEmpty() && title.length()+artist.length()+1<=256) {
                    part.songs.add(new Song(title, artist, clean(song.optJSONObject("album"), "name")));
                    return;
                }
            }
            part.skipped++;
        });
        return part;
    }

    private static JSONObject request(String path, String access, String form) throws Exception {
        URL url = new URL((form!=null ? "https://accounts.spotify.com" : "https://api.spotify.com/v1")+path);
        HttpsURLConnection connection = (HttpsURLConnection)url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(15000);
        try {
            if (form!=null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                try (OutputStream out = connection.getOutputStream()) { out.write(form.getBytes(StandardCharsets.UTF_8)); }
            } else connection.setRequestProperty("Authorization", "Bearer "+access);
            int status = connection.getResponseCode();
            if (status==401 && form==null) return null;
            if (status==403) throw new Problem("Spotify denied access. Check your Spotify app invitation.");
            if (status==429) throw new Problem("Spotify request limit reached. Please try again later.");
            boolean invalid = form!=null && status==400;
            if (status!=200 && !invalid) throw new IOException();
            try (InputStream in=invalid ? connection.getErrorStream() : connection.getInputStream()) {
                ByteArrayOutputStream result = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int n; (n=in.read(buffer))!=-1;) {
                    if (result.size()+n>2*1024*1024) throw new IOException();
                    result.write(buffer,0,n);
                }
                return new JSONObject(result.toString("UTF-8"));
            }
        } finally { connection.disconnect(); }
    }
}
