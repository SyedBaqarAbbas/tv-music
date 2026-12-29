package dev.ytmusictv.nativeapp.ui;

import static android.view.View.MeasureSpec.*;
import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.os.Bundle;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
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
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class NowPlayingControlsTest {
    @Implements(value = MediaController.class, isInAndroidSdk = false, callThroughByDefault = false)
    public static class PausedController {
        private long position = 50_000;
        @Implementation protected long getCurrentPosition() { return position; }
        @Implementation protected long getDuration() { return 100_000; }
        @Implementation protected void seekTo(long ms) { position = ms; }
    }

    @Test @Config(shadows = PausedController.class)
    public void dpadUpdatesBothRailsAndTheirTimestampsWhilePaused() {
        var activity = Robolectric.buildActivity(NativeTvActivity.class).create();
        var app = activity.get();
        try {
            var controller = Shadow.newInstanceOf(MediaController.class);
            setField(app, "controller", controller);
            SeekBar seek = getField(app, "seek"), full = getField(app, "fullscreenSeek");
            TextView elapsed = getField(app, "time"), total = getField(app, "endTime");
            assertTrue(seek.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)));
            assertEquals(60_000, controller.getCurrentPosition());
            assertEquals(seek.getMax() * 6 / 10, seek.getProgress());
            assertEquals("1:00", elapsed.getText().toString());
            assertEquals("1:40", total.getText().toString());

            setField(app, "fullscreen", true);
            setField(app, "fullscreenControlsVisible", true);
            assertTrue(full.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT)));
            assertEquals(50_000, controller.getCurrentPosition());
            assertEquals(full.getMax() / 2, full.getProgress());
            TextView both = getField(app, "fullscreenTime");
            assertEquals("0:50 / 1:40", both.getText().toString());
        } finally {
            setField(app, "controller", null);
            activity.destroy();
        }
    }

    private void pressInfo(NativeTvActivity app) {
        int key = KeyEvent.KEYCODE_INFO;
        assertTrue(app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key)));
        assertTrue(app.dispatchKeyEvent(new KeyEvent(0, 100, KeyEvent.ACTION_DOWN, key, 1)));
        assertTrue(app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key)));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private void checkInfoShortcut(boolean sleek) {
        new ThemeStore(RuntimeEnvironment.getApplication()).setSleek(sleek);
        var activity = Robolectric.buildActivity(NativeTvActivity.class).create().visible().windowFocusChanged(true);
        var app = activity.get();
        try {
            setField(app, "foreground", true);
            View panel = getField(app, "lyrics"), button = getField(app, "lyricsButton");
            View play = getField(app, "play");
            // Lyrics can still be enabled after navigating away from the player.
            setField(app, "lyricsShown", true);
            pressInfo(app);
            assertTrue(panel.isShown());
            assertTrue(play.requestFocusFromTouch());
            pressInfo(app);
            assertFalse(panel.isShown());
            assertTrue(play.hasFocus());
            assertTrue(button.isShown());
            button.performClick();
            assertTrue(panel.isShown());
            pressInfo(app);
            assertFalse(panel.isShown());
            app.onBackPressed();
            assertFalse(play.isShown());
        } finally {
            setField(app, "foreground", false);
            activity.destroy();
        }
    }

    @Test public void infoTogglesClassicLyricsOncePerPress() { checkInfoShortcut(false); }

    @Test public void infoTogglesSleekLyricsOncePerPress() { checkInfoShortcut(true); }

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
        new ThemeStore(RuntimeEnvironment.getApplication()).setSleek(false);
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
                assertEquals(control == getField(app, "play") ? 44 : 36, control.getWidth());
                assertEquals(control.getWidth(), control.getHeight());
                assertEquals(seek.getId(), control.getNextFocusDownId());
            }
        } finally { activity.destroy(); }
    }
}
