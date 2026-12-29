package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionResult;
import androidx.recyclerview.widget.RecyclerView;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.playback.NativePlaybackCommands;
import dev.ytmusictv.nativeapp.remote.Library;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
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
        new ThemeStore(RuntimeEnvironment.getApplication()).setQuietButtons(false);
        host = Robolectric.buildActivity(NativeTvActivity.class).create().visible();
        app = host.get();
        setField(app, "foreground", true);
        setField(app, "resumed", true);
        // Robolectric stores Activity focus independently of the actual focus hierarchy.
        app.getWindow().getDecorView().getViewTreeObserver()
                .addOnGlobalFocusChangeListener((before, after) -> Shadows.shadowOf(app).setCurrentFocus(after));
        library = new Library(app);
    }

    @After public void tearDown() { setField(app, "controller", null); host.destroy(); }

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
        Map<?, Button> destinations = getField(app, "destinations");
        destinations.values().stream().filter(b -> "Queue".contentEquals(b.getContentDescription()))
                .findFirst().get().performClick();
        settle();
        Button save = find(app.getWindow().getDecorView(), Button.class, "Save queue");
        assertTrue(save.isShown());
        assertEquals(0, save.getLayout().getEllipsisCount(0));
        assertTrue(save.getRight() <= ((View) save.getParent()).getWidth());
        save.performClick();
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

    private RecyclerView list() {
        return getField(getField(app, "playlists"), "list");
    }

    private void showPlaylists() throws Exception {
        Map<?, Button> destinations = getField(app, "destinations");
        Button navigation = destinations.values().stream()
                .filter(b -> "Playlists".contentEquals(b.getContentDescription())).findFirst().get();
        navigation.performClick();
        settle();
    }

    private void action(String name) throws Exception {
        View page = getField(getField(app, "playlists"), "page");
        Button button = find(page, Button.class, name);
        assertTrue(button.isShown());
        assertTrue(button.isEnabled());
        button.performClick();
        settle();
    }

    private View row(int position, String control) {
        return getField(list().findViewHolderForAdapterPosition(position), control);
    }

    @Test public void spotifyStartsOnTheTvWithoutPairingOrOpeningABrowserBeforeConfirmation() throws Exception {
        showPlaylists();
        action("Spotify");
        Object spotify = getField(getField(app, "playlists"), "spotify");
        ExecutorService worker = getField(spotify, "worker");
        worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
        settle();
        AlertDialog prompt = panel();
        assertEquals("Sign in on TV", prompt.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
        prompt.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        settle();
        assertNull(Shadows.shadowOf(app).getNextStartedActivity());
        assertTrue(library.lists().isEmpty());
        action("New playlist");
        submit("A local list");
        Button spotifyButton = getField(getField(app, "playlists"), "spotifyButton");
        assertFalse(spotifyButton.isShown());
    }

    @Test public void createsEmptyListsAndRequiresConfirmationBeforeDeleting() throws Exception {
        showPlaylists();
        assertEquals(0, list().getAdapter().getItemCount());
        action("New playlist");
        submit("New mix");
        assertEquals("New mix", library.lists().get(0).title);
        assertEquals(0, list().getAdapter().getItemCount());
        action("Rename");
        submit("Revised");
        assertEquals("Revised", library.lists().get(0).title);

        // Visit the same playlist a second time, without backing out of its first visit.
        Map<?, Button> destinations = getField(app, "destinations");
        destinations.values().stream().filter(b -> "Queue".contentEquals(b.getContentDescription()))
                .findFirst().get().performClick();
        settle();
        showPlaylists();
        row(0, "main").performClick();
        settle();
        action("Delete");
        panel().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        settle();
        assertEquals(1, library.lists().size());
        action("Delete");
        panel().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        settle();
        settle();
        assertTrue(library.lists().isEmpty());
        assertEquals(0, list().getAdapter().getItemCount());
        app.onBackPressed();
        assertEquals("QUEUE", getField(app, "screen").toString());
        app.onBackPressed();
        settle();
        assertEquals("PLAYLISTS", getField(app, "screen").toString());
        assertEquals("", getField(getField(app, "playlists"), "id"));
        app.onBackPressed();
        assertEquals("HOME", getField(app, "screen").toString());
    }

    @Test public void reordersByOccurrenceAndRestoresTheSameListAcrossBackAndForward() throws Exception {
        library.save(null, "Alpha", List.of(video));
        var mix = library.save(null, "Mix", List.of(song, video, song));
        showPlaylists();
        assertEquals(2, list().getAdapter().getItemCount());
        View openButton = row(1, "actions");
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, openButton.getLayoutParams().width);
        assertEquals(34, openButton.getHeight());
        View open = row(1, "main");
        assertFalse(open.isLongClickable());
        assertTrue(open.requestFocusFromTouch());
        open.performClick();
        settle();
        assertEquals(3, list().getAdapter().getItemCount());
        assertEquals(36, row(2, "actions").getWidth());
        assertEquals(36, row(2, "actions").getHeight());
        assertTrue(row(2, "main").isLongClickable());
        row(2, "actions").performClick();
        click("Move up");
        settle();
        var moved = library.open(mix.id);
        assertEquals(video.videoId, moved.tracks.get(2).videoId);
        assertEquals("3. Video", ((android.widget.TextView) row(2, "title")).getText().toString());
        assertTrue(row(1, "actions").hasFocus());
        row(0, "main").performLongClick();
        click("Remove from playlist");
        settle();
        assertEquals(2, library.open(mix.id).count);
        assertEquals("2. Video", ((android.widget.TextView) row(1, "title")).getText().toString());
        app.onBackPressed();
        settle();
        assertTrue(row(1, "main").hasFocus());
        app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_FORWARD));
        settle();
        assertEquals(2, list().getAdapter().getItemCount());
        assertTrue(row(0, "actions").hasFocus());
    }

    @Test public void appendingFromTheSamePlaylistRetainsTheSongAction() throws Exception {
        var mix = library.save(null, "Mix", List.of(song, video));
        showPlaylists();
        row(0, "main").performClick();
        settle();
        assertTrue(row(1, "actions").requestFocusFromTouch());
        row(1, "actions").performClick();
        click("Add to playlist");
        settle();
        panel().getListView().performItemClick(null, 1, 1);
        settle();
        assertEquals(3, library.open(mix.id).count);
        assertEquals(3, list().getAdapter().getItemCount());
        assertTrue(row(1, "actions").hasFocus());
    }

    @Test public void stalePhoneEditsRequireRefreshBeforeChangingSongs() throws Exception {
        var mix = library.save(null, "Mix", List.of(song, video));
        showPlaylists();
        row(0, "main").performClick();
        settle();
        var changed = library.save(mix, "New name", List.of(video));
        row(0, "actions").performClick();
        click("Move down");
        settle();
        assertEquals(changed.version, library.open(mix.id).version);
        action("Refresh");
        assertEquals(1, list().getAdapter().getItemCount());
        row(0, "actions").performClick();
        click("Remove from playlist");
        settle();
        assertEquals(0, library.open(mix.id).count);
    }

    @Implements(value = MediaController.class, isInAndroidSdk = false, callThroughByDefault = false)
    public static class Playback {
        String command;
        ArrayList<Bundle> songs;
        @Implementation protected ListenableFuture<SessionResult> sendCustomCommand(SessionCommand action, Bundle args) {
            if (args.containsKey("tracks")) {
                command = action.customAction;
                songs = args.getParcelableArrayList("tracks");
            }
            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
        }
    }

    @Test @Config(shadows = Playback.class)
    public void submitsPlaylistInSavedOrderToEachPlaybackCommand() throws Exception {
        library.save(null, "Mix", List.of(video, song, video));
        showPlaylists();
        row(0, "main").performClick();
        settle();
        var controller = Shadow.newInstanceOf(MediaController.class);
        setField(app, "controller", controller);
        Playback playback = Shadow.extract(controller);
        action("Play next");
        assertEquals(NativePlaybackCommands.PLAY_NEXT_COLLECTION, playback.command);
        action("Add all to queue");
        assertEquals(NativePlaybackCommands.ADD_COLLECTION, playback.command);
        action("Play all");
        assertEquals(NativePlaybackCommands.PLAY_COLLECTION, playback.command);
        assertEquals(3, playback.songs.size());
        assertEquals(video.videoId, NativeTrack.fromBundle(playback.songs.get(0)).videoId);
        assertEquals(song.videoId, NativeTrack.fromBundle(playback.songs.get(1)).videoId);
        assertEquals(video.videoId, NativeTrack.fromBundle(playback.songs.get(2)).videoId);
        assertEquals("NOW", getField(app, "screen").toString());
    }
}
