package dev.ytmusictv.nativeapp.ui;

import static android.view.KeyEvent.*;
import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.media3.session.MediaController;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.MusicHttpShadow;
import java.time.Duration;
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
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi",
        shadows = {HoldOkTest.Playback.class, MusicHttpShadow.class})
public class HoldOkTest {
    @Implements(value = MediaController.class, isInAndroidSdk = false, callThroughByDefault = false)
    public static class Playback {
        boolean running = true;
        int calls;
        @Implementation protected boolean isPlaying() { return running; }
        @Implementation protected void play() { running = true; calls++; }
        @Implementation protected void pause() { running = false; calls++; }
    }

    private ActivityController<NativeTvActivity> host;
    private NativeTvActivity app;
    private Playback playback;
    private View button;
    private int taps;

    @Before public void create() {
        host = Robolectric.buildActivity(NativeTvActivity.class).create().visible().windowFocusChanged(true);
        app = host.get();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        app.getWindow().getDecorView().getViewTreeObserver()
                .addOnGlobalFocusChangeListener((before, after) -> Shadows.shadowOf(app).setCurrentFocus(after));
        button = getField(app, "heroPlay");
        button.setOnClickListener(v -> taps++);
        assertTrue(button.requestFocusFromTouch());
        // Sleek can already have focus here, so the listener above need not fire.
        Shadows.shadowOf(app).setCurrentFocus(app.getWindow().getDecorView().findFocus());
        MediaController controller = Shadow.newInstanceOf(MediaController.class);
        playback = Shadow.extract(controller);
        setField(app, "controller", controller);
        setField(app, "playing", new NativeTrack("song_id_100", "Open Skies", "Northline", "", 180, "", false));
        setField(app, "foreground", true);
        setField(app, "resumed", true);
    }

    @After public void close() {
        setField(app, "controller", null);
        setField(app, "foreground", false);
        setField(app, "resumed", false);
        host.destroy();
    }

    private void waitForHold() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout() + 20));
    }

    @Test public void tapStillClicksAndHoldingWithoutRepeatsPausesOnce() {
        app.dispatchKeyEvent(new KeyEvent(ACTION_DOWN, KEYCODE_DPAD_CENTER));
        app.dispatchKeyEvent(new KeyEvent(ACTION_UP, KEYCODE_DPAD_CENTER));
        waitForHold();
        assertEquals(1, taps);
        assertEquals(0, playback.calls);
        app.dispatchKeyEvent(new KeyEvent(ACTION_DOWN, KEYCODE_DPAD_CENTER));
        waitForHold();
        assertFalse(playback.running);
        assertTrue(app.dispatchKeyEvent(new KeyEvent(ACTION_UP, KEYCODE_DPAD_CENTER)));
        assertFalse(button.isPressed());
        assertEquals(1, taps);
        assertEquals(1, playback.calls);
    }

    @Test public void flaggedRepeatResumesOnlyOnceAndSwallowsRelease() {
        playback.running = false;
        KeyEvent down = new KeyEvent(ACTION_DOWN, KEYCODE_ENTER);
        app.dispatchKeyEvent(down);
        assertTrue(app.dispatchKeyEvent(changeTimeRepeat(down, down.getEventTime(), 1, FLAG_LONG_PRESS)));
        assertTrue(playback.running);
        assertTrue(app.dispatchKeyEvent(changeTimeRepeat(down, down.getEventTime(), 2)));
        waitForHold();
        assertTrue(app.dispatchKeyEvent(new KeyEvent(ACTION_UP, KEYCODE_ENTER)));
        assertEquals(1, playback.calls);
        assertEquals(0, taps);
    }

    @Test public void existingLongClickOwnsTheGesture() {
        button.setOnLongClickListener(v -> true);
        app.dispatchKeyEvent(new KeyEvent(ACTION_DOWN, KEYCODE_DPAD_CENTER));
        assertNull(getField(app, "okTarget"));
        waitForHold();
        app.dispatchKeyEvent(new KeyEvent(ACTION_UP, KEYCODE_DPAD_CENTER));
        assertEquals(0, playback.calls);
    }

    @Test public void releaseAfterDeadlineStillTogglesOnceWhenTimerHasNotRun() {
        long start = android.os.SystemClock.uptimeMillis();
        app.dispatchKeyEvent(new KeyEvent(start, start, ACTION_DOWN, KEYCODE_DPAD_CENTER, 0));
        long end = start + ViewConfiguration.getLongPressTimeout() + 1;
        assertTrue(app.dispatchKeyEvent(new KeyEvent(start, end, ACTION_UP, KEYCODE_DPAD_CENTER, 0)));
        waitForHold();
        assertEquals(1, playback.calls);
        assertEquals(0, taps);
    }

    @Test public void losingWindowFocusCancelsBothActions() {
        app.dispatchKeyEvent(new KeyEvent(ACTION_DOWN, KEYCODE_DPAD_CENTER));
        host.windowFocusChanged(false);
        waitForHold();
        host.windowFocusChanged(true);
        app.dispatchKeyEvent(new KeyEvent(ACTION_UP, KEYCODE_DPAD_CENTER));
        assertEquals(0, playback.calls);
        assertEquals(0, taps);
    }
}
