package dev.ytmusictv.nativeapp.playback;

import static dev.ytmusictv.nativeapp.playback.NativePlaybackCommands.*;
import static org.junit.Assert.*;

import android.os.Bundle;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class RecordingLinksTest {
    @Test public void queueRoundTripKeepsSeparateLinksForDuplicateRecordingsAndReadsLegacyEntries() {
        var context = RuntimeEnvironment.getApplication();
        var linked = new NativeTrack("song_id_100", "Song", "Artist", "Release", 60, "",
                NativeTrack.Type.SONG, "UC_artist", "MPRE_release");
        var legacy = new NativeTrack(linked.videoId, "Song", "Artist", "Release", 60, "", false);
        try (var engine = new NativePlaybackEngine(context, (track, video) -> {
            throw new AssertionError("Queue edit should not start playback");
        })) {
            engine.handle(ADD_COLLECTION, collectionArgs(List.of(linked, legacy)));
            Bundle saved = new QueueCheckpoint(context).load();
            List<Bundle> rows = saved.getParcelableArrayList("entries");
            NativeTrack first = NativeTrack.fromBundle(rows.get(0).getBundle("track"));
            NativeTrack second = NativeTrack.fromBundle(rows.get(1).getBundle("track"));
            assertEquals(linked.artistId, first.artistId);
            assertEquals(linked.albumId, first.albumId);
            assertEquals(first.videoId, second.videoId);
            assertEquals("", second.artistId);
            assertEquals("", second.albumId);
        }
    }
}
