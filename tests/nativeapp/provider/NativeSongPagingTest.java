package dev.ytmusictv.nativeapp.provider;

import dev.ytmusictv.nativeapp.model.NativeSongPage;
import java.io.IOException;
import java.util.Collections;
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

        NativeSongPage search = NativeSongPage.search(preview.tracks, "graham");
        JSONObject shelf = new JSONObject().put("title", text("Songs")).put("contents", songs(2, 10))
                .put("continuations", new JSONArray().put(new JSONObject().put("nextContinuationData",
                        new JSONObject().put("continuation", "cursor"))));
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
        check(!NativeSongPage.search(Collections.emptyList(), "none").hasMore());
        System.out.println("Native song paging checks passed: " + checks);
    }
}
