package dev.ytmusictv.nativeapp.provider;

import dev.ytmusictv.nativeapp.model.NativeSongPage;
import dev.ytmusictv.nativeapp.model.NativeSongPage.Filter;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Synthetic public catalogue shapes, including an artist with more than 100 songs. */
public final class NativeSongPagingTest {
    private static int checks;
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Song paging check " + (checks + 1));
        checks++;
    }
    private static JSONObject text(String label) throws Exception {
        return new JSONObject().put("simpleText", label);
    }
    private static JSONObject target(String id) throws Exception {
        return new JSONObject().put("navigationEndpoint", new JSONObject()
                .put("browseEndpoint", new JSONObject().put("browseId", id)));
    }
    private static JSONArray songs(int first, int end) throws Exception {
        JSONArray rows = new JSONArray();
        for (int i = first; i < end; i++) {
            JSONObject title = new JSONObject().put("musicResponsiveListItemFlexColumnRenderer",
                    new JSONObject().put("text", text("Track " + i)));
            JSONObject row = new JSONObject().put("playlistItemData", new JSONObject().put("videoId", "song_id_" + (100 + i)))
                    .put("flexColumns", new JSONArray().put(title));
            rows.put(new JSONObject().put("musicResponsiveListItemRenderer", row));
        }
        return rows;
    }
    private static JSONObject section(JSONArray items) throws Exception {
        return new JSONObject().put("contents", new JSONObject().put("sectionListRenderer",
                new JSONObject().put("contents", items)));
    }
    public static void main(String[] args) throws Exception {
        JSONObject related = new JSONObject().put("musicShelfRenderer",
                new JSONObject().put("title", text("Videos")).put("contents", songs(200, 201)));
        JSONObject top = new JSONObject().put("title", text("Top songs")).put("contents", songs(0, 5))
                .put("bottomEndpoint", new JSONObject().put("browseEndpoint",
                        new JSONObject().put("browseId", "VLsongs").put("params", "edition")));
        NativeSongPage preview = NativeMusicProvider.artistSongs(section(new JSONArray().put(related)
                .put(new JSONObject().put("musicShelfRenderer", top))), "GRAHAM");
        check(preview.tracks.size() == 5 && preview.tracks.get(0).artist.equals("GRAHAM"));
        check(preview.hasMore() && preview.browseId.equals("VLsongs") && preview.params.equals("edition"));
        check(!NativeMusicProvider.artistSongs(section(new JSONArray().put(related)), "Other").hasMore());

        JSONArray rows = songs(0, 100).put(new JSONObject().put("continuationItemRenderer",
                new JSONObject().put("continuationEndpoint", new JSONObject().put("continuationCommand",
                        new JSONObject().put("token", "second")))));
        NativeSongPage page = NativeMusicProvider.appendSongs(preview, section(new JSONArray()
                .put(new JSONObject().put("musicPlaylistShelfRenderer", new JSONObject().put("contents", rows)))));
        NativeSongPage first = page;
        check(page.tracks.size() == 25 && page.tracks.get(5).title.equals("Track 5"));
        check(preview.tracks.size() == 5 && !preview.buffered());
        while (page.buffered()) page = page.reveal();
        check(page.tracks.size() == 100 && page.continuation.equals("second"));
        JSONObject action = new JSONObject().put("appendContinuationItemsAction",
                new JSONObject().put("continuationItems", songs(99, 143)));
        page = NativeMusicProvider.appendSongs(page, new JSONObject().put("onResponseReceivedActions",
                new JSONArray().put(action)));
        check(page.tracks.size() == 120 && page.hasMore());
        while (page.buffered()) page = page.reveal();
        check(page.tracks.size() == 143 && !page.hasMore());
        for (int i = 0; i < 143; i++) check(page.tracks.get(i).title.equals("Track " + i));

        // Play all starts with the preview, includes buffered rows and follows only song cursors.
        NativeSongPage full = page;
        List<NativeTrack> all = NativeMusicProvider.collectArtistSongs(preview, 200, current -> {
            check(!current.buffered());
            if (current == preview) return first;
            check(current.tracks.size() == 100 && current.continuation.equals("second"));
            return full;
        });
        check(all.size() == 143 && all.get(0).artist.equals("GRAHAM") && all.get(142).title.equals("Track 142"));
        check(first.tracks.size() == 25 && preview.tracks.size() == 5);
        check(NativeMusicProvider.collectArtistSongs(first, 50, current -> {
            throw new AssertionError("Buffered tracks already fill the queue");
        }).get(49).title.equals("Track 49"));
        NativeSongPage overLimit = NativeMusicProvider.appendSongs(full, new JSONObject()
                .put("continuationContents", new JSONObject().put("musicShelfContinuation",
                        new JSONObject().put("contents", songs(142, 240)))));
        List<NativeTrack> capped = NativeMusicProvider.collectArtistSongs(overLimit, 200, current -> {
            throw new AssertionError("Unexpected request");
        });
        check(capped.size() == 200 && capped.get(199).title.equals("Track 199"));
        try {
            NativeMusicProvider.collectArtistSongs(preview, 200, current -> {
                throw new IOException("Failed page");
            });
            throw new AssertionError("Play all must not queue a partial result after failure");
        } catch (IOException expected) { check(expected.getMessage().equals("Failed page")); }
        try {
            NativeMusicProvider.collectArtistSongs(preview, 200, current -> current);
            throw new AssertionError("Repeated cursor must stop");
        } catch (IOException expected) { check(expected.getMessage().contains("refreshing")); }
        try {
            NativeMusicProvider.collectArtistSongs(NativeSongPage.artist(Collections.emptyList(), "", "", ""),
                    200, current -> current);
            throw new AssertionError("An empty artist cannot replace the queue");
        } catch (IOException expected) { check(expected.getMessage().contains("No playable songs")); }

        JSONArray compact = songs(1, 4);
        for (int i = 0; i < 3; i++) {
            JSONObject row = compact.getJSONObject(i).getJSONObject("musicResponsiveListItemRenderer");
            row.put("navigationEndpoint", new JSONObject().put("watchEndpoint", new JSONObject()
                    .put("watchEndpointMusicSupportedConfigs", new JSONObject().put("watchEndpointMusicConfig",
                            new JSONObject().put("musicVideoType", i == 2 ? "MUSIC_VIDEO_TYPE_OMV" : "MUSIC_VIDEO_TYPE_ATV")))));
            JSONArray columns = row.getJSONArray("flexColumns");
            columns.getJSONObject(0).getJSONObject("musicResponsiveListItemFlexColumnRenderer")
                    .put("text", text(i == 0 ? "Example (Live)" : "Example"));
            JSONArray runs = new JSONArray();
            for (String part : new String[]{"Artist", " • ", i == 2 ? "1M views" : "Release", " • ", "3:35"})
                runs.put(new JSONObject().put("text", part));
            if (i == 1) {
                JSONArray items = new JSONArray();
                for (String id : new String[]{"VLplaylist", "MPRE_release", "UC_primary", "UC_other"})
                    items.put(new JSONObject().put("menuNavigationItemRenderer", target(id)));
                row.put("menu", new JSONObject().put("menuRenderer", new JSONObject().put("items", items)));
            }
            if (i == 2) row.put("menu", new JSONObject().put("menuRenderer", new JSONObject()
                    .put("items", new JSONArray().put(new JSONObject().put("menuNavigationItemRenderer", target("UC_bad/id"))))));
            columns.put(new JSONObject().put("musicResponsiveListItemFlexColumnRenderer",
                    new JSONObject().put("text", new JSONObject().put("runs", runs))));
        }
        JSONObject tracks = new JSONObject().put("title", text("Songs")).put("contents", compact);
        JSONObject response = section(new JSONArray().put(new JSONObject().put("musicShelfRenderer", tracks)));
        List<NativeTrack> releases = NativeMusicProvider.firstPage("example", Filter.SONG, response).tracks;
        check(releases.size() == 2 && releases.get(0).title.equals("Example"));
        check(releases.get(0).artistId.equals("UC_primary") && releases.get(0).albumId.equals("MPRE_release"));
        check(releases.get(1).artistId.isEmpty() && releases.get(1).albumId.isEmpty());
        check(releases.get(0).album.equals("Release") && releases.get(0).durationSeconds == 215);
        check(NativeMusicProvider.firstPage("example live", Filter.SONG, response).tracks.get(0).title.endsWith("(Live)"));
        tracks.put("title", text("Videos"));
        List<NativeTrack> clips = NativeMusicProvider.firstPage("example", Filter.VIDEO, response).tracks;
        check(clips.get(0).artistId.isEmpty() && clips.get(0).albumId.isEmpty());
        check(clips.size() == 1 && clips.get(0).album.isEmpty() && clips.get(0).type == NativeTrack.Type.MUSIC_VIDEO);

        NativeTrack old = releases.get(1);
        JSONArray credits = new JSONArray().put(target("UC_artist").put("text", "Artist"))
                .put(target("MPRE_original").put("text", "Release"));
        JSONObject panel = new JSONObject().put("videoId", releases.get(0).videoId)
                .put("longBylineText", new JSONObject().put("runs", credits));
        JSONArray queue = new JSONArray().put(new JSONObject().put("playlistPanelVideoRenderer", panel));
        check(NativeMusicProvider.recordingLinks(old, queue) == old);
        panel.put("videoId", old.videoId);
        NativeTrack linked = NativeMusicProvider.recordingLinks(old, queue);
        check(linked.artistId.equals("UC_artist") && linked.albumId.equals("MPRE_original"));
        check(linked.videoId.equals(old.videoId) && linked.title.equals(old.title) && old.artistId.isEmpty());
        NativeTrack missing = new NativeTrack(old.videoId, old.title, old.artist, "", 0, "", false);
        NativeTrack discovered = NativeMusicProvider.recordingLinks(missing, queue);
        check(discovered.album.equals("Release") && discovered.albumId.equals("MPRE_original"));
        check(missing.album.isEmpty() && missing.albumId.isEmpty());
        NativeTrack video = new NativeTrack(old.videoId, old.title, old.artist, "", 0, "", true);
        check(NativeMusicProvider.recordingLinks(video, queue).album.isEmpty());
        credits.getJSONObject(1).put("text", "Other edition");
        check(NativeMusicProvider.recordingLinks(old, queue).albumId.isEmpty());

        NativeSongPage search = NativeSongPage.search(preview.tracks, "graham", Filter.SONG, "first");
        JSONObject shelf = new JSONObject().put("title", text("Songs")).put("contents", songs(2, 10))
                .put("continuations", new JSONArray().put(new JSONObject().put("nextContinuationData",
                        new JSONObject().put("continuation", "cursor"))));
        JSONObject mixed = section(new JSONArray().put(related).put(new JSONObject().put("musicShelfRenderer", shelf)));
        NativeSongPage filtered = NativeMusicProvider.firstPage("graham", Filter.SONG, mixed);
        check(filtered.tracks.size() == 8 && filtered.continuation.equals("cursor"));
        NativeSongPage videos = NativeMusicProvider.firstPage("graham", Filter.VIDEO, mixed);
        check(videos.tracks.size() == 1 && videos.tracks.get(0).isVideoSource && !videos.hasMore());
        check(filtered.filter == Filter.SONG && videos.filter == Filter.VIDEO);
        check(!NativeMusicProvider.firstPage("other", Filter.SONG, section(new JSONArray().put(related))).hasMore());
        NativeSongPage more = NativeMusicProvider.appendSongs(search,
                section(new JSONArray().put(related).put(new JSONObject().put("musicShelfRenderer", shelf))));
        check(more.tracks.size() == 10 && more.query.equals("graham") && more.continuation.equals("cursor"));
        try {
            NativeMusicProvider.appendSongs(more, new JSONObject());
            throw new AssertionError("Missing shelf must allow retry");
        } catch (IOException expected) { check(more.hasMore() && more.tracks.size() == 10); }
        JSONObject continuation = new JSONObject().put("musicShelfContinuation", shelf.put("contents", songs(9, 13)));
        NativeSongPage end = NativeMusicProvider.appendSongs(more,
                new JSONObject().put("continuationContents", continuation));
        check(end.tracks.size() == 13 && !end.hasMore()); // Repeated token.
        check(!NativeSongPage.search(Collections.emptyList(), "none", Filter.SONG, "").hasMore());
        // Independent sessions can read the same immutable public page without sharing position.
        var clock = new java.util.concurrent.atomic.AtomicLong();
        var shared = new NativeMusicProvider.SearchPages(clock::get);
        check(shared.get("songs", () -> filtered) == filtered);
        check(shared.get("videos", () -> videos) == videos);
        check(shared.get(filtered, () -> more) == more);
        check(shared.get("songs", () -> { throw new AssertionError("duplicated request"); }) == filtered);
        check(filtered.tracks.size() == 8 && more.tracks.size() == 10);
        clock.addAndGet(java.util.concurrent.TimeUnit.MINUTES.toNanos(2));
        check(shared.get("songs", () -> search) == search);
        try {
            shared.get("fail", () -> { throw new IOException("offline"); });
            throw new AssertionError("Failure should be delivered");
        } catch (IOException expected) { check(shared.get("fail", () -> filtered) == filtered); }
        for (int i = 0; i < 8; i++) shared.get("other-" + i, () -> search);
        check(shared.get("songs", () -> filtered) == filtered);
        System.out.println("Native song paging checks passed: " + checks);
    }
}
