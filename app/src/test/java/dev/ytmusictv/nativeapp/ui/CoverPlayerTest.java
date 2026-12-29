package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class CoverPlayerTest {
    @Test public void transitionCanRetargetMidFadeAndStopsAtTheExpectedGradient() {
        AtomicInteger tint = new AtomicInteger();
        CoverBackdrop background = new CoverBackdrop(tint::set);
        ValueAnimator fade = getField(background, "fade");
        background.transitionTo(Color.BLUE);
        fade.setCurrentFraction(.5f);
        int middle = tint.get();
        assertNotEquals(CoverColors.FALLBACK, middle);
        assertNotEquals(CoverColors.accent(Color.BLUE), middle);
        background.transitionTo(Color.RED);
        assertEquals(middle, tint.get());
        background.finish();
        assertFalse(fade.isStarted());
        assertEquals(CoverColors.accent(Color.RED), tint.get());
        background.transitionTo(Color.RED);
        assertFalse(fade.isStarted());

        Bitmap bitmap = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888);
        background.setBounds(0, 0, 960, 540);
        background.draw(new Canvas(bitmap));
        int base = CoverColors.BACKGROUND;
        assertEquals(Color.red(TvTheme.blend(base, Color.RED, .21f)), Color.red(bitmap.getPixel(0, 270)), 1);
        assertEquals(Color.red(TvTheme.blend(base, Color.RED, .025f)), Color.red(bitmap.getPixel(959, 270)), 1);
    }

    private NativeTrack cachedTrack(NativeArtworkView.Loader loader, String id, int color) {
        String url = "https://example.invalid/" + id;
        Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        for (int size : new int[]{96, 288, 640, 720}) loader.cache.put(url + "#" + size, bitmap);
        return new NativeTrack(id, id, "", "", 250, url, false);
    }

    private void settle(NativeArtworkView.Loader loader, CoverBackdrop backdrop) throws Exception {
        loader.worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        backdrop.finish();
    }

    private void checkFocusedPlay(View play, int accent) {
        assertTrue(play.requestFocusFromTouch());
        Bitmap face = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        var background = play.getBackground();
        var original = background.copyBounds();
        background.setBounds(0, 0, 64, 64);
        background.draw(new Canvas(face));
        background.setBounds(original);
        assertEquals(accent, face.getPixel(32, 32));
        assertEquals(accent, face.getPixel(1, 32));
    }

    private void checkPlayer(boolean sleek) throws Exception {
        ThemeStore prefs = new ThemeStore(RuntimeEnvironment.getApplication());
        prefs.setSleek(sleek);
        prefs.select(TvTheme.DYNAMIC, prefs.face(), prefs.large());
        var host = Robolectric.buildActivity(NativeTvActivity.class).create().visible().windowFocusChanged(true);
        NativeTvActivity app = host.get();
        try {
            NativeArtworkView.Loader loader = getField(app, "covers");
            CoverBackdrop backdrop = getField(app, "coverBackdrop");
            TextView state = getField(app, "playbackState");
            WaveTrack wave = getField(app, "seekTrack");
            View root = getField(app, "root");
            View scene = sleek ? (View) root.getParent() : root;
            NativeTrack red = cachedTrack(loader, "rose", Color.RED);
            NativeTrack blue = cachedTrack(loader, "sea", Color.BLUE);
            setField(app, "playing", red);
            setField(app, "foreground", true);
            loader.setRunning(true);
            app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_INFO));
            app.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_INFO));
            settle(loader, backdrop);
            assertSame(backdrop, scene.getBackground());
            if (sleek) assertNull(root.getBackground());
            assertEquals(CoverColors.accent(Color.RED), state.getCurrentTextColor());
            checkFocusedPlay(getField(app, "play"), state.getCurrentTextColor());
            assertEquals(state.getCurrentTextColor(), (int) getField(wave, "accent"));

            // The previous cover may have completed on the worker just before a skip.
            setField(app, "playing", blue);
            callInstanceMethod(app, "updateNow");
            setField(app, "playing", red);
            callInstanceMethod(app, "updateNow");
            settle(loader, backdrop);
            assertEquals(CoverColors.accent(Color.RED), state.getCurrentTextColor());

            setField(app, "videoMode", true);
            setField(app, "playing", blue);
            callInstanceMethod(app, "updateNow");
            settle(loader, backdrop);
            assertEquals(CoverColors.accent(Color.BLUE), state.getCurrentTextColor());
            checkFocusedPlay(getField(app, "play"), state.getCurrentTextColor());
            assertEquals(state.getCurrentTextColor(), (int) getField(wave, "accent"));

            setField(app, "playing", null);
            callInstanceMethod(app, "updateNow");
            settle(loader, backdrop);
            assertEquals(CoverColors.FALLBACK, state.getCurrentTextColor());
            if (sleek) app.onBackPressed();
            app.onBackPressed();
            assertSame(backdrop, scene.getBackground());
            backdrop.transitionTo(Color.GREEN);
            callInstanceMethod(app, "onPause");
            assertFalse(((ValueAnimator) getField(backdrop, "fade")).isStarted());
        } finally {
            setField(app, "foreground", false);
            host.destroy();
        }
    }

    private void play(NativeTvActivity app, NativeTrack track) {
        Bundle entry = new Bundle();
        entry.putBundle("track", track.toBundle());
        entry.putString("entryId", track.videoId);
        entry.putBoolean("current", true);
        ArrayList<Bundle> rows = new ArrayList<>();
        rows.add(entry);
        Bundle snapshot = new Bundle();
        snapshot.putParcelableArrayList("entries", rows);
        callInstanceMethod(app, "applySnapshot", ClassParameter.from(Bundle.class, snapshot));
    }

    private void visit(NativeTvActivity app, String name) {
        Map<?, View> buttons = getField(app, "destinations");
        buttons.values().stream().filter(b -> name.contentEquals(b.getContentDescription()))
                .findFirst().orElseThrow().performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private void checkBrowsing(boolean sleek) throws Exception {
        ThemeStore prefs = new ThemeStore(RuntimeEnvironment.getApplication());
        prefs.setSleek(sleek);
        prefs.select(TvTheme.DYNAMIC, prefs.face(), prefs.large());
        var host = Robolectric.buildActivity(NativeTvActivity.class).create().visible().windowFocusChanged(true);
        NativeTvActivity app = host.get();
        try {
            NativeArtworkView.Loader loader = getField(app, "covers");
            CoverBackdrop backdrop = getField(app, "coverBackdrop");
            View root = getField(app, "root");
            View scene = sleek ? (View) root.getParent() : root;
            NativeTrack red = cachedTrack(loader, "rose", Color.RED);
            NativeTrack blue = cachedTrack(loader, "sea", Color.BLUE);
            setField(app, "foreground", true);
            loader.setRunning(true);
            play(app, red);
            settle(loader, backdrop);
            assertSame(backdrop, scene.getBackground());
            assertEquals(CoverColors.accent(Color.RED), backdrop.accent());
            assertTrue(((View) getField(app, "heroArt")).isShown());
            checkFocusedPlay(getField(app, "heroPlay"), backdrop.accent());
            visit(app, "Queue");
            settle(loader, backdrop);
            assertEquals(CoverColors.accent(Color.RED), backdrop.accent());
            play(app, blue);
            settle(loader, backdrop);
            int accent = CoverColors.accent(Color.BLUE);
            assertEquals(accent, backdrop.accent());
            checkFocusedPlay(getField(app, "miniPlay"), accent);
            Map<?, TextView> destinations = getField(app, "destinations");
            TextView queue = destinations.values().stream()
                    .filter(v -> "Queue".contentEquals(v.getContentDescription())).findFirst().orElseThrow();
            if (sleek) callInstanceMethod(app, "openLibraryDrawer");
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(150, TimeUnit.MILLISECONDS);
            assertTrue(queue.isAttachedToWindow());
            assertEquals(accent, queue.getTextColors().getColorForState(
                    new int[]{android.R.attr.state_enabled, android.R.attr.state_selected}, 0));
            if (sleek) ((android.app.Dialog) getField(app, "libraryDrawer")).dismiss();
            for (String page : new String[]{"Search", "Preferences", "Remote Guide", "Home", "Now Playing"}) {
                visit(app, page);
                settle(loader, backdrop);
                assertSame(backdrop, scene.getBackground());
                assertEquals(page, accent, backdrop.accent());
                if (page.equals("Home")) checkFocusedPlay(getField(app, "heroPlay"), accent);
                if (page.equals("Now Playing")) checkFocusedPlay(getField(app, "play"), accent);
            }
            visit(app, "Queue");
            play(app, red);
            play(app, blue);
            settle(loader, backdrop);
            assertEquals(accent, backdrop.accent());
            play(app, new NativeTrack("plain", "Plain", "", "", 120, "", false));
            settle(loader, backdrop);
            assertEquals(CoverColors.FALLBACK, backdrop.accent());
        } finally {
            setField(app, "foreground", false);
            host.destroy();
        }
    }

    @Test public void classicFollowsPlaybackAcrossPages() throws Exception { checkBrowsing(false); }
    @Test public void sleekFollowsPlaybackAcrossPages() throws Exception { checkBrowsing(true); }
    @Test public void classicUsesTheVisibleCoversColor() throws Exception { checkPlayer(false); }

    @Test public void sleekUsesTheVisibleCoversColor() throws Exception { checkPlayer(true); }
}
