package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.os.Looper;
import android.view.View;
import android.widget.Button;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import dev.ytmusictv.nativeapp.model.NativeArtistPage;
import dev.ytmusictv.nativeapp.model.NativeCollection;
import dev.ytmusictv.nativeapp.model.NativeSongPage;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider.Callback;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi", shadows = ArtistSongScrollTest.Catalogue.class)
public class ArtistSongScrollTest {
    @Implements(value = NativeMusicProvider.class, isInAndroidSdk = false)
    public static class Catalogue {
        NativeSongPage first;
        Callback<NativeSongPage> pending;
        int requests;

        @Implementation protected void artist(NativeCollection artist, Callback<NativeArtistPage> callback) {
            callback.onSuccess(new NativeArtistPage(artist, List.of(), true, first));
        }

        @Implementation protected void moreSongs(NativeSongPage page, Callback<NativeSongPage> callback) {
            requests++;
            if (page.buffered()) callback.onSuccess(page.reveal());
            else pending = callback;
        }
    }

    private ActivityController<NativeTvActivity> host;
    private NativeTvActivity app;
    private Catalogue catalogue;
    private RecyclerView list;
    private LinearLayoutManager layout;

    @Before public void create() {
        host = Robolectric.buildActivity(NativeTvActivity.class).create().visible();
        app = host.get();
        setField(app, "foreground", true);
        setField(app, "resumed", true);
        catalogue = Shadow.extract(getField(app, "provider"));
        list = getField(app, "artistList");
        layout = (LinearLayoutManager) list.getLayoutManager();
    }

    @After public void destroy() { host.destroy(); }

    private static List<NativeTrack> songs(int from, int to) {
        var songs = new ArrayList<NativeTrack>();
        for (int i=from; i<to; i++)
            songs.add(new NativeTrack("song_id_" + (100+i), "Song " + i, "Artist", "", 180, "", false));
        return songs;
    }

    private void settle() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));
    }

    private void open(int count) {
        catalogue.first = NativeSongPage.artist(songs(0, count), "VLsongs", "", "");
        var artist = new NativeCollection("UC_artist", "Artist", "", "", NativeCollection.Kind.ARTIST);
        callInstanceMethod(app, "openCollection", ClassParameter.from(NativeCollection.class, artist));
        settle();
    }

    @Test public void loadsOnlyOneBatchAtFiveRemainingAndKeepsFocus() {
        open(20);
        assertEquals(0, catalogue.requests);
        // Stop with six songs left, then bring the next row into view.
        int height = list.getChildAt(1).getTop() - list.getChildAt(0).getTop();
        list.scrollBy(0, 14 * height - (list.getHeight() - list.getPaddingTop() - list.getPaddingBottom()));
        settle();
        assertEquals(13, layout.findLastVisibleItemPosition());
        assertEquals(0, catalogue.requests);
        View focused = getField(list.findViewHolderForAdapterPosition(13), "main");
        assertTrue(focused.requestFocusFromTouch());
        list.scrollBy(0, height);
        settle();
        assertEquals(14, layout.findLastVisibleItemPosition());
        assertEquals(1, catalogue.requests);
        list.scrollBy(0, height);
        settle();
        assertEquals(1, catalogue.requests);
        catalogue.pending.onSuccess(catalogue.first.append(songs(20, 70), ""));
        settle();
        assertSame(focused, list.findFocus());
        assertEquals(41, list.getAdapter().getItemCount()); // 40 tracks and the footer
        list.scrollToPosition(38);
        settle();
        assertEquals(2, catalogue.requests);
        assertEquals(61, list.getAdapter().getItemCount());
        list.scrollToPosition(59);
        settle();
        assertEquals(3, catalogue.requests);
        assertEquals(70, list.getAdapter().getItemCount());
    }

    @Test public void shortPreviewRetriesOnlyOnShowMoreAndFollowsTheFirstNewSong() {
        open(5);
        assertEquals(1, catalogue.requests);
        catalogue.pending.onError("Offline.");
        list.scrollToPosition(5);
        settle();
        assertEquals(1, catalogue.requests);
        Button retry = (Button) list.findViewHolderForAdapterPosition(5).itemView;
        assertEquals("Show more", retry.getText());
        assertTrue(retry.requestFocusFromTouch());
        retry.performClick();
        assertEquals(2, catalogue.requests);
        catalogue.pending.onSuccess(catalogue.first.append(songs(5, 12), ""));
        settle();
        assertEquals(12, list.getAdapter().getItemCount());
        assertEquals(5, list.getChildAdapterPosition(list.getFocusedChild()));
    }

    @Test public void leavingSongsRejectsLateResultsAndDuplicatePagesDoNotLoop() {
        open(5);
        Callback<NativeSongPage> late = catalogue.pending;
        ((Button) getField(app, "artistReleasesTab")).performClick();
        late.onSuccess(catalogue.first.append(songs(5, 12), ""));
        settle();
        assertEquals(0, list.getAdapter().getItemCount());
        ((Button) getField(app, "artistSongsTab")).performClick();
        settle();
        assertEquals(2, catalogue.requests);
        catalogue.pending.onSuccess(catalogue.first.append(songs(0, 5), "more"));
        list.scrollToPosition(5);
        settle();
        assertEquals(2, catalogue.requests);
        assertEquals(6, list.getAdapter().getItemCount());
    }

    @Test public void pauseAndBackResumeLoadingOnTheSameViewport() {
        open(5);
        app.onPause();
        catalogue.pending.onSuccess(catalogue.first.append(songs(5, 12), ""));
        settle();
        assertEquals(6, list.getAdapter().getItemCount());
        assertEquals(1, catalogue.requests);
        app.onResume();
        settle();
        assertEquals(2, catalogue.requests);
        Map<?, Button> destinations = getField(app, "destinations");
        destinations.forEach((screen, button) -> { if (screen.toString().equals("HOME")) button.performClick(); });
        settle();
        app.onBackPressed();
        settle();
        assertEquals(3, catalogue.requests);
    }

    @Test public void downFromTheLastPreviewSongReachesTheFirstNewSong() {
        open(5);
        View last = getField(list.findViewHolderForAdapterPosition(4), "main");
        assertTrue(last.requestFocusFromTouch());
        settle();
        catalogue.pending.onSuccess(catalogue.first.append(songs(0, 34), ""));
        settle();
        assertSame(last, list.findFocus());
        View down = last.focusSearch(View.FOCUS_DOWN);
        assertTrue(down.requestFocus(View.FOCUS_DOWN));
        settle();
        assertEquals(5, list.getChildAdapterPosition(list.getFocusedChild()));
        assertSame(down, getField(list.findViewHolderForAdapterPosition(5), "main"));
        assertEquals(1, catalogue.requests);
    }
}
