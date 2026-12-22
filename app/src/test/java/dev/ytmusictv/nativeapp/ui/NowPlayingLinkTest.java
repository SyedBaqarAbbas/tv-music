package dev.ytmusictv.nativeapp.ui;

import static dev.ytmusictv.nativeapp.model.NativeCollection.Kind.*;
import static org.junit.Assert.*;

import dev.ytmusictv.nativeapp.model.NativeCollection;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class NowPlayingLinkTest {
    private final NativeTrack recording = new NativeTrack("song_id_100", "Track", "Artist", "Release",
            155, "cover", NativeTrack.Type.SONG, "UC_artist", "MPRE_release");

    @Test public void usesOnlyMatchingCatalogueIdsEvenForIdenticalTitles() {
        NativeCollection previous = new NativeCollection("MPRE_other", "Release", "Artist", "other", ALBUM);
        NativeCollection album = NowPlayingLink.target(recording, ALBUM, previous);
        assertEquals("MPRE_release", album.id);
        assertEquals("cover", album.thumbnailUrl);
        assertEquals("Artist", album.subtitle);
        assertSame(album, NowPlayingLink.target(recording, ALBUM, album));
        NativeCollection artist = NowPlayingLink.target(recording, ARTIST, album);
        assertEquals("UC_artist", artist.id);
        assertEquals("", artist.thumbnailUrl);
        assertEquals("Artist", artist.title);
    }

    @Test public void canLookUpAnUnlabelledReleaseWithoutBorrowingTheLastSongsAlbum() {
        NativeTrack legacy = new NativeTrack(recording.videoId, "Track", "Artist", "", 155, "", false);
        assertEquals("Find album", NowPlayingLink.albumLabel(legacy, null));
        assertEquals("Release", NowPlayingLink.albumLabel(legacy, recording));
        NativeTrack other = new NativeTrack("song_id_103", "Track", "Artist", "", 155, "", false);
        assertEquals("Find album", NowPlayingLink.albumLabel(other, recording));
        assertEquals("", NowPlayingLink.albumLabel(null, recording));
    }

    @Test public void neverReusesThePreviousAlbumForVideosOrUnlinkedTracks() {
        NativeCollection album = NowPlayingLink.target(recording, ALBUM, null);
        NativeTrack video = new NativeTrack("song_id_101", "Track", "Artist", "", 170, "frame",
                NativeTrack.Type.MUSIC_VIDEO, "UC_artist", "");
        assertNull(NowPlayingLink.target(video, ALBUM, album));
        assertEquals("", NowPlayingLink.albumLabel(video, recording));
        assertNotNull(NowPlayingLink.target(video, ARTIST, null));
        assertNull(NowPlayingLink.target(null, ARTIST, null));
        NativeTrack legacy = new NativeTrack("song_id_102", "Track", "Artist", "Release", 155, "", false);
        assertNull(NowPlayingLink.target(legacy, ALBUM, album));
    }
}
