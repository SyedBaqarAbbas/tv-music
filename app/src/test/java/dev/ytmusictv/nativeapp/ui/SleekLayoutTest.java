package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.app.Dialog;
import android.graphics.Rect;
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
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SleekLayoutTest {
    private ActivityController<NativeTvActivity> host;
    private NativeTvActivity app;
    private final NativeTrack song = new NativeTrack("example", "Afterglow", "Northline", "Night Drives", 238, "", false);

    @Before public void create() {
        new ThemeStore(RuntimeEnvironment.getApplication()).setSleek(true);
        host = Robolectric.buildActivity(NativeTvActivity.class).create().visible();
        app = host.get();
        setField(app, "playing", song);
        callInstanceMethod(app, "updateHome");
        idle();
    }

    @After public void close() { host.destroy(); }

    private void idle() { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150)); }

    private View view(String name) { return getField(app, name); }

    private Rect bounds(View v) {
        int[] point = new int[2];
        v.getLocationOnScreen(point);
        return new Rect(point[0], point[1], point[0] + v.getWidth(), point[1] + v.getHeight());
    }

    private void click(String name) {
        View v = view(name);
        assertTrue(name, v.isShown());
        v.requestFocusFromTouch();
        assertTrue(name, v.performClick());
        idle();
    }

    private void checkTransport(int diameter) {
        LinearLayout controls = getField(app, "nowControls");
        for (int i : new int[]{0, 2, 3, 4, 6}) {
            Button b = (Button) controls.getChildAt(i);
            assertTrue(b.isShown());
            assertNotNull(NativeUi.startIcon(b));
            assertTrue(NativeUi.startIcon(b).getBounds().width() > 0);
        }
        Button play = getField(app, "play");
        NativeUi.playing(play, true);
        assertEquals(diameter, NativeUi.startIcon(play).getBounds().width());
        NativeUi.playing(play, false);
        assertEquals(diameter, NativeUi.startIcon(play).getBounds().width());
    }

    @Test public void libraryAndMenuRevealEveryDestinationWithoutTakingShelfSpace() {
        assertEquals(new Rect(310, 0, 960, 336), bounds(view("heroArt")));
        assertFalse(view("mini").isShown());
        assertFalse(view("nav").isShown());
        assertEquals("Open player", ((TextView) view("heroPlay")).getText().toString());
        RecyclerView shelf = getField(app, "libraryList");
        assertEquals(6, ((GridLayoutManager) shelf.getLayoutManager()).getSpanCount());
        click("mastLibrary");
        Dialog drawer = getField(app, "libraryDrawer");
        assertTrue(drawer.isShowing());
        Map<?, Button> links = getField(app, "destinations");
        for (Button b : links.values()) {
            assertTrue(b.isShown());
            assertTrue(b.getBottom() <= view("nav").getHeight());
        }
        links.values().stream().filter(b -> "Preferences".contentEquals(b.getContentDescription()))
                .findFirst().orElseThrow().performClick();
        idle();
        assertFalse(drawer.isShowing());
        assertTrue(view("mini").isShown());
        app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU));
        idle();
        assertTrue(drawer.isShowing());
        drawer.dismiss();
        click("mastHome");
        assertFalse(view("mini").isShown());
    }

    @Test public void lyricsReusesThePlayerAndBackRestoresTheFullControls() {
        click("heroPlay");
        assertEquals(new Rect(56, 125, 392, 461), bounds(view("artFrame")));
        assertFalse(view("heroArt").isShown());
        assertFalse(view("mini").isShown());
        assertTrue(view("artistLink").isShown());
        assertTrue(view("albumLink").isShown());
        checkTransport(26);
        assertTrue(bounds(view("seek")).bottom <= bounds(view("play")).top);
        assertSame(view("seek"), view("play").focusSearch(View.FOCUS_UP));
        assertSame(view("lyricsButton"), view("play").focusSearch(View.FOCUS_DOWN));
        click("lyricsButton");
        assertEquals(new Rect(110, 116, 294, 300), bounds(view("artFrame")));
        assertEquals(416, bounds(view("lyrics")).left);
        assertTrue(view("lyrics").isShown());
        assertTrue(view("play").isShown());
        checkTransport(20);
        assertFalse(view("nowHeader").isShown());
        assertTrue(bounds(view("play")).right < bounds(view("lyrics")).left);
        assertTrue(view("play").requestFocusFromTouch());
        view("play").dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN));
        idle();
        assertTrue(view("modeButton").isShown());
        app.onBackPressed();
        idle();
        assertFalse(view("lyrics").isShown());
        assertTrue(view("lyricsButton").isShown());
        assertEquals(336, view("artFrame").getWidth());
        checkTransport(26);
        assertEquals(7, ((LinearLayout) view("nowControls")).getChildCount());
    }

    @Test public void videoAndQualityControlsStayAccessibleWithLyricsAndFullScreen() {
        click("heroPlay");
        setField(app, "videoMode", true);
        callInstanceMethod(app, "updateNow");
        idle();
        assertTrue(view("video").isShown());
        assertTrue(view("fullScreenButton").isShown());
        assertTrue(view("qualityButton").isShown());
        click("lyricsButton");
        assertTrue(view("fullScreenButton").isShown());
        assertTrue(view("qualityButton").isShown());
        assertTrue(bounds(view("video")).right < bounds(view("lyrics")).left);
        SleekPlayer player = getField(app, "sleekPlayer");
        setField(app, "fullscreen", true);
        callInstanceMethod(app, "applyFullscreenLayout");
        player.render(true, true, true, song.title);
        idle();
        assertEquals(new Rect(0, 0, 960, 540), bounds(view("artFrame")));
        assertFalse(view("lyrics").isShown());
        assertFalse(view("mast").isShown());
        setField(app, "fullscreen", false);
        callInstanceMethod(app, "applyFullscreenLayout");
        callInstanceMethod(app, "updateNow");
        idle();
        assertTrue(view("mast").isShown());
        assertTrue(view("lyrics").isShown());
    }
}
