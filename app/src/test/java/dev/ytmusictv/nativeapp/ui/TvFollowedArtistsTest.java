package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;

import android.content.Context;
import dev.ytmusictv.nativeapp.model.NativeCollection;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class TvFollowedArtistsTest {
    private final Context context = RuntimeEnvironment.getApplication();

    private static NativeCollection artist(String id, String name) {
        return new NativeCollection(id, name, "Artist", "portrait", NativeCollection.Kind.ARTIST, "unused");
    }

    @Test public void persistsByIdAndKeepsDistinctArtistsWithTheSameName() {
        var library = new TvFollowedArtists(context);
        var first = artist("UC_1", "Zen");
        var other = artist("UC_2", "Zen");
        assertTrue(library.follow(other));
        assertTrue(library.follow(first));
        assertTrue(library.follow(first));
        assertTrue(library.follow(artist("UC_3", "alpha")));

        var reopened = new TvFollowedArtists(context);
        var rows = reopened.artists();
        assertEquals(3, rows.size());
        assertEquals("alpha", rows.get(0).title);
        assertEquals(first.id, rows.get(1).id);
        assertEquals(first.subtitle, rows.get(1).subtitle);
        assertEquals(first.thumbnailUrl, rows.get(1).thumbnailUrl);
        assertEquals("", rows.get(1).browseParams);
        assertEquals(NativeCollection.Kind.ARTIST, rows.get(1).kind);
        reopened.unfollow(artist(first.id, "New name"));
        assertFalse(library.contains(first));
        assertTrue(library.contains(other));
        assertEquals(2, new TvFollowedArtists(context).artists().size());
    }

    @Test public void excludesInvalidEntriesWithoutLosingValidArtists() {
        context.getSharedPreferences("tv_followed_artists", Context.MODE_PRIVATE).edit()
                .putString("UC_bad", "{").putString("UC_null", "{\"name\":null}")
                .putBoolean("UC_wrong", true).putString("invalid", "{\"name\":\"Invalid\"}").apply();
        var library = new TvFollowedArtists(context);
        assertFalse(library.contains(artist("UC_bad", "Broken")));
        assertFalse(library.follow(artist("UC", "Missing ID")));
        assertFalse(library.follow(artist("UC_bad id", "Malformed")));
        assertFalse(library.follow(artist("UC_4", "  ")));
        assertFalse(library.follow(new NativeCollection("UC_a", "Title", "", "", NativeCollection.Kind.ALBUM)));
        assertTrue(library.follow(artist("UC_1", "Name")));
        assertEquals(1, library.artists().size());
    }

    @Test public void fullLibraryNeverEvictsAnExistingArtist() {
        var seed = context.getSharedPreferences("tv_followed_artists", Context.MODE_PRIVATE).edit();
        for (int i = 0; i < TvFollowedArtists.LIMIT; i++)
            seed.putString("UC_" + i, "{\"name\":\"Sample\"}");
        seed.putString("UC_bad", "{").apply();
        var library = new TvFollowedArtists(context);
        var another = artist("UC_another", "Another");
        var first = artist("UC_0", "First");
        assertFalse(library.follow(another));
        assertTrue(library.follow(first));
        assertTrue(library.contains(first));
        library.unfollow(first);
        assertTrue(library.follow(another));
        assertEquals(TvFollowedArtists.LIMIT, library.artists().size());
    }
}
