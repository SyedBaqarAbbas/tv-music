package dev.ytmusictv.nativeapp.playback;

import static dev.ytmusictv.nativeapp.playback.NativePlaybackCommands.*;
import static org.junit.Assert.*;

import androidx.media3.common.Player;
import dev.ytmusictv.nativeapp.model.NativeStreamResolver;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.model.PlaybackSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class PlaybackPreloaderTest {
    private static NativeTrack song(String id) {
        return new NativeTrack(id, id, "", "", 100, "", false);
    }

    // An in-memory scheme keeps these resolver tests offline. RangeMediaDataSourceTest covers HTTP.
    private static PlaybackSource stream(String id) {
        return new PlaybackSource("memory:///" + id, "", "", "", null, 0);
    }

    @Test public void followsTraversalAndFoldsOverlappingQueueAndSearchEntries() {
        var order = List.of("past", "now", "f", "e", "a", "b", "d", "c", "g");
        var tracks = new HashMap<String, NativeTrack>();
        for (String id : order) tracks.put(id, song(id));
        var results = List.of(song("x"), song("a"), song("z"), song("fourth"));
        var plan = PlaybackPreloader.targets(order, "now", tracks, false, results, song("hover"));
        assertEquals(List.of("hover", "f", "x", "a", "z", "e", "d", "c", "g"), new ArrayList<>(plan.keySet()));
        assertEquals(List.of("c", "g"), new ArrayList<>(PlaybackPreloader.targets(order, "d", tracks,
                false, List.of(), null).keySet()));
        assertEquals(List.of("past", "now", "f", "b", "d", "c"),
                new ArrayList<>(PlaybackPreloader.targets(order, "g", tracks, true, List.of(), null).keySet()));
        assertTrue(PlaybackPreloader.targets(List.of(), "", tracks, true, List.of(), null).isEmpty());
        assertTrue(PlaybackPreloader.targets(List.of("now"), "now", tracks, true, List.of(), null).isEmpty());
    }

    @Test public void sharedPhoneHintsRespectCacheSizeAndQueueReservations() {
        var order = List.of("now", "a", "b", "c", "middle", "d", "e", "f");
        var tracks = new HashMap<String, NativeTrack>();
        for (String id : order) tracks.put(id, song(id));
        var rows = List.of(song("a"), song("x"), song("x"), song("y"), song("z"), song("w"));
        var plan = PlaybackPreloader.targets(order, "now", tracks, false,
                List.of(song("1"), song("2"), song("3")), song("b"), rows, song("z"));
        assertEquals(List.of("b", "z", "a", "1", "2", "3", "x", "y", "c", "d", "e", "f"),
                new ArrayList<>(plan.keySet()));
    }

    @Test public void videoAndRepeatOneStillWarmManualSkipsWithoutChangingPlayback() throws Exception {
        var calls = new LinkedBlockingQueue<String>();
        try (var engine = new NativePlaybackEngine(RuntimeEnvironment.getApplication(), (track, video) -> {
            calls.add(track.videoId);
            return stream(track.videoId);
        })) {
            engine.handle(ADD_COLLECTION, collectionArgs(List.of(song("current"), song("a"), song("b"), song("c"),
                    song("middle"), song("d"), song("e"), song("f"))));
            engine.handle(SET_VIDEO, boolArgs(true));
            engine.handle(SET_REPEAT, repeatArgs(Player.REPEAT_MODE_ONE));
            engine.handle(APP_FOREGROUND, boolArgs(true));
            assertTrue(calls.isEmpty());
            engine.setBrowsePreloads(true, List.of(song("1"), song("2"), song("3"), song("4")), song("5"));
            for (String id : List.of("5", "a", "1", "2", "3", "b", "c", "d", "e", "f")) {
                assertEquals(id, calls.poll(3, TimeUnit.SECONDS));
            }
            engine.setBrowsePreloads(false, List.of(), null);
            assertTrue(calls.isEmpty());
            assertEquals(Player.STATE_IDLE, engine.player.getPlaybackState());
            assertEquals(0, engine.player.getCurrentMediaItemIndex());
            assertEquals(8, engine.player.getMediaItemCount());
            assertEquals(Player.REPEAT_MODE_ONE, engine.player.getRepeatMode());
            assertTrue(engine.snapshot().getBoolean("video"));
        }
    }

    @Test public void newTargetsReplacePendingWorkAndForegroundReusesTheSameResolution() throws Exception {
        var calls = new LinkedBlockingQueue<String>();
        var release = new CountDownLatch(1);
        var a = song("a");
        var b = song("b");
        var focus = song("focus");
        try (var preloader = new PlaybackPreloader((track, video) -> {
            calls.add(track.videoId);
            if (track == a) assertTrue(release.await(3, TimeUnit.SECONDS));
            return stream(track.videoId);
        }, false)) {
            preloader.update(PlaybackPreloader.targets(List.of(), "", Collections.emptyMap(), false, List.of(a,b), null), 0, false);
            assertEquals("a", calls.poll(3, TimeUnit.SECONDS));
            preloader.update(PlaybackPreloader.targets(List.of(), "", Collections.emptyMap(), false, List.of(a), focus), 0, false);
            assertEquals("memory:///b", preloader.resolve(b, 0).audioUrl);
            assertEquals("b", calls.poll());
            release.countDown();
            assertEquals("focus", calls.poll(3, TimeUnit.SECONDS));
            preloader.update(Collections.emptyMap(), 0, false);
            assertEquals("memory:///focus", preloader.resolve(song("focus"), 0).audioUrl);
            assertEquals("memory:///a", preloader.resolve(a, 0).audioUrl);
            assertTrue(calls.isEmpty());
            preloader.invalidate(a);
            preloader.resolve(a, 0);
            assertEquals("a", calls.poll());
            preloader.resolve(focus, 720);
            assertEquals("focus", calls.poll());
        } finally {
            release.countDown();
        }
    }

    @Test public void failureAndExpiryDoNotPoisonPlayOrLoopInTheBackground() throws Exception {
        var calls = new AtomicInteger();
        var finished = new CountDownLatch(1);
        try (var preloader = new PlaybackPreloader((track, video) -> {
            switch (calls.incrementAndGet()) {
                case 1: throw new IOException("network offline");
                case 2: return new PlaybackSource("memory:///expired", "", "", "", null, 1);
                case 3: finished.countDown(); break;
            }
            return stream("fresh");
        }, false)) {
            preloader.update(PlaybackPreloader.targets(List.of(), "", Collections.emptyMap(), false,
                    List.of(song("a"), song("b"), song("c")), null), 0, false);
            assertTrue(finished.await(3, TimeUnit.SECONDS));
            assertEquals("memory:///fresh", preloader.resolve(song("a"), 0).audioUrl);
            assertEquals("memory:///fresh", preloader.resolve(song("b"), 0).audioUrl);
            assertEquals(5, calls.get());
        }
    }

    @Test public void cachedVideoIsUsedOnceAndPictureRetriesRefreshItIndependently() throws Exception {
        var song = song("a");
        var resolved = new CountDownLatch(1);
        var warm = new PlaybackSource("memory:///audio", "memory:///video", "", "", null, 0);
        var resolver = new NativeStreamResolver() {
            @Override public PlaybackSource resolve(NativeTrack track, boolean video) {
                assertTrue(video);
                return new PlaybackSource("", "memory:///refreshed", "", "", null, 0);
            }
            @Override public PlaybackSource resolveForPreload(NativeTrack track, boolean video, int quality) {
                assertTrue(video);
                assertEquals(720, quality);
                resolved.countDown();
                return warm;
            }
        };
        try (var preloader = new PlaybackPreloader(resolver, false)) {
            preloader.update(Collections.singletonMap("a", song), 720, true);
            assertTrue(resolved.await(3, TimeUnit.SECONDS));
            assertSame(warm, preloader.resolve(song, 720));
            assertSame(warm, preloader.resolvePicture(song, 720));
            assertEquals("memory:///refreshed", preloader.resolvePicture(song, 720).videoUrl);
            assertSame(warm, preloader.resolve(song, 720));
        }
    }

    @Test public void pauseCancelsTheActiveResolutionAndDropsTheRest() throws Exception {
        var calls = new LinkedBlockingQueue<String>();
        var interrupted = new CountDownLatch(1);
        try (var preloader = new PlaybackPreloader((track, video) -> {
            calls.add(track.videoId);
            if (track.videoId.equals("a")) {
                try { Thread.sleep(5000); }
                catch (InterruptedException e) { interrupted.countDown(); throw e; }
            }
            return stream(track.videoId);
        }, false)) {
            preloader.update(PlaybackPreloader.targets(List.of(), "", Collections.emptyMap(), false,
                    List.of(song("a"), song("b")), null), 0, false);
            assertEquals("a", calls.poll(3, TimeUnit.SECONDS));
            preloader.pause();
            assertTrue(interrupted.await(3, TimeUnit.SECONDS));
            preloader.update(Collections.singletonMap("c", song("c")), 0, false);
            assertEquals("c", calls.poll(3, TimeUnit.SECONDS));
        }
    }
}
