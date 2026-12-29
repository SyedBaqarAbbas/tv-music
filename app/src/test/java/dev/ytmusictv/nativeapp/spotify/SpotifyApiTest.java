package dev.ytmusictv.nativeapp.spotify;

import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.remote.Problem;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,manifest=Config.NONE)
public class SpotifyApiTest implements SpotifyApi.Credentials {
    String refresh = "saved";
    public String read(){ return refresh; }
    public void save(String token){ refresh = token; }
    public void clear(){ refresh = ""; }

    JSONObject page(int offset, int total, Object... rows) throws Exception {
        return new JSONObject().put("offset",offset).put("items",new JSONArray(Arrays.asList(rows)))
                .put("total",total).put("next","https://untrusted.invalid");
    }

    @Test public void refreshesWithoutFollowingLinksAndKeepsOnlyOwnedPlaylists() throws Exception {
        List<String> calls = new ArrayList<>();
        SpotifyApi api=new SpotifyApi(this,(path,access,form)->{
            calls.add(path);
            if(form!=null) {
                assertTrue(form.contains("refresh_token=saved"));
                return new JSONObject().put("access_token","temporary").put("refresh_token","rotated");
            }
            assertEquals("temporary",access);
            if(path.equals("/me")) return new JSONObject().put("id","me");
            if(path.equals("/me/playlists?limit=50&offset=0"))
                return page(0,2,new JSONObject("{owner:{id:'someone'},name:'X',id:'other'}"));
            if(path.equals("/me/playlists?limit=50&offset=1"))
                return page(1,2,new JSONObject("{owner:{id:'me'},name:'List',id:'mine'}"));
            assertEquals("/playlists/mine/items?limit=50&offset=0",path);
            return page(0,3,new JSONObject("{item:{type:'track',name:'Song',artists:[{name:'Group'}]}}"),
                    JSONObject.NULL,new JSONObject("{item:{type:'episode'}}"));
        });
        List<SpotifyApi.Source> lists=api.playlists();
        assertEquals(1,lists.size());
        SpotifyApi.Part part=api.songs(lists.get(0),0);
        assertEquals(1,part.songs.size());
        assertEquals(2,part.skipped);
        assertEquals("rotated",refresh);
        assertEquals(5,calls.size());
        api.disconnect();
        assertFalse(api.connected());
        assertThrows(Problem.class,api::playlists);
    }

    @Test public void missingPagesAreNotPresentedAsComplete() {
        SpotifyApi api=new SpotifyApi(this,(path,access,form)->form==null ? page(0,10)
                : new JSONObject().put("access_token","temporary"));
        assertThrows(Problem.class,()->api.songs(SpotifyApi.likes(),0));
    }

    @Test public void expiredGrantDisconnects() throws Exception {
        SpotifyApi api=new SpotifyApi(this,(path,access,form)->new JSONObject().put("error","invalid_grant"));
        assertThrows(Problem.class,api::playlists);
        assertFalse(api.connected());
    }

    @Test public void likedSongsLoadOnlyOnePartAndPreserveDuplicates() throws Exception {
        SpotifyApi api=new SpotifyApi(this,(path,access,form)->{
            if(form!=null)return new JSONObject().put("access_token","temporary");
            int offset=Integer.parseInt(path.substring(path.indexOf("offset=")+7));
            assertTrue(path.startsWith("/me/tracks?limit=50&offset="));
            assertTrue(offset<200);
            Object[] rows=new Object[50];
            Arrays.fill(rows,new JSONObject("{track:{type:'track',name:'Song',artists:[{name:'Group'}]}}"));
            return page(offset,201,rows);
        });
        SpotifyApi.Part part=api.songs(SpotifyApi.likes(),0);
        assertTrue(part.more());
        assertEquals(200,part.songs.size());
    }

    @Test public void ambiguousVersionsNeedConfirmation(){
        NativeTrack a=new NativeTrack("video000001","Song","Group","A",100,"",false);
        NativeTrack b=new NativeTrack("video000002","Song","Group","B",100,"",false);
        List<NativeTrack> rows=Arrays.asList(a,b);
        assertNull(new SongChoice(new SpotifyApi.Song("Song","Group",""),rows).selected);
        assertSame(b,new SongChoice(new SpotifyApi.Song("SONG","Group","B"),rows).selected);
    }
}
