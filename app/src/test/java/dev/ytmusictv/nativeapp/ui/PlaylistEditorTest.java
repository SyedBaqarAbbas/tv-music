package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.app.AlertDialog;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.remote.Library;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class PlaylistEditorTest {
    private ActivityController<NativeTvActivity> host;
    private NativeTvActivity app;
    private Library library;
    private final NativeTrack song = new NativeTrack("song_id_100", "Song", "Artist", "", 180, "", false);
    private final NativeTrack video = new NativeTrack("song_id_101", "Video", "Artist", "", 130, "", true);

    @Before public void setup() {
        host = Robolectric.buildActivity(NativeTvActivity.class).create().visible();
        app = host.get();
        setField(app, "foreground", true);
        setField(app, "resumed", true);
        library = new Library(app);
    }

    @After public void tearDown() { host.destroy(); }

    private void settle() throws Exception {
        ExecutorService worker = getField(getField(app, "playlistEditor"), "worker");
        worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
    }

    private AlertDialog panel() {
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private static <T extends View> T find(View v, Class<T> type, String label) {
        if (type.isInstance(v) && (label == null || label.contentEquals(((Button)v).getText()))) return type.cast(v);
        if (v instanceof ViewGroup group) {
            for (int i=0; i<group.getChildCount(); i++) {
                T match = find(group.getChildAt(i), type, label);
                if (match != null) return match;
            }
        }
        return null;
    }

    private void click(String label) {
        find(panel().getWindow().getDecorView(), Button.class, label).performClick();
    }

    private void submit(String title) throws Exception {
        find(panel().getWindow().getDecorView(), EditText.class, null).setText(title);
        panel().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        settle();
    }

    @Test public void savesDisplayedRecordingEvenWhenPlaybackAdvances() throws Exception {
        setField(app, "playing", song);
        callInstanceMethod(app, "playbackOptions");
        setField(app, "playing", video);
        click("Add to playlist");
        settle();
        submit("  ");
        assertTrue(library.lists().isEmpty());
        assertNotNull(find(panel().getWindow().getDecorView(), EditText.class, null).getError());
        submit("Mix");
        var saved = library.open(library.lists().get(0).id);
        assertEquals(song.videoId, saved.tracks.get(0).videoId);

        callInstanceMethod(app, "trackActions", ClassParameter.from(NativeTrack.class, video));
        click("Add to playlist");
        settle();
        panel().getListView().performItemClick(null, 1, 1);
        settle();
        assertEquals(video.videoId, library.open(saved.id).tracks.get(1).videoId);
    }

    @Test public void queueSnapshotIncludesCurrentAndUpcomingButNoHistory() throws Exception {
        List<NativeTvActivity.Entry> entries = getField(app, "entries");
        entries.add(new NativeTvActivity.Entry("past", video, false, true));
        entries.add(new NativeTvActivity.Entry("current", song, true, false));
        entries.add(new NativeTvActivity.Entry("next", video, false, false));
        callInstanceMethod(app, "saveQueue");
        entries.clear();
        settle();
        submit("Saved queue");
        var saved = library.open(library.lists().get(0).id);
        assertEquals(2, saved.count);
        assertEquals(song.videoId, saved.tracks.get(0).videoId);
        assertEquals(video.videoId, saved.tracks.get(1).videoId);
    }

    @Test public void pausePreventsLatePickerOpening() throws Exception {
        callInstanceMethod(app, "saveSong", ClassParameter.from(NativeTrack.class, video));
        app.onPause();
        settle();
        assertNull(getField(getField(app, "playlistEditor"), "panel"));
    }
}
