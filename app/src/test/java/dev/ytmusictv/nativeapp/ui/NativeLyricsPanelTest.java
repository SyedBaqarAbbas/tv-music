package dev.ytmusictv.nativeapp.ui;

import static android.view.View.MeasureSpec.*;
import static org.junit.Assert.*;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.provider.Settings;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class NativeLyricsPanelTest {
    private static final class Player implements NativeLyricsPanel.Clock {
        long time;
        boolean playing = true;
        final NativeLyricsPanel panel;
        final RecyclerView lines;

        Player() {
            var tv = Robolectric.buildActivity(NativeTvActivity.class).get();
            tv.theme = TvTheme.JADE;
            tv.face = TvTheme.Face.INTER;
            tv.largeType = tv.sleek = true;
            panel = new NativeLyricsPanel(tv, this);
            lines = ReflectionHelpers.getField(panel, "list");
            StringBuilder cues = new StringBuilder();
            for (int i = 0; i < 14; i++) {
                cues.append("[00:").append(i == 8 ? "17.20" : Integer.toString(10 + i)).append("]");
                cues.append(i == 5 ? "A longer cue that wraps onto a second line" : "Cue " + i).append('\n');
            }
            ReflectionHelpers.callInstanceMethod(panel, "parseSynced",
                    ReflectionHelpers.ClassParameter.from(String.class, cues.toString()));
            ReflectionHelpers.setField(panel, "visible", true);
            tick(15400);
            tick(15990);
        }

        public long position() { return time; }
        public long duration() { return 25000; }
        public boolean playing() { return playing; }
        public void seek(long position) { time = position; }

        void tick(long ms) {
            time = ms;
            panel.updateClock();
            panel.measure(makeMeasureSpec(486, EXACTLY), makeMeasureSpec(498, EXACTLY));
            panel.layout(0, 0, 486, 498);
        }

        TextView line(int index) {
            return (TextView) lines.findViewHolderForAdapterPosition(index).itemView;
        }
    }

    @Test public void outgoingLineShrinksAndFadesWhileTheNextLineRisesWithoutRewrapping() {
        var player = new Player();
        int top = player.line(5).getTop();
        int wraps = player.line(5).getLineCount();
        assertTrue(wraps > 1);
        player.tick(16000);
        assertEquals(1f, player.line(5).getScaleX(), .001f);
        assertEquals(1f, player.line(5).getAlpha(), .001f);
        assertEquals(TvTheme.JADE.accent, player.line(5).getCurrentTextColor());
        assertEquals(26f / 33f, player.line(6).getScaleX(), .001f);
        assertEquals(top, player.line(5).getTop());
        player.tick(16280);
        int halfway = player.line(5).getTop();
        assertTrue(halfway < top);
        assertEquals(.524f, player.line(5).getAlpha(), .001f);
        assertEquals(.776f, player.line(6).getAlpha(), .001f);
        assertEquals(29.5f / 33f, player.line(5).getScaleY(), .001f);
        assertEquals(player.line(5).getScaleY(), player.line(6).getScaleX(), .001f);
        player.tick(16560);
        assertTrue(player.line(5).getTop() < halfway);
        assertEquals(wraps, player.line(5).getLineCount());
        assertEquals(26f / 33f, player.line(5).getScaleX(), .001f);
        assertEquals(.3f, player.line(5).getAlpha(), .001f);
        assertEquals(1f, player.line(6).getScaleX(), 0);
        assertEquals(1f, player.line(6).getAlpha(), 0);
        player.panel.stop();
    }

    @Test public void focusTransfersBeforeTheScrollFinishes() {
        var player = new Player();
        player.tick(16000);
        assertEquals(.3f, player.line(6).getAlpha(), .001f);
        player.tick(16225);
        assertEquals(.65f, player.line(5).getAlpha(), .001f);
        assertEquals(.65f, player.line(6).getAlpha(), .001f);
        player.tick(16450);
        assertEquals(.3f, player.line(5).getAlpha(), .001f);
        assertEquals(1f, player.line(6).getAlpha(), 0);
        assertTrue(player.line(6).getScaleX() < 1f);
        player.panel.stop();
    }

    // Measure the rendered glyph edges independently of the opacity applied by RecyclerView.
    private static int softEdges(TextView row) {
        var pixels = Bitmap.createBitmap(row.getWidth(), row.getHeight(), Bitmap.Config.ARGB_8888);
        row.draw(new Canvas(pixels));
        int edges = 0, solid = 0;
        for (int y = 0; y < pixels.getHeight(); y++) {
            for (int x = 0; x < pixels.getWidth(); x++) {
                int alpha = Color.alpha(pixels.getPixel(x, y));
                if (alpha > 235) solid++;
                else if (alpha >= 20) edges++;
            }
        }
        assertTrue("The line must still contain legible text", solid > 20);
        return edges;
    }

    @Test public void inactiveTextIsSoftOnlyWhileFollowingTimedLyrics() {
        var player = new Player();
        int blurred = softEdges(player.line(6));
        player.line(5).performClick();
        assertEquals(1f, player.line(6).getAlpha(), 0);
        int sharp = softEdges(player.line(6));
        assertTrue("Blur should soften the glyph edges", blurred > sharp * 1.3);
        ((android.widget.Button) ReflectionHelpers.getField(player.panel, "follow")).performClick();
        assertEquals(.3f, player.line(6).getAlpha(), .001f);
        assertEquals(blurred, softEdges(player.line(6)));
        player.tick(16000);
        assertEquals(blurred, softEdges(player.line(6)));
        player.tick(16999);
        int current = softEdges(player.line(6));
        assertTrue("The active line should be sharp", current < blurred);
        player.tick(500);
        assertEquals(1f, player.line(6).getAlpha(), 0);
        player.panel.stop();
    }

    @Test public void pausingSeekingBrowsingAndClosingLeaveNoPartialTransition() {
        var player = new Player();
        player.tick(16120);
        player.playing = false;
        player.tick(16130);
        assertEquals(1f, player.line(6).getScaleX(), 0);
        player.playing = true;
        player.tick(19100);
        assertEquals(1f, player.line(9).getScaleX(), 0);
        player.tick(20120);
        assertTrue(player.line(10).getScaleX() < 1f);
        player.line(9).performClick();
        assertEquals(19000, player.position());
        int top = player.line(9).getTop();
        player.tick(19000);
        player.tick(20100);
        assertEquals(top, player.line(9).getTop());
        assertEquals(1f, player.line(10).getScaleX(), 0);
        player.panel.stop();

        var closing = new Player();
        closing.tick(16150);
        closing.panel.stop();
        closing.tick(17200);
        assertEquals(1f, closing.line(6).getScaleX(), 0);
        assertEquals(.3f, closing.line(5).getAlpha(), .001f);
    }

    @Test public void shortCuesFinishInTimeForTheNextLine() {
        var player = new Player();
        player.tick(16000);
        player.tick(16560);
        player.tick(17100);
        assertEquals(29.5f / 33f, player.line(7).getScaleX(), .001f);
        player.tick(17200);
        assertEquals(1f, player.line(7).getScaleX(), .001f);
        assertEquals(26f / 33f, player.line(8).getScaleX(), .001f);
        player.panel.stop();
    }

    @Test public void zeroSystemAnimationScaleSwitchesImmediately() {
        var player = new Player();
        Settings.Global.putFloat(player.panel.getContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 0);
        player.tick(16000);
        assertEquals(.3f, player.line(5).getAlpha(), .001f);
        assertEquals(1f, player.line(6).getScaleX(), 0);
        player.panel.stop();
    }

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
            assertEquals(video ? 15 : 29, active.getTextSize(), 0);
            assertEquals(video ? 14 : 23, next.getTextSize() * next.getScaleY(), .001f);
            assertTrue(active.getLineCount() > 1);
            assertTrue(active.getBottom() <= lines.getHeight());
            assertEquals(0, active.getLayout().getEllipsisCount(active.getLineCount() - 1));
        }
        panel.stop();
    }
}
