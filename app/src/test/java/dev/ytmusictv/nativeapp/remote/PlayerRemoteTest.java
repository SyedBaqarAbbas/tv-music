package dev.ytmusictv.nativeapp.remote;

import static org.junit.Assert.*;

import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.playback.NativePlaybackCommands;
import dev.ytmusictv.nativeapp.playback.NativePlaybackEngine;
import dev.ytmusictv.nativeapp.playback.NativePlaybackService;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class PlayerRemoteTest {
    @Test public void videoModeIsSharedWithoutChangingTheRecordingOrQueueVersion() throws Exception {
        var service = Robolectric.buildService(NativePlaybackService.class).create();
        Phones phones = new Phones();
        try {
            phones.panel(true);
            var first = phones.request("One", 0);
            var second = phones.request("Two", 0);
            phones.allow(first, 0);
            phones.allow(second, 0);
            var engine = NativePlaybackService.foregroundPlayer();
            var track = new NativeTrack("song_id_100", "Title", "Artist", "", 123, "", NativeTrack.Type.MUSIC_VIDEO);
            engine.handle(NativePlaybackCommands.ADD_END, NativePlaybackCommands.trackArgs(track));
            engine.player.seekTo(12500);
            var remote = new PlayerRemote();
            var initial = remote.state(first, "");
            var change = new JSONObject().put("action","video").put("value",true);
            assertThrows(Problem.class, () -> remote.apply(first, change));
            remote.apply(first, change.put("current",initial.getString("current")));
            var update = remote.state(second,initial.getString("version"));
            assertTrue(update.getBoolean("video"));
            assertEquals(12500, update.getLong("position"));
            assertFalse(update.has("queue"));
            assertEquals("MUSIC_VIDEO",remote.state(second,"").getJSONArray("queue").getJSONObject(0).getString("type"));
        } finally {
            phones.clear();
            service.destroy();
        }
    }

    @Test public void reverseUsesTheDisplayedQueueVersion() throws Exception {
        var service = Robolectric.buildService(NativePlaybackService.class).create();
        Phones phones = new Phones();
        try {
            phones.panel(true);
            Phones.Phone phone = phones.request("Test phone", 0);
            phones.allow(phone, 0);
            var engine = NativePlaybackService.foregroundPlayer();
            for (int i = 0; i < 4; i++) {
                var track = new NativeTrack("song_id_10" + i, "Track " + i, "Artist", "", 60, "", false);
                engine.handle(NativePlaybackCommands.ADD_END, NativePlaybackCommands.trackArgs(track));
            }
            PlayerRemote remote = new PlayerRemote();
            JSONObject state = remote.state(phone, "");
            var request = new JSONObject().put("action", "reverse").put("current", state.getString("current"))
                    .put("version", state.getString("version"));
            remote.apply(phone, request);
            var updated = remote.state(phone, state.getString("version"));
            assertEquals(state.getString("current"), updated.getString("current"));
            int[] expected = {0, 3, 2, 1};
            for (int i = 0; i < expected.length; i++) {
                assertEquals(state.getJSONArray("queue").getJSONObject(expected[i]).getString("entry"),
                        updated.getJSONArray("queue").getJSONObject(i).getString("entry"));
            }
            assertThrows(Problem.class, () -> remote.apply(phone, request));
            assertFalse(remote.state(phone, updated.getString("version")).has("queue"));
        } finally {
            phones.clear();
            service.destroy();
        }
    }

    @Test public void audioFallbackKeepsPhoneTransportAvailable() throws Exception {
        var service = Robolectric.buildService(NativePlaybackService.class).create();
        Phones phones = new Phones();
        try {
            phones.panel(true);
            Phones.Phone phone = phones.request("Test phone", 0);
            phones.allow(phone, 0);
            NativePlaybackEngine engine = NativePlaybackService.foregroundPlayer();
            NativeTrack track = new NativeTrack("song_id_100", "Song", "Artist", "", 60, "", false);
            engine.handle(NativePlaybackCommands.ADD_END, NativePlaybackCommands.trackArgs(track));
            engine.player.setPlayWhenReady(true);
            // Simulate the video resolver's notice without loading a network source.
            ReflectionHelpers.setField(engine, "error", "Video is unavailable for this recording. Audio is playing.");
            assertFalse(engine.snapshot().getString("error", "").isEmpty());
            assertNull(engine.player.getPlayerError());

            PlayerRemote remote = new PlayerRemote();
            JSONObject state = remote.state(phone, "");
            assertTrue(state.getBoolean("playing"));
            assertEquals("", state.getString("problem"));
            remote.apply(phone, new JSONObject().put("action", "pause").put("current", state.getString("current")));
            assertFalse(engine.player.getPlayWhenReady());
            assertEquals("", remote.state(phone, state.getString("version")).getString("problem"));
        } finally {
            phones.clear();
            service.destroy();
        }
    }
}
