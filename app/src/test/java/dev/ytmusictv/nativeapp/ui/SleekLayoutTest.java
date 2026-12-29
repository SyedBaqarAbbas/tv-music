package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.playback.PlaybackWaveform;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicIntegerArray;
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
        ThemeStore prefs = new ThemeStore(RuntimeEnvironment.getApplication());
        prefs.setSleek(true);
        prefs.setQuietButtons(false);
        prefs.select(TvTheme.JADE, TvTheme.Face.SPACE, true);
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
        for (int i = 0; i < controls.getChildCount(); i++) {
            View b = controls.getChildAt(i);
            if (b == view("play") || !b.isShown()) continue;
            assertEquals(36, b.getWidth());
            assertEquals(b.getWidth(), b.getHeight());
            assertTrue(b.getLeft() >= 0 && b.getRight() <= controls.getWidth());
            assertEquals(9f, ((GradientDrawable) b.getBackground().getCurrent()).getCornerRadius(), 0f);
        }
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

    private void checkWavePeaks(PlaybackWaveform loud, boolean focused) {
        SeekBar bar = getField(app, "seek");
        if (focused) {
            assertTrue(bar.requestFocusFromTouch());
            bar.setBackground(null); // Measure the wave separately from the focus ring.
        }
        WaveTrack wave = (WaveTrack) bar.getProgressDrawable();
        wave.bind(loud, null);
        int width = bar.getWidth(), height = bar.getHeight();
        Bitmap frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(frame);
        for (long time : new long[]{50_000, 50_119, 50_368, 50_500}) {
            wave.showPosition(time, 100_000);
            frame.eraseColor(0);
            bar.draw(canvas);
            int top = height, bottom = -1;
            for (int y = 0; y < height; y++) {
                for (int x = width / 10; x < width * 4 / 10; x++) {
                    if ((frame.getPixel(x, y) >>> 24) > 16) {
                        top = Math.min(top, y);
                        bottom = Math.max(bottom, y);
                        break;
                    }
                }
            }
            String extent = top + ".." + bottom + " of " + height + ", track " + wave.getBounds();
            int margin = focused ? NativeUi.dp(app, 2.5f) : 0;
            assertTrue(extent, top > margin && bottom < height - 1 - margin);
            assertTrue(extent, bottom - top > height / 2);
        }
    }

    @Test public void loudPeaksStayInsideThePlayerAndLyricsTimelines() {
        var loud = new PlaybackWaveform();
        callInstanceMethod(loud, "listen", ClassParameter.from(boolean.class, true), ClassParameter.from(long.class, 100_000L));
        AtomicIntegerArray peaks = getField(getField(loud, "current"), "peaks");
        for (int i = 0; i < peaks.length(); i++) peaks.set(i, 8193);
        click("heroPlay");
        checkWavePeaks(loud, false);
        click("lyricsButton");
        checkWavePeaks(loud, false);
        checkWavePeaks(loud, true);
    }

    @Test @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    public void loudPeaksFitAt1080p() {
        loudPeaksStayInsideThePlayerAndLyricsTimelines();
    }

    @Test public void playAllUsesTheSameFilledPillAndFocusRingAcrossCollections() {
        Object playlists = getField(app, "playlists");
        for (View button : new View[]{view("playArtist"), view("playAlbum"), getField(playlists, "playAll")}) {
            int height = button.getLayoutParams().height;
            assertEquals(34, height);
            button.setEnabled(true);
            var background = button.getBackground();
            background.setState(new int[]{android.R.attr.state_enabled});
            GradientDrawable fill = (GradientDrawable) background.getCurrent();
            assertEquals(app.theme.accent, fill.getColor().getDefaultColor());
            assertTrue(fill.getCornerRadius() >= height / 2f);
            background.setState(new int[]{android.R.attr.state_enabled, android.R.attr.state_focused});
            LayerDrawable focused = (LayerDrawable) background.getCurrent();
            assertEquals(fill.getCornerRadius(), ((GradientDrawable) focused.getDrawable(0)).getCornerRadius(), 0f);
        }
    }

    @Test public void videoAndQualityControlsStayAccessibleWithLyricsAndFullScreen() {
        click("heroPlay");
        setField(app, "videoMode", true);
        setField(app, "videoQuality", 720);
        callInstanceMethod(app, "updateNow");
        idle();
        assertTrue(view("video").isShown());
        assertTrue(view("fullScreenButton").isShown());
        assertTrue(view("qualityButton").isShown());
        for (String name : new String[]{"qualityButton", "fullscreenQuality"}) {
            TextView quality = (TextView) view(name);
            assertEquals("Quality · 720p", quality.getText().toString());
            assertEquals(34, quality.getLayoutParams().height);
        }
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
