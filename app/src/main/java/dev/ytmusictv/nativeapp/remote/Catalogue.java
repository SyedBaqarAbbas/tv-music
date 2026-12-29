package dev.ytmusictv.nativeapp.remote;

import dev.ytmusictv.nativeapp.model.*;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider;
import java.util.*;
import org.json.*;
import static dev.ytmusictv.nativeapp.model.NativeCollection.Kind;
import static dev.ytmusictv.nativeapp.remote.Phones.Phone;

final class Catalogue {
    private static JSONArray cards(Phone phone,List<NativeCollection> items)throws JSONException {
        JSONArray result=new JSONArray();
        for(NativeCollection c:items){
            phone.collections.put(c.id,c);
            result.put(new JSONObject().put("id",c.id).put("title",c.title).put("artist",c.subtitle)
                    .put("art",phone.cover(c.thumbnailUrl)).put("kind",c.kind.name()));
        }
        return result;
    }
    private static JSONArray songs(Phone p,List<NativeTrack> items)throws JSONException{
        JSONArray rows=new JSONArray();
        for(NativeTrack t:items)rows.put(p.remember(t));
        return rows;
    }
    static JSONArray matches(Phone p,List<NativeTrack> tracks)throws JSONException{
        synchronized(p){
            p.require(Phones.LOCAL);
            // Up to 600 candidates plus 200 queue entries fit in the phone's 800-song selection cache.
            return songs(p,tracks.subList(0,Math.min(3,tracks.size())));
        }
    }
    static JSONObject call(Phone p,JSONObject request)throws Exception{
        if(!p.browsing.compareAndSet(false,true))throw new Problem("A search is already running. Try again shortly.");
        try {
            String op=request.getString("op");
            JSONObject result=new JSONObject();
            if(op.equals("matchSong")){
                p.require(Phones.LOCAL);
                String query=request.getString("q").trim();
                if(query.isEmpty()||query.length()>256)throw new Problem("Enter up to 256 characters.");
                // Do not disturb the phone's search cursor or request a stream preload.
                NativeSongPage page=p.provider.searchPage(query,NativeSongPage.Filter.SONG);
                return result.put("tracks",matches(p,page.tracks));
            }
            if(op.equals("more")){
                if(!p.cursor.isEmpty())return part(p);
                if(p.more==null||!p.more.hasMore())throw new Problem("Reopen the list to refresh.");
                int start=p.more.tracks.size();
                if(start>=600)throw new Problem("Narrow your search to see more matches.");
                p.more=p.provider.loadMoreSongs(p.more);
                return result.put("tracks",songs(p,p.more.tracks.subList(start,p.more.tracks.size()))).put("more",p.more.hasMore());
            }
            p.more=null;p.cursor="";
            if(op.equals("search")){
                String query=request.getString("q").trim(),kind=request.getString("kind");
                if(query.isEmpty()||query.length()>256)throw new Problem("Enter up to 256 characters.");
                if(kind.equals("SONG")||kind.equals("VIDEO")){
                    p.more=p.provider.searchPage(query,NativeSongPage.Filter.valueOf(kind));
                    return result.put("tracks",songs(p,p.more.tracks)).put("more",p.more.hasMore());
                }
                return result.put("cards",cards(p,p.provider.phoneSearch(query,Kind.valueOf(kind))));
            }
            if(op.equals("link")){
                p.playlist=NativeMusicProvider.playlistId(request.getString("q"));
                return part(p);
            }
            NativeCollection c=p.collections.get(request.getString("id"));
            if(c==null)throw new Problem("Please search for this collection again.");
            result.put("title",c.title);
            if(c.kind==Kind.PLAYLIST){p.playlist=c.id.substring(2);return part(p).put("title",c.title);}
            if(c.kind==Kind.ARTIST){
                NativeArtistPage artist=p.provider.loadArtist(c);
                p.more=artist.songs;
                return result.put("tracks",songs(p,p.more.tracks)).put("cards",cards(p,artist.albums))
                        .put("more",p.more.hasMore()).put("partial",!artist.complete);
            }
            NativeAlbumPage page=p.provider.loadAlbum(c);
            return result.put("tracks",songs(p,page.tracks)).put("partial",!page.complete);
        }catch(IllegalArgumentException invalid){throw new Problem("Choose a valid YouTube playlist link or search category.");}
        catch(java.io.IOException offline){throw new Problem("Music unavailable. Check the TV internet connection or try another selection.");}
        finally{p.browsing.set(false);}
    }
    private static JSONObject part(Phone p)throws Exception{
        NativeMusicProvider.PlaylistPart part=p.provider.phonePlaylist(p.playlist,p.cursor);
        p.cursor=part.next.equals(p.cursor)?"":part.next;
        return new JSONObject().put("title",part.title).put("tracks",songs(p,part.songs))
                .put("more",!p.cursor.isEmpty()).put("unavailable",part.unavailable);
    }
}
