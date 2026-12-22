package dev.ytmusictv.nativeapp.provider;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Exercise account requests through the HTTP boundary with an entirely synthetic session. */
@Implements(value = ProviderHttp.class, isInAndroidSdk = false)
public class MusicHttpShadow {
    public static String url, body;
    public static boolean reject;

    public static boolean installed() {
        return org.robolectric.shadow.api.Shadow.extract(new ProviderHttp()) instanceof MusicHttpShadow;
    }

    @Implementation protected ProviderHttp.Reply request(String endpoint, String method,
            Map<String, List<String>> headers, byte[] bytes, int limit) {
        if (method.equals("GET")) {
            return new ProviderHttp.Reply(200, "{\"INNERTUBE_CLIENT_VERSION\":\"test\",\"LOGGED_IN\":true}",
                    "", endpoint, Collections.emptyMap());
        }
        if (endpoint.contains("/like/")) {
            url = endpoint;
            body = new String(bytes, StandardCharsets.UTF_8);
        }
        int code = reject || !headers.containsKey("Authorization") || !headers.containsKey("Cookie") ? 403 : 200;
        return new ProviderHttp.Reply(code, "{\"responseContext\":{}}", "", endpoint, Collections.emptyMap());
    }
}
