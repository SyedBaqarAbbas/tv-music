package dev.ytmusictv.nativeapp.remote;

import static org.junit.Assert.*;

import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class LibraryTest {
    private final Phones devices = new Phones();
    private final NativeTrack song = new NativeTrack("song_id_100", "Title", "Artist", "Album", 123, "cover",
            NativeTrack.Type.SONG, "UC_artist", "MPRE_release");
    private final NativeTrack video = new NativeTrack("song_id_101", "Video", "", "", 200, "", true);
    private Library tv, remote;
    private Phones.Phone phone;

    @Before public void setup() {
        tv = new Library(RuntimeEnvironment.getApplication());
        remote = new Library(RuntimeEnvironment.getApplication());
        devices.panel(true);
        phone = devices.request("Phone", 1);
        devices.allow(phone, 2);
    }

    @After public void close() { devices.clear(); }

    @Test public void sharesMetadataAndDuplicateRecordingsWithoutGrantingAnyAccess() throws Exception {
        var saved = tv.save(null, "  Mix  ", List.of(song, video, song));
        assertEquals("Mix", saved.title);
        var request = new JSONObject().put("op", "openList").put("id", saved.id);
        assertThrows(Problem.class, () -> remote.call(phone, request));

        devices.grant(phone, Phones.LOCAL);
        var index = remote.call(phone, new JSONObject().put("op", "lists")).getJSONArray("lists");
        assertEquals(3, index.getJSONObject(0).getInt("count"));
        assertFalse(index.getJSONObject(0).has("tracks"));
        var raw = remote.call(phone, request);
        assertEquals(saved.version, raw.getString("version"));
        assertEquals(3, raw.getJSONArray("tracks").length());
        assertFalse(raw.getJSONArray("tracks").getJSONObject(0).has("albumId"));

        request.put("op", "saveList").put("version", saved.version).put("title", "Edited on phone")
                .put("ids", new JSONArray(List.of(video.videoId, song.videoId)));
        var edited = remote.call(phone, request);
        var reopened = tv.open(saved.id);
        assertEquals(edited.getString("version"), reopened.version);
        assertEquals("Edited on phone", reopened.title);
        assertEquals(2, reopened.count);
        assertTrue(reopened.tracks.get(0).isVideoSource);
        assertEquals(song.artistId, reopened.tracks.get(1).artistId);
        assertEquals(song.albumId, reopened.tracks.get(1).albumId);
        assertEquals(song.thumbnailUrl, reopened.tracks.get(1).thumbnailUrl);
        assertEquals(song.type, reopened.tracks.get(1).type);
    }

    @Test public void staleWritesAndDeletesNeverOverwriteAnotherEditor() throws Exception {
        devices.grant(phone, Phones.LOCAL);
        var created = remote.call(phone, new JSONObject().put("op", "saveList").put("title", "New")
                .put("ids", new JSONArray()));
        var initial = tv.lists().get(0);
        var appended = tv.append(initial, List.of(song, video));
        var staleDelete = created.put("op", "deleteList");
        assertThrows(Problem.class, () -> remote.call(phone, staleDelete));
        assertThrows(Problem.class, () -> tv.append(initial, List.of(song)));
        remote.call(phone, new JSONObject().put("op", "openList").put("id", appended.id));
        var change = new JSONObject().put("op", "saveList").put("title", "Renamed")
                .put("ids", new JSONArray(List.of(song.videoId))).put("id", appended.id);
        assertThrows(Problem.class, () -> remote.call(phone, change.put("version", initial.version)));
        remote.call(phone, change.put("version", appended.version));
        assertThrows(Problem.class, () -> tv.save(appended, "Stale", List.of()));
        assertThrows(Problem.class, () -> tv.delete(appended));
        var current = tv.open(initial.id);
        assertEquals("Renamed", current.title);
        assertEquals(1, current.tracks.size());
        tv.delete(current);
        assertThrows(Problem.class, () -> tv.save(current, "Deleted", List.of()));
        assertTrue(tv.lists().isEmpty());
    }

    @Test public void enforcesTheSameCapacityAndTitleRulesOnTV() throws Exception {
        var saved = tv.save(null, "Beta", Collections.nCopies(200, song));
        var empty = tv.save(null, "alpha", List.of());
        assertEquals(empty.id, tv.lists().get(0).id);
        assertThrows(Problem.class, () -> tv.append(saved, List.of(video)));
        assertThrows(Problem.class, () -> tv.save(saved, " ", List.of()));
        assertThrows(Problem.class, () -> tv.save(saved, "bad\nname", List.of()));
        assertThrows(Problem.class, () -> tv.save(saved, "x".repeat(101), List.of()));
        assertEquals(200, tv.open(saved.id).tracks.size());
        assertEquals(saved.version, tv.open(saved.id).version);
    }
}
