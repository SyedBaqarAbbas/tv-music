package dev.ytmusictv.nativeapp.ui;

import static android.view.View.MeasureSpec.*;
import static org.junit.Assert.*;

import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class NativeLyricsPanelTest {
    @Test public void switchingModesResizesExistingLinesAndKeepsTheActiveCue() {
        var panel = new NativeLyricsPanel(RuntimeEnvironment.getApplication(), new NativeLyricsPanel.Clock() {
            public long position() { return 2000; }
            public long duration() { return 8000; }
            public boolean playing() { return false; }
            public void seek(long position) { fail(); }
        });
        String words = "A long line that wraps across several rows on a small television";
        ReflectionHelpers.callInstanceMethod(panel, "parseSynced", ReflectionHelpers.ClassParameter.from(
                String.class, "[00:01]" + words + "\n[00:04]Next line"));
        ReflectionHelpers.setField(panel, "visible", true);
        panel.updateClock();
        RecyclerView lines = ReflectionHelpers.getField(panel, "list");
        for (boolean video : new boolean[]{false, true, false}) {
            panel.setVideoMode(video);
            panel.measure(makeMeasureSpec(332, EXACTLY), makeMeasureSpec(video ? 270 : 432, EXACTLY));
            panel.layout(0, 0, 332, panel.getMeasuredHeight());
            TextView active = (TextView) lines.findViewHolderForAdapterPosition(0).itemView;
            TextView next = (TextView) lines.findViewHolderForAdapterPosition(1).itemView;
            assertEquals(words, active.getText().toString());
            assertEquals(video ? 15 : 22, active.getTextSize(), 0);
            assertEquals(video ? 14 : 19, next.getTextSize(), 0);
            assertTrue(active.getLineCount() > 1);
            assertTrue(active.getBottom() <= lines.getHeight());
            assertEquals(0, active.getLayout().getEllipsisCount(active.getLineCount() - 1));
        }
        panel.stop();
    }
}
