package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.content.SharedPreferences;
import dev.ytmusictv.nativeapp.model.NativeCollection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Public catalogue links saved on this TV, independent of YouTube subscriptions. */
final class TvFollowedArtists {
    static final int LIMIT = 200;
    static final Comparator<NativeCollection> ORDER = Comparator
            .comparing((NativeCollection artist) -> artist.title, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(artist -> artist.id);
    private static final Pattern ARTIST_ID = Pattern.compile("UC[A-Za-z0-9_-]{1,254}");
    private final SharedPreferences records;

    TvFollowedArtists(Context context) {
        records = context.getSharedPreferences("tv_followed_artists", Context.MODE_PRIVATE);
    }

    static boolean supported(NativeCollection artist) {
        return artist.kind == NativeCollection.Kind.ARTIST && !artist.title.isEmpty()
                && ARTIST_ID.matcher(artist.id).matches();
    }

    boolean contains(NativeCollection artist) {
        return supported(artist) && decode(artist.id, records.getAll().get(artist.id)) != null;
    }

    boolean follow(NativeCollection artist) {
        if (!supported(artist)) return false;
        if (records.getAll().size() >= LIMIT && !contains(artist) && artists().size() >= LIMIT)
            return false;
        try {
            // Opening an artist needs only its browse ID. Keep labels and portrait for offline browsing.
            String row = new JSONObject().put("name", artist.title).put("subtitle", artist.subtitle)
                    .put("portrait", artist.thumbnailUrl).toString();
            records.edit().putString(artist.id, row).apply();
            return true;
        } catch (JSONException invalid) {
            throw new IllegalArgumentException("Invalid artist", invalid);
        }
    }

    void unfollow(NativeCollection artist) {
        if (supported(artist)) records.edit().remove(artist.id).apply();
    }

    private static NativeCollection decode(String id, Object value) {
        if (!(value instanceof String) || !ARTIST_ID.matcher(id).matches()) return null;
        try {
            JSONObject row = new JSONObject((String) value);
            if (!(row.opt("name") instanceof String)) return null;
            NativeCollection artist = new NativeCollection(id, row.getString("name"),
                    row.optString("subtitle"), row.optString("portrait"), NativeCollection.Kind.ARTIST);
            return artist.title.isEmpty() ? null : artist;
        } catch (JSONException ignored) {
            return null;
        }
    }

    List<NativeCollection> artists() {
        List<NativeCollection> artists = new ArrayList<>();
        for (var entry : records.getAll().entrySet()) {
            NativeCollection artist = decode(entry.getKey(), entry.getValue());
            if (artist != null) artists.add(artist);
        }
        artists.sort(ORDER);
        return artists;
    }
}
