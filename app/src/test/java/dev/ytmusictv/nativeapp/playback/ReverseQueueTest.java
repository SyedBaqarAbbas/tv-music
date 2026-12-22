package dev.ytmusictv.nativeapp.playback;

import static dev.ytmusictv.nativeapp.playback.NativePlaybackCommands.*;
import static org.junit.Assert.*;

import android.os.Bundle;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class ReverseQueueTest {
    private static List<String> ids(Bundle snapshot) {
        List<String> ids = new ArrayList<>();
        for (Bundle row : snapshot.<Bundle>getParcelableArrayList("entries")) ids.add(row.getString("entryId"));
        return ids;
    }

    @Test public void reversesLiveOrderAndPreservesCurrentSourceAndPosition() {
        var context = RuntimeEnvironment.getApplication();
        try (var engine = new NativePlaybackEngine(context, (track, video) -> {
            throw new AssertionError("Reversing should not start playback");
        })) {
            NativeTrack song = new NativeTrack("song_id_100", "Song", "Artist", "", 60, "", false);
            engine.handle(ADD_COLLECTION, collectionArgs(List.of(song, song, song, song, song)));
            var player = engine.player;
            player.seekTo(1, 12_345);
            var current = player.getCurrentMediaItem();
            var base = ids(engine.snapshot());
            for (boolean shuffle : new boolean[]{false, true}) {
                player.setPlayWhenReady(!shuffle);
                var before = ids(engine.handle(SET_SHUFFLE, boolArgs(shuffle)));
                var after = engine.handle(REVERSE_UPCOMING, Bundle.EMPTY);
                var expected = List.of(before.get(0), before.get(1), before.get(4), before.get(3), before.get(2));
                assertEquals(expected, ids(after));
                assertEquals(expected, ids(new QueueCheckpoint(context).load()));
                assertEquals(shuffle ? base : expected, after.getStringArrayList("baseOrder"));
                assertEquals(before.get(4), player.getMediaItemAt(player.getNextMediaItemIndex()).mediaId);
                assertSame(current, player.getCurrentMediaItem());
                assertEquals(12_345, player.getCurrentPosition());
                assertEquals(!shuffle, player.getPlayWhenReady());
                assertEquals(shuffle, player.getShuffleModeEnabled());
                assertEquals(before, ids(engine.handle(REVERSE_UPCOMING, Bundle.EMPTY)));
            }
        }
    }
}
