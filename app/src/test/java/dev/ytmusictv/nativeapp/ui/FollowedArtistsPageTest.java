package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import dev.ytmusictv.nativeapp.model.NativeArtistPage;
import dev.ytmusictv.nativeapp.model.NativeCollection;
import dev.ytmusictv.nativeapp.model.NativeSongPage;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider.Callback;
import java.time.Duration;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi", shadows = FollowedArtistsPageTest.Catalogue.class)
public class FollowedArtistsPageTest {
    @Implements(value = NativeMusicProvider.class, isInAndroidSdk = false)
    public static class Catalogue {
        @Implementation protected void library(Callback<List<NativeTrack>> callback) {
            callback.onSignInRequired(false);
        }

        @Implementation protected void artist(NativeCollection artist, Callback<NativeArtistPage> callback) {
            if (artist.id.equals("UC_offline")) {
                callback.onError("Offline");
                return;
            }
            callback.onSuccess(new NativeArtistPage(artist, List.of(), true,
                    NativeSongPage.artist(List.of(), "", "", "")));
        }
    }

    private ActivityController<NativeTvActivity> host;
    private NativeTvActivity app;
    private RecyclerView grid;
    private Button tab, follow;
    private TextView hint;

    @Before public void create() {
        host = Robolectric.buildActivity(NativeTvActivity.class).create().visible();
        app = host.get();
        setField(app, "foreground", true);
        setField(app, "resumed", true);
        // Robolectric keeps Activity.getCurrentFocus() separate from the real view tree.
        var shadow = Shadows.shadowOf(app);
        app.getWindow().getDecorView().getViewTreeObserver()
                .addOnGlobalFocusChangeListener((before, after) -> shadow.setCurrentFocus(after));
        grid = getField(app, "libraryList");
        tab = getField(app, "followedTab");
        follow = getField(app, "followArtist");
        hint = getField(app, "libraryHint");
        settle();
    }

    @After public void destroy() { host.destroy(); }

    private void settle() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));
    }

    private NativeCollection artist(String id) {
        return new NativeCollection(id, "Artist " + id, "", "", NativeCollection.Kind.ARTIST);
    }

    private void open(NativeCollection artist) {
        callInstanceMethod(app, "openCollection", ClassParameter.from(NativeCollection.class, artist));
        settle();
    }

    private void click(View view) {
        assertTrue(view.isShown());
        assertTrue(view.requestFocusFromTouch());
        assertTrue(view.performClick());
        settle();
    }

    private void back() {
        app.onBackPressed();
        settle();
    }

    private View card(int index) {
        return getField(grid.findViewHolderForAdapterPosition(index), "main");
    }

    @Test public void emptySectionOffersArtistSearchAndKeepsItsFocusOnBack() {
        Button favourites = getField(app, "favouritesTab");
        assertSame(tab, favourites.focusSearch(View.FOCUS_RIGHT));
        click(tab);
        assertTrue(tab.isSelected());
        assertFalse(favourites.isSelected());
        assertTrue(hint.isShown());
        assertTrue(hint.getText().toString().contains("Follow"));
        Button find = getField(app, "findArtists");
        assertSame(find, tab.focusSearch(View.FOCUS_RIGHT));
        click(find);
        assertTrue(((Button) getField(app, "artistsFilter")).isSelected());
        back();
        assertSame(find, app.getCurrentFocus());
        click(favourites);
        assertFalse(find.isShown());
        assertFalse(tab.isSelected());
    }

    @Test public void signedOutFollowSurvivesRestartAndBackAfterUnfollowingTheLastArtist() {
        NativeCollection artist = artist("UC_one");
        open(artist);
        assertEquals("Follow", follow.getText());
        click(follow);
        assertEquals("Unfollow", follow.getText());
        assertTrue(follow.isFocused());
        host.destroy();
        create();
        click(tab);
        assertFalse(hint.isShown());
        assertEquals(1, grid.getAdapter().getItemCount());
        assertSame(card(0), tab.focusSearch(View.FOCUS_DOWN));
        click(card(0));
        assertEquals(artist.id, ((NativeCollection) getField(app, "selectedArtist")).id);
        assertEquals("Unfollow", follow.getText());
        back();
        assertSame(card(0), app.getCurrentFocus());
        click(card(0));
        click(follow);
        back();
        assertTrue(tab.isSelected());
        assertTrue(tab.isFocused());
        assertTrue(hint.isShown());
        assertEquals(0, grid.getAdapter().getItemCount());
        app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_FORWARD));
        settle();
        assertTrue(follow.isShown());
        assertEquals("Follow", follow.getText());
    }

    @Test public void removingTheLastCardInARowRestoresFocusOnItsNeighbour() {
        var library = new TvFollowedArtists(app);
        library.follow(artist("UC_1"));
        library.follow(artist("UC_2"));
        click(tab);
        assertSame(card(1), card(0).focusSearch(View.FOCUS_RIGHT));
        click(card(1));
        click(follow);
        back();
        assertEquals(1, grid.getAdapter().getItemCount());
        assertSame(card(0), app.getCurrentFocus());
        click(card(0));
        assertEquals("UC_1", ((NativeCollection) getField(app, "selectedArtist")).id);
        back();
        click(getField(app, "likedTab"));
        assertFalse(tab.isSelected());
        assertEquals(0, grid.getAdapter().getItemCount());
        click(tab);
        assertEquals(1, grid.getAdapter().getItemCount());
    }

    @Test public void followingFromSearchUpdatesAnAlreadyOpenedGridInAlphabeticalOrder() {
        click(tab);
        open(artist("UC_z"));
        click(follow);
        back();
        open(artist("UC_a"));
        click(follow);
        back();
        assertEquals(2, grid.getAdapter().getItemCount());
        click(card(0));
        assertEquals("UC_a", ((NativeCollection) getField(app, "selectedArtist")).id);
        back();
        click(card(1));
        assertEquals("UC_z", ((NativeCollection) getField(app, "selectedArtist")).id);
    }

    @Test public void offlineArtistCanStillBeRemoved() {
        new TvFollowedArtists(app).follow(artist("UC_offline"));
        click(tab);
        click(card(0));
        assertEquals("Offline", ((TextView) getField(app, "status")).getText());
        click(follow);
        back();
        assertTrue(tab.isFocused());
        assertEquals(0, grid.getAdapter().getItemCount());
    }
}
