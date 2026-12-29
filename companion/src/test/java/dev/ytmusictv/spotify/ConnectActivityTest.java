package dev.ytmusictv.spotify;

import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,manifest=Config.NONE)
public class ConnectActivityTest {
    private final String state="a".repeat(43);
    private final String start="dev.ytmusictv.spotify://signin/start?state="+state+"&challenge="+state;
    @Test public void onlyAcceptsBoundedLaunchParameters(){
        assertTrue(ConnectActivity.valid(Uri.parse(start)));
        for(String url:new String[]{start+"&state="+state,start+"&return=evil",start+"#x",start+"a",
                start.replace("signin","auth"),start.replace("start","other"),"dev.ytmusictv.spotify:opaque"})
            assertFalse(ConnectActivity.valid(Uri.parse(url)));
    }
    @Test public void responseOnlyGoesToFixedPageFragment(){
        Uri url=ConnectActivity.destination(state,"abc&return=x#other");
        assertEquals(ConnectActivity.PAGE,url.buildUpon().fragment(null).build().toString());
        assertNull(url.getQuery());
        Uri fragment=Uri.parse("https://example.invalid/?"+url.getEncodedFragment());
        assertEquals("abc&return=x#other",fragment.getQueryParameter("code"));
        assertEquals(state,fragment.getQueryParameter("state"));
        assertNull(fragment.getQueryParameter("return"));
    }
}
