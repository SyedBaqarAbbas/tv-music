package dev.ytmusictv.nativeapp.ui;

import static android.view.View.MeasureSpec.*;
import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.webkit.CookieManager;
import android.widget.Button;
import android.widget.LinearLayout;
import androidx.media3.common.Player;
import androidx.recyclerview.widget.RecyclerView;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.MusicHttpShadow;
import java.util.ArrayList;
import java.util.Map;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class NowPlayingControlsTest {
    private void snapshot(NativeTvActivity app, String id, int repeat) {
        var track = new NativeTrack(id, "Open Skies", "Northline", "Golden Hour", 222, "", false);
        Bundle row = new Bundle();
        row.putBundle("track", track.toBundle());
        row.putString("entryId", "queue_" + id);
        row.putBoolean("current", true);
        Bundle snapshot = new Bundle();
        ArrayList<Bundle> entries = new ArrayList<>();
        entries.add(row);
        snapshot.putParcelableArrayList("entries", entries);
        snapshot.putInt("repeat", repeat);
        callInstanceMethod(app, "applySnapshot", ClassParameter.from(Bundle.class, snapshot));
    }

    private void awaitWrite(NativeTvActivity app) throws Exception {
        for (int i=0; i<200 && getField(app, "likeWriter")!=null; i++) {
            Thread.sleep(5);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertNull(getField(app, "likeWriter"));
    }

    @Test @Config(shadows = MusicHttpShadow.class)
    public void signedInHeartUpdatesBothListsAndKeepsTheTvCopyOnRejection() throws Exception {
        assertTrue(MusicHttpShadow.installed());
        var activity = Robolectric.buildActivity(NativeTvActivity.class).create();
        try {
            var app = activity.get();
            CookieManager.getInstance().setCookie("https://music.youtube.com", "SAPISID=test-only");
            Button heart = getField(app, "heart");
            ArrayList<NativeTrack> liked = getField(app, "library");
            TvFavourites saved = getField(app, "favourites");
            Button tab = getField(app, "favouritesTab");
            tab.performClick();
            RecyclerView grid = getField(app, "libraryList");
            assertEquals(0, grid.getAdapter().getItemCount());
            snapshot(app, "song_id_100", Player.REPEAT_MODE_OFF);
            NativeTrack original = getField(app, "playing");
            heart.performClick();
            snapshot(app, "song_id_101", Player.REPEAT_MODE_OFF);
            awaitWrite(app);
            assertEquals("https://music.youtube.com/youtubei/v1/like/like?prettyPrint=false", MusicHttpShadow.url);
            assertEquals(original.videoId, new JSONObject(MusicHttpShadow.body).getJSONObject("target").getString("videoId"));
            assertTrue(saved.contains(original));
            assertEquals(1, grid.getAdapter().getItemCount());
            assertEquals(original.videoId, liked.get(0).videoId);
            assertFalse(heart.isSelected());
            snapshot(app, original.videoId, Player.REPEAT_MODE_OFF);
            heart.performClick();
            awaitWrite(app);
            assertTrue(MusicHttpShadow.url.contains("/like/removelike?"));
            assertTrue(liked.isEmpty());
            assertFalse(saved.contains(original));
            assertEquals(0, grid.getAdapter().getItemCount());
            MusicHttpShadow.reject = true;
            heart.performClick();
            awaitWrite(app);
            assertTrue(heart.isSelected());
            assertTrue(saved.contains(original));
            assertTrue(liked.isEmpty());
        } finally { activity.destroy(); }
    }

    @Test public void heartFollowsTheRecordingAndRepeatFollowsTheSession() throws Exception {
        var activity = Robolectric.buildActivity(NativeTvActivity.class).create();
        try {
            var app = activity.get();
            Button heart = getField(app, "heart"), repeat = getField(app, "nowRepeat");
            Button queueRepeat = getField(app, "repeatButton");
            assertFalse(heart.isEnabled());
            snapshot(app, "song_id_100", Player.REPEAT_MODE_ONE);
            assertTrue(heart.isEnabled());
            assertEquals("Repeat one", repeat.getContentDescription());
            assertEquals(queueRepeat.getText(), repeat.getContentDescription());
            heart.performClick();
            assertTrue(heart.isSelected());
            // No Music cookies. The TV save still survives the account check.
            awaitWrite(app);
            snapshot(app, "song_id_101", Player.REPEAT_MODE_ALL);
            assertFalse(heart.isSelected());
            assertTrue(repeat.isSelected());
            assertEquals("Repeat all", repeat.getContentDescription());
            snapshot(app, "song_id_100", Player.REPEAT_MODE_OFF);
            assertTrue(heart.isSelected());
            assertFalse(repeat.isSelected());
            Button tab = getField(app, "favouritesTab");
            tab.performClick();
            RecyclerView grid = getField(app, "libraryList");
            assertEquals(1, grid.getAdapter().getItemCount());
            heart.performClick();
            assertFalse(heart.isSelected());
            assertEquals(0, grid.getAdapter().getItemCount());
        } finally { activity.destroy(); }
    }

    @Test public void transportButtonsFitAboveTheSeekBarWithTheRailExpanded() {
        var activity = Robolectric.buildActivity(NativeTvActivity.class).create();
        try {
            var app = activity.get();
            snapshot(app, "song_id_100", Player.REPEAT_MODE_ONE);
            Map<?, Button> destinations = getField(app, "destinations");
            destinations.forEach((screen, button) -> { if (screen.toString().equals("NOW")) button.performClick(); });
            LinearLayout root = getField(app, "root"), row = getField(app, "nowControls");
            root.measure(makeMeasureSpec(960, EXACTLY), makeMeasureSpec(540, EXACTLY));
            root.layout(0, 0, 960, 540);
            View seek = getField(app, "seek");
            assertEquals(7, row.getChildCount());
            for (int i=0; i<row.getChildCount(); i++) {
                View control = row.getChildAt(i);
                assertTrue(control.getLeft() >= 0 && control.getRight() <= row.getWidth());
                assertTrue(control.getWidth() >= 34);
                assertEquals(seek.getId(), control.getNextFocusDownId());
            }
        } finally { activity.destroy(); }
    }
}
