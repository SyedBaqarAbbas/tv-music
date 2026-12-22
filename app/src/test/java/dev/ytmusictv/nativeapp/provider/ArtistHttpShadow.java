package dev.ytmusictv.nativeapp.provider;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONObject;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** A public artist header and song shelf followed by one separate release request. */
@Implements(value = ProviderHttp.class, isInAndroidSdk = false)
public class ArtistHttpShadow {
    public static final List<String> calls = new CopyOnWriteArrayList<>();

    public static boolean installed() {
        return org.robolectric.shadow.api.Shadow.extract(new ProviderHttp()) instanceof ArtistHttpShadow;
    }

    @Implementation protected ProviderHttp.Reply request(String endpoint, String method,
            Map<String, List<String>> headers, byte[] bytes, int limit) throws Exception {
        if (headers.containsKey("Cookie") || headers.containsKey("Authorization")) throw new AssertionError();
        if (method.equals("GET")) return reply(200, "{\"INNERTUBE_CLIENT_VERSION\":\"test\"}");
        JSONObject body = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        if (endpoint.contains("/next?")) {
            calls.add(body.getString("videoId"));
            return reply(200, """
                {"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{
                  "watchNextTabbedResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"musicQueueRenderer":{
                    "content":{"playlistPanelRenderer":{"contents":[
                      {"playlistPanelVideoRenderer":{"videoId":"song_id_101","longBylineText":{"runs":[
                        {"navigationEndpoint":{"browseEndpoint":{"browseId":"UC_other"}}}]}}},
                      {"playlistPanelVideoRenderer":{"videoId":"song_id_100","longBylineText":{"runs":[
                        {"navigationEndpoint":{"browseEndpoint":{"browseId":"UC_first"}}}]}}}
                    ]}}}}}}]}}}}}
                """);
        }
        String id = body.getString("browseId");
        calls.add(id);
        if (id.equals("UC_error")) return reply(500, "{}");
        if (id.equals("MPAD_more")) return reply(200, """
                {"musicTwoRowItemRenderer":{"title":{"simpleText":"Golden Hour"},
                "navigationEndpoint":{"browseEndpoint":{"browseId":"MPRE_album"}}}}
                """);
        return reply(200, """
            {"header":{"musicImmersiveHeaderRenderer":{"title":{"simpleText":"Primary"},
              "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                {"url":"https://lh3.googleusercontent.com/%s","width":96}]}}}}},
             "contents":{"sectionListRenderer":{"contents":[
              {"musicShelfRenderer":{"title":{"simpleText":"Top songs"},"contents":[
                {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"song_id_100"},
                 "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"simpleText":"Song"}}}]}}]}},
              {"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{
                "title":{"simpleText":"Albums"},"navigationEndpoint":{"browseEndpoint":{"browseId":"MPAD_more"}}}}}}
             ]}}}
            """.formatted(id));
    }

    private static ProviderHttp.Reply reply(int status, String body) {
        return new ProviderHttp.Reply(status, body, "", "", Collections.emptyMap());
    }
}
