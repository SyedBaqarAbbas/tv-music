package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;

import dev.ytmusictv.nativeapp.model.NativeTrack;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class TvFavouritesTest {
    @Test public void persistsByRecordingAcrossQueuesAndKeepsTheLinksForReplay() {
        var context = RuntimeEnvironment.getApplication();
        var favourites = new TvFavourites(context);
        var track = new NativeTrack("song_id_100", "Title", "Artist", "Album", 123, "cover",
                NativeTrack.Type.SONG, "UC_artist", "MPRE_release");
        var video = new NativeTrack("song_id_101", "Title", "Artist", "Album", 140, "", true);
        favourites.set(track, true);
        favourites.set(track, true);
        assertFalse(favourites.contains(video));
        favourites.set(video, true);
        var reopened = new TvFavourites(context);
        assertEquals(2, reopened.tracks().size());
        var restored = reopened.tracks().get(0);
        assertEquals(track.albumId, restored.albumId);
        assertEquals(track.artistId, restored.artistId);
        assertEquals(track.type, restored.type);
        reopened.set(restored, false);
        assertFalse(reopened.contains(track));
        assertEquals(video.videoId, reopened.tracks().get(0).videoId);
    }
}
