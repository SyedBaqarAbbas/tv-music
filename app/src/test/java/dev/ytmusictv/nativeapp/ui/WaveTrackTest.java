package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import static org.robolectric.util.ReflectionHelpers.*;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.widget.SeekBar;
import dev.ytmusictv.nativeapp.playback.PlaybackWaveform;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.function.LongSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowChoreographer;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class WaveTrackTest {
    private static void advanceFrames(int count) {
        var main = shadowOf(Looper.getMainLooper());
        for (int i = 0; i < count; i++) main.idleFor(Duration.ofMillis(16));
    }

    @Test public void frameClockRunsOnlyDuringVisiblePlaybackAndPausesForSeeks() {
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
        var bar = new SeekBar(RuntimeEnvironment.getApplication());
        var track = new WaveTrack(bar);
        track.setVisible(true, false);
        var reads = new AtomicInteger();
        LongSupplier clock = () -> 50_000 + reads.incrementAndGet() * 33L;
        track.showPosition(50_000, 100_000);
        track.bind(null, clock);
        advanceFrames(62);
        int frames = reads.get();
        assertTrue("Frames per simulated second: " + frames, frames >= 29 && frames <= 31);
        assertTrue(bar.getProgress() > bar.getMax() / 2);

        track.bind(null, null);
        track.showPosition(10_000, 100_000);
        assertEquals(bar.getMax() / 10, bar.getProgress());
        advanceFrames(62);
        assertEquals(frames, reads.get());
        assertEquals(10_000L, (long) getField(track, "positionMs"));

        track.bind(null, clock);
        advanceFrames(5);
        assertTrue(reads.get() > frames);
        frames = reads.get();
        track.setVisible(false, false);
        advanceFrames(62);
        assertEquals(frames, reads.get());
        track.setVisible(true, false);
        advanceFrames(5);
        assertTrue(reads.get() > frames);
        track.bind(null, null);
    }

    private static Bitmap draw(WaveTrack track, int level, long ms) {
        Bitmap bitmap = Bitmap.createBitmap(320, 32, Bitmap.Config.ARGB_8888);
        track.setBounds(0, 0, 320, 32);
        track.setLevel(level);
        track.setPosition(ms);
        track.draw(new Canvas(bitmap));
        return bitmap;
    }

    private static int height(Bitmap bitmap, int start, int end) {
        int height = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = start; x < end; x++) {
                if ((bitmap.getPixel(x, y) >>> 24) > 100) height = Math.max(height, Math.abs(y - 16));
            }
        }
        return height;
    }

    @Test public void onlyThePlayedPartRipplesAndHeightsStayAtTheSameSongTime() {
        var track = new WaveTrack(new SeekBar(RuntimeEnvironment.getApplication()));
        var map = new PlaybackWaveform();
        callInstanceMethod(map, "listen", ClassParameter.from(boolean.class, true), ClassParameter.from(long.class, 100_000L));
        AtomicIntegerArray peaks = getField(getField(map, "current"), "peaks");
        // A loud passage at 25–37.5s, between quiet ones. The second half is unmeasured.
        for (int i = 0; i < 80; i++) peaks.set(i, i >= 40 && i < 60 ? 8193 : 1);
        track.bind(map, null);
        Bitmap start = draw(track, 0, 0);
        assertEquals(1, height(start, 6, 318));
        Bitmap half = draw(track, 5000, 50_000);
        assertEquals(TvTheme.JADE.inactive, half.getPixel(180, 16));
        assertEquals(1, height(half, 166, 318));
        assertEquals(0, half.getPixel(160, 16));
        assertTrue(height(half, 30, 70) < 4);
        assertTrue(height(half, 90, 110) > 11);
        // A quarter cycle later the downward crest at x=105 has moved left to x=100.
        Bitmap later = draw(track, 5037, 50_368);
        assertTrue(height(later, 99, 101) > 11);
        assertEquals(0, later.getPixel(100, 3));
        assertTrue(height(half, 99, 101) < 9);
        Bitmap afterSeek = draw(track, 9000, 90_000);
        assertTrue(height(afterSeek, 90, 110) > 11);
        assertTrue(height(afterSeek, 160, 260) < 5);
        assertTrue(half.sameAs(draw(track, 5000, 50_000)));
    }
}
