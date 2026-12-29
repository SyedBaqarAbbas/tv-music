package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.time.Duration;
import java.util.Map;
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

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class FavouritesPageTest {
    private ActivityController<NativeTvActivity> host;
    private NativeTvActivity app;

    @Before public void create() {
        new ThemeStore(RuntimeEnvironment.getApplication()).setSleek(false);
        host = Robolectric.buildActivity(NativeTvActivity.class).create().visible();
        app = host.get();
        setField(app, "foreground", true);
        // Robolectric's Activity shadow stores its own focus instead of reading the window.
        var decor = app.getWindow().getDecorView();
        decor.getViewTreeObserver().addOnGlobalFocusChangeListener(
                (previous, focused) -> Shadows.shadowOf(app).setCurrentFocus(focused));
        settle();
    }

    @After public void destroy() { host.destroy(); }

    private void settle() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150));
    }

    private Button destination(String label) {
        Map<?, Button> destinations = getField(app, "destinations");
        return destinations.values().stream().filter(b -> label.contentEquals(b.getContentDescription()))
                .findFirst().orElseThrow();
    }

    private void open(String label) {
        Button button = destination(label);
        assertTrue(button.requestFocusFromTouch());
        button.performClick();
        settle();
    }

    private View focus() {
        return app.getWindow().getDecorView().findFocus();
    }

    private void press(int keyCode) {
        app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        settle();
    }

    @Test public void collapsedRailOpensAnEmptyPageAndBackPreservesHome() {
        Button favourites = destination("Favourites");
        Button handle = getField(app, "controlsHandle");
        LinearLayout nav = getField(app, "nav");
        assertTrue(handle.getBottom() <= nav.getHeight() - nav.getPaddingBottom());
        assertNull(getField(app, "favouriteRows"));
        handle.performClick();
        settle();
        assertEquals("", favourites.getText().toString());
        assertNotNull(favourites.getCompoundDrawables()[0]);
        assertSame(favourites, destination("Search").focusSearch(View.FOCUS_DOWN));
        open("Favourites");
        assertTrue(favourites.isSelected());
        assertEquals("Find music", ((Button) focus()).getText().toString());
        assertTrue(((View) getField(app, "favouritesEmpty")).isShown());
        app.onBackPressed();
        settle();
        assertSame(favourites, focus());
        assertTrue(destination("Home").isSelected());
        assertTrue(((Button) getField(app, "likedTab")).isSelected());
        press(KeyEvent.KEYCODE_FORWARD);
        assertTrue(favourites.isSelected());
        press(KeyEvent.KEYCODE_MENU);
        assertSame(favourites, focus());
        assertEquals("Favourites", favourites.getText().toString());
    }

    @Test public void backFollowsTheSameRecordingAfterSavingAnotherEarlierInTheAlphabet() {
        new TvFavourites(app).set(new NativeTrack("song_id_100", "Zebra", "Artist", "", 100, "", false), true);
        open("Favourites");
        RecyclerView grid = getField(app, "favouritesList");
        assertTrue(grid.hasFocus());
        destination("Now Playing").performClick();
        settle();
        setField(app, "playing", new NativeTrack("song_id_101", "Ant", "Artist", "", 100, "", false));
        callInstanceMethod(app, "toggleFavourite");
        app.onBackPressed();
        settle();
        assertEquals(2, grid.getAdapter().getItemCount());
        var holder = grid.findViewHolderForAdapterPosition(1);
        assertSame(getField(holder, "main"), focus());
        assertEquals("Zebra", ((TextView) getField(holder, "title")).getText().toString());
    }

    @Test public void focusesSavedCardsAndKeepsTheHomeGridInSyncWhenTheLastSongIsRemoved() {
        var song = new NativeTrack("song_id_100", "One", "Artist", "", 100, "", false);
        new TvFavourites(app).set(song, true);
        open("Favourites");
        RecyclerView grid = getField(app, "favouritesList");
        assertEquals(1, grid.getAdapter().getItemCount());
        assertFalse(((View) getField(app, "favouritesEmpty")).isShown());
        var holder = grid.findViewHolderForAdapterPosition(0);
        assertSame(getField(holder, "main"), focus());
        assertEquals(song.title, ((TextView) getField(holder, "title")).getText().toString());
        press(KeyEvent.KEYCODE_MENU);
        assertEquals(6, ((GridLayoutManager) grid.getLayoutManager()).getSpanCount());
        open("Home");
        ((Button) getField(app, "favouritesTab")).performClick();
        settle();
        RecyclerView home = getField(app, "libraryList");
        assertEquals(1, home.getAdapter().getItemCount());
        open("Favourites");
        assertTrue(grid.hasFocus());
        // Navigate with the song still focused, as happens on playback.
        destination("Now Playing").performClick();
        settle();
        setField(app, "playing", song);
        callInstanceMethod(app, "toggleFavourite");
        app.onBackPressed();
        settle();
        assertTrue(destination("Favourites").isSelected());
        assertEquals(0, grid.getAdapter().getItemCount());
        assertEquals(0, home.getAdapter().getItemCount());
        assertEquals("Find music", ((Button) focus()).getText().toString());
    }
}
