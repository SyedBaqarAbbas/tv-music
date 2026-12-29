package dev.ytmusictv.nativeapp.ui;

import static dev.ytmusictv.nativeapp.provider.ArtistHttpShadow.calls;
import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import androidx.media3.session.MediaController;
import dev.ytmusictv.nativeapp.model.NativeArtistPage;
import dev.ytmusictv.nativeapp.model.NativeCollection;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.ArtistHttpShadow;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi", shadows = ArtistHttpShadow.class)
public class PlayingArtistTest {
    @Implements(value = MediaController.class, isInAndroidSdk = false, callThroughByDefault = false)
    public static class ActiveController {
        @Implementation protected boolean isPlaying() { return true; }
    }

    @Before public void setup() {
        assertTrue(ArtistHttpShadow.installed());
        calls.clear();
    }

    private NativeTrack song(String video, String artist) {
        return new NativeTrack(video, "Song", "Primary, Guest", "Album", 200,
                "https://lh3.googleusercontent.com/album", NativeTrack.Type.SONG, artist, "MPRE_album");
    }

    private void await(BooleanSupplier done) throws Exception {
        for (int i=0;i<300 && !done.getAsBoolean();i++) {
            Thread.sleep(5);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("Requests " + calls, done.getAsBoolean());
    }

    private static final class Result<T> implements NativeMusicProvider.Callback<T> {
        T value;
        @Override public void onSuccess(T result) { value = result; }
        @Override public void onError(String message) { fail(message); }
    }

    @Test public void firstOpenFetchesPortraitAndPlaybackPreloadsReleasesWithoutNavigation() throws Exception {
        new ThemeStore(RuntimeEnvironment.getApplication()).setSleek(false);
        var activity = Robolectric.buildActivity(NativeTvActivity.class).create();
        var app = activity.get();
        try {
            setField(app,"foreground",true);
            setField(app,"resumed",true);
            setField(app,"playing",song("song_id_100","UC_first"));
            Map<?,Button> destinations=getField(app,"destinations");
            destinations.forEach((screen,b)->{if(screen.toString().equals("NOW"))b.performClick();});
            NowPlayingLink link=getField(app,"artistLink");
            NativeArtworkView image=getField(link,"image");
            await(()->"https://lh3.googleusercontent.com/UC_first".equals(getField(image,"source")));
            assertEquals(View.VISIBLE,image.getVisibility());
            assertNull(getField(app,"selectedArtist"));
            assertEquals(List.of("UC_first"),calls);
            PlayingArtist cache=getField(app,"playingArtist");
            cache.prepare(song("song_id_100","UC_first"),true);
            cache.prepare(song("song_id_102","UC_first"),true);
            await(()->calls.contains("MPAD_more"));
            link.performClick();
            await(()->getField(app,"artistLoaded"));
            List<NativeCollection> albums=getField(app,"artistAlbums");
            assertEquals("Golden Hour",albums.get(0).title);
            assertTrue(((Button)getField(app,"playArtist")).isEnabled());
            assertEquals(List.of("UC_first","MPAD_more"),calls);
            callInstanceMethod(app,"loadArtist",ClassParameter.from(boolean.class,true));
            await(()->getField(app,"artistLoaded"));
            assertEquals(List.of("UC_first","MPAD_more","UC_first","MPAD_more"),calls);
        } finally { activity.destroy(); }
    }

    @Test @Config(shadows = {ActiveController.class, ArtistHttpShadow.class})
    public void playbackOnHomeStartsPreloadAndOpeningPlayerReusesIt() throws Exception {
        var activity = Robolectric.buildActivity(NativeTvActivity.class).create();
        var app = activity.get();
        try {
            setField(app,"foreground",true);
            setField(app,"resumed",true);
            Bundle entry=new Bundle(), snapshot=new Bundle();
            entry.putString("entryId","current");
            entry.putBoolean("current",true);
            entry.putBundle("track",song("song_id_100","UC_first").toBundle());
            snapshot.putParcelableArrayList("entries",new ArrayList<>(List.of(entry)));
            callInstanceMethod(app,"applySnapshot",ClassParameter.from(Bundle.class,snapshot));
            assertTrue(calls.isEmpty());
            setField(app,"controller",Shadow.newInstanceOf(MediaController.class));
            callInstanceMethod(app,"applySnapshot",ClassParameter.from(Bundle.class,snapshot));
            await(()->calls.contains("MPAD_more"));
            assertEquals("HOME",getField(app,"screen").toString());
            assertNull(getField(app,"selectedArtist"));
            Map<?,Button> destinations=getField(app,"destinations");
            destinations.forEach((screen,b)->{if(screen.toString().equals("NOW"))b.performClick();});
            NowPlayingLink link=getField(app,"artistLink");
            NativeArtworkView image=getField(link,"image");
            assertEquals("https://lh3.googleusercontent.com/UC_first",getField(image,"source"));
            link.performClick();
            await(()->getField(app,"artistLoaded"));
            assertEquals(List.of("UC_first","MPAD_more"),calls);
        } finally {
            setField(app,"controller",null);
            activity.destroy();
        }
    }

    @Test public void oldQueueJoinsTheExactRecordingLookupAndArtistRequest() throws Exception {
        var song=song("song_id_100","");
        try (var cache = new PlayingArtist(new NativeMusicProvider(new Handler(Looper.getMainLooper()),null),()->{})) {
            cache.prepare(song,true);
            var found=new Result<NativeTrack>();
            assertTrue(cache.joinLinks(song,found));
            await(()->found.value!=null);
            assertEquals("UC_first",found.value.artistId);
            var open=new Result<NativeArtistPage>();
            assertTrue(cache.open("UC_first",open));
            await(()->open.value!=null);
            assertEquals(1,open.value.songs.tracks.size());
            assertEquals(1,open.value.albums.size());
            cache.prepare(song,true);
            var again=new Result<NativeArtistPage>();
            assertTrue(cache.open("UC_first",again));
            assertSame(open.value,again.value);
            assertEquals(List.of("song_id_100","UC_first","MPAD_more"),calls);
        }
    }

    @Test public void skipsStaleResultsAndAllowsManualRetryAfterFailure() throws Exception {
        try (var cache = new PlayingArtist(new NativeMusicProvider(new Handler(Looper.getMainLooper()),null),()->{})) {
            var a=song("song_id_100","UC_first");
            var b=song("song_id_101","UC_second");
            cache.prepare(a,true);
            await(()->calls.contains("UC_first"));
            cache.prepare(b,true);
            var result=new Result<NativeArtistPage>();
            assertTrue(cache.open("UC_second",result));
            await(()->result.value!=null);
            assertEquals("UC_second",result.value.artist.id);
            assertEquals("",cache.portraitFor(NowPlayingLink.target(a,NativeCollection.Kind.ARTIST,null)).thumbnailUrl);
            assertFalse(cache.open("UC_first",result));
            var error=song("song_id_102","UC_error");
            cache.prepare(error,false);
            await(()->calls.contains("UC_error") && getField(cache,"pending").toString().equals("NONE"));
            assertFalse(cache.open("UC_error",result));
            cache.prepare(error,false);
            assertFalse(cache.open("UC_error",result));
            cache.prepare(error,true);
            await(()->java.util.Collections.frequency(calls,"UC_error")==2 && getField(cache,"pending").toString().equals("NONE"));
            assertFalse(cache.open("UC_error",result));
            cache.prepare(a,true);
            cache.stop();
            assertFalse(cache.open("UC_first",result));
        }
    }
}
