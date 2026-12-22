package dev.ytmusictv.nativeapp.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

/** Immutable so Back can restore the exact visible rows and the next request. */
public final class NativeSongPage {
    public enum Filter {
        SONG("Songs", "EgWKAQIIAWoMEA4QChADEAQQCRAF"),
        VIDEO("Videos", "EgWKAQIQAWoMEA4QChADEAQQCRAF");

        public final String title, params;
        Filter(String title, String params) { this.title = title; this.params = params; }
    }
    private static final int BATCH = 20;
    public final Filter filter; // null for artist shelves
    private final List<NativeTrack> loaded;
    public final List<NativeTrack> tracks;
    public final String query, browseId, params, continuation;

    private NativeSongPage(List<NativeTrack> loaded, int visible, String query, String browseId,
                           String params, String continuation, Filter filter) {
        this.filter = filter;
        this.loaded = loaded;
        this.tracks = loaded.subList(0, Math.min(visible, loaded.size()));
        this.query = query;
        this.browseId = browseId;
        this.params = params;
        this.continuation = continuation;
    }

    public static NativeSongPage search(List<NativeTrack> tracks, String query, Filter filter, String next) {
        return new NativeSongPage(copy(tracks), BATCH, query, "", "", next, filter);
    }

    public static NativeSongPage artist(List<NativeTrack> tracks, String browseId, String params, String continuation) {
        return new NativeSongPage(copy(tracks), BATCH, "", browseId, params, continuation, null);
    }

    private static List<NativeTrack> copy(List<NativeTrack> tracks) {
        return Collections.unmodifiableList(new ArrayList<>(tracks));
    }

    public boolean buffered() { return tracks.size() < loaded.size(); }

    public boolean hasMore() {
        return buffered() || !browseId.isEmpty() || !continuation.isEmpty();
    }

    public NativeSongPage reveal() {
        return new NativeSongPage(loaded, tracks.size() + BATCH, query, browseId, params, continuation, filter);
    }

    public NativeSongPage append(List<NativeTrack> additional, String next) {
        // The provider may repeat recordings across page boundaries.
        LinkedHashMap<String, NativeTrack> merged = new LinkedHashMap<>();
        for (NativeTrack track : loaded) merged.put(track.videoId, track);
        for (NativeTrack track : additional) merged.putIfAbsent(track.videoId, track);
        if (next.equals(continuation)) next = "";
        List<NativeTrack> all = Collections.unmodifiableList(new ArrayList<>(merged.values()));
        return new NativeSongPage(all, tracks.size() + BATCH, query, "", "", next, filter);
    }
}
