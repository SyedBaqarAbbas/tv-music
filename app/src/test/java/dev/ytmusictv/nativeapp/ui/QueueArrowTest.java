package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;

import android.os.Bundle;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.playback.QueueOrder;
import dev.ytmusictv.nativeapp.ui.NativeTvActivity.Entry;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class QueueArrowTest {
    // Duplicate recordings still have distinct queue entry IDs.
    private final NativeTrack song = new NativeTrack("song_id_100", "Song", "Artist", "", 60, "", false);
    private Entry row(String id) { return new Entry(id, song, id.equals("now"), false); }

    private List<String> move(Bundle args) {
        assertNotNull(args);
        return QueueOrder.moveUpcoming(List.of("now", "a", "b", "c"), "now",
                args.getString("entryId"), args.getString("beforeEntryId"));
    }

    @Test public void retainedArrowsUseTheRefreshedQueue() {
        Entry bound = row("b");
        var refreshed = List.of(row("now"), row("a"), row("b"), row("c"));
        assertEquals(List.of("now", "b", "a", "c"), move(bound.shiftArgs(refreshed, -1)));
        assertEquals(List.of("now", "a", "c", "b"), move(bound.shiftArgs(refreshed, 1)));
        assertEquals(List.of("now", "b", "a", "c"), move(row("a").shiftArgs(refreshed, 1)));
    }

    @Test public void staleArrowsCannotMoveRemovedOrCurrentRowsOrCrossTheEnds() {
        var refreshed = List.of(row("now"), row("a"), row("b"));
        assertNull(row("gone").shiftArgs(refreshed, 1));
        assertNull(new Entry("now", song, false, false).shiftArgs(refreshed, 1));
        assertNull(row("a").shiftArgs(refreshed, -1));
        assertNull(row("b").shiftArgs(refreshed, 1));
    }
}
