package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.content.SharedPreferences;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.remote.Phones;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** TV-local catalogue entries, independent of the queue and the signed-in account. */
final class TvFavourites {
    static final Comparator<NativeTrack> ORDER = Comparator
            .comparing((NativeTrack t) -> t.title, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(t -> t.artist, String.CASE_INSENSITIVE_ORDER).thenComparing(t -> t.videoId);
    private final SharedPreferences records;

    TvFavourites(Context context) {
        records = context.getSharedPreferences("tv_favourites", Context.MODE_PRIVATE);
    }

    boolean contains(NativeTrack track) {
        return records.contains(track.videoId);
    }

    void set(NativeTrack track, boolean saved) {
        if (!saved) {
            records.edit().remove(track.videoId).apply();
            return;
        }
        try {
            // Use the same catalogue-only format as local TV playlists.
            records.edit().putString(track.videoId, Phones.Phone.encode(track).toString()).apply();
        } catch (JSONException invalid) {
            throw new IllegalArgumentException("Invalid recording", invalid);
        }
    }

    List<NativeTrack> tracks() {
        List<NativeTrack> tracks = new ArrayList<>();
        for (var entry : records.getAll().entrySet()) {
            try {
                NativeTrack track = Phones.Phone.decode(new JSONObject(entry.getValue().toString()));
                if (track.videoId.equals(entry.getKey())) tracks.add(track);
            } catch (JSONException ignored) { /* A bad row must not hide the rest of the list. */ }
        }
        tracks.sort(ORDER);
        return tracks;
    }
}
