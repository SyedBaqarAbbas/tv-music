package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.getField;

import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import dev.ytmusictv.nativeapp.playback.PlaybackDiagnostics;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class PlaybackLogsPreferenceTest {
    @Test public void canOptInOnClassicAndClearFromSleek() {
        var context = RuntimeEnvironment.getApplication();
        var logs = new PlaybackDiagnostics(context);
        var theme = new ThemeStore(context);
        for (boolean sleek : new boolean[]{false, true}) {
            theme.setSleek(sleek);
            var host = Robolectric.buildActivity(NativeTvActivity.class).create().visible().windowFocusChanged(true);
            try {
                NativeTvActivity app = host.get();
                Map<?, View> links = getField(app, "destinations");
                links.values().stream().filter(b -> "Preferences".contentEquals(b.getContentDescription()))
                        .findFirst().orElseThrow().performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                TextView badge = getField(app, "playbackLogsValue");
                View row = (View) badge.getParent();
                LinearLayout page = (LinearLayout) row.getParent();
                assertTrue(badge.isShown());
                assertEquals(logs.isEnabled() ? "On" : "Off", badge.getText().toString());
                assertTrue(row.requestFocusFromTouch());
                assertTrue(row.performClick());
                assertTrue(row.hasFocus());
                assertEquals(sleek ? "Off" : "On", badge.getText().toString());
                assertEquals(!sleek, logs.isEnabled());
                if (!sleek) {
                    logs.record(PlaybackDiagnostics.Event.PLAYBACK_FAILED);
                    assertFalse(logs.read().isEmpty());
                } else {
                    assertEquals("", logs.read());
                }
                for (int i = 0; i < page.getChildCount(); i++) {
                    View child = page.getChildAt(i);
                    assertTrue(child.getHeight() > 0);
                    assertTrue(child.getBottom() <= page.getHeight());
                }
            } finally {
                host.destroy();
            }
        }
    }
}
