package dev.ytmusictv.nativeapp.remote;

import android.os.Bundle;
import android.os.SystemClock;
import androidx.media3.common.Player;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.playback.NativePlaybackEngine;
import dev.ytmusictv.nativeapp.playback.NativePlaybackService;
import java.util.*;
import org.json.*;
import static dev.ytmusictv.nativeapp.playback.NativePlaybackCommands.*;
import static dev.ytmusictv.nativeapp.remote.Phones.Phone;

/** Runs only on the existing media looper. No second timeline or commands from arbitrary controllers. */
final class PlayerRemote {
    private NativePlaybackEngine engine;
    private long generation=-1;
    private Bundle snapshot;
    private List<Bundle> queue;
    private String version="",current="";
    private long savedDuration;
    private List<String> order=Collections.emptyList();

    private void refresh(){
        NativePlaybackEngine live=NativePlaybackService.foregroundPlayer();
        if(live==null)throw new Problem("Waiting for the TV player.");
        if(engine==live&&generation==live.remoteGeneration())return;
        boolean changed=live!=engine;
        engine=live;
        generation=live.remoteGeneration();
        snapshot=live.snapshot();
        queue=snapshot.getParcelableArrayList("entries");
        List<String> ids=new ArrayList<>();
        for(Bundle row:queue)ids.add(row.getString("entryId"));
        String id=snapshot.getString("currentId","");
        if(changed||!current.equals(id)||!order.equals(ids))version=UUID.randomUUID().toString();
        current=id;order=ids;
        int index=order.indexOf(current);
        Bundle track=index<0?null:queue.get(index).getBundle("track");
        savedDuration=track==null?0:track.getInt("durationSeconds")*1000L;
    }

    // A checkpoint restored in STATE_IDLE has no resolved Media3 duration yet.
    private long duration(Player player){
        if(player.getDuration()>0)return player.getDuration();
        return player.getPlaybackState()==Player.STATE_IDLE?savedDuration:0;
    }
    private boolean seekable(Player player){
        return duration(player)>0&&(player.isCurrentMediaItemSeekable()||player.getPlaybackState()==Player.STATE_IDLE);
    }

    JSONObject state(Phone phone,String known)throws JSONException{
        refresh();
        Player player=engine.player;
        long left=Math.max(0,snapshot.getLong("undoExpires")-SystemClock.elapsedRealtime());
        JSONObject state=new JSONObject().put("version",version).put("current",current)
            .put("position",player.getCurrentPosition()).put("duration",duration(player)).put("seekable",seekable(player))
            .put("playing",player.getPlayWhenReady()).put("running",player.isPlaying())
            .put("buffering",player.getPlaybackState()==Player.STATE_BUFFERING)
            .put("previous",player.hasPreviousMediaItem()).put("next",player.hasNextMediaItem())
            .put("video",snapshot.getBoolean("video"))
            .put("notice",player.getPlayerError()==null?snapshot.getString("error",""):"")
            .put("shuffle",snapshot.getBoolean("shuffle")).put("repeat",snapshot.getInt("repeat"))
            // The TV snapshot also carries nonfatal notices such as a switch to audio.
            .put("problem",player.getPlayerError()==null?"":"Playback interrupted. Retry or skip this song.")
            .put("slots",200-queue.size()).put("undo",left>0?snapshot.getLong("undoNumber"):0)
            .put("undoMs",left).put("undoCount",snapshot.getInt("undoCount"));
        if(!version.equals(known)){
            JSONArray rows=new JSONArray();
            for(Bundle row:queue){
                if(row.getBoolean("past"))continue;
                NativeTrack song=NativeTrack.fromBundle(row.getBundle("track"));
                if(song!=null)rows.put(phone.remember(song).put("entry",row.getString("entryId")));
            }
            state.put("queue",rows);
        }
        return state;
    }

    private void command(String verb,Bundle args){
        try { engine.handle(verb,args); }
        catch(IllegalArgumentException ex){throw new Problem("Queue changed or the action expired. Check the latest queue.");}
    }
    void apply(Phone p,JSONObject r)throws JSONException{
        refresh();
        String action=r.getString("action");
        Player player=engine.player;
        // Appends commute. Play next inserts ahead of earlier selections if the same track is still playing.
        if(!action.equals("append")&&!current.equals(r.optString("current")))
            throw new Problem("The song changed. Check Now playing.");
        switch(action){
            case "play": if(queue.isEmpty())throw new Problem("Add a song first.");
                if(player.getPlaybackState()==Player.STATE_IDLE)player.prepare();
                if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);
                player.play();return;
            case "pause":player.pause();return;
            case "next":if(player.hasNextMediaItem())player.seekToNextMediaItem();return;
            case "previous":if(player.hasPreviousMediaItem())player.seekToPreviousMediaItem();return;
            case "restart":player.seekTo(0);return;
            case "seek":
                if(!seekable(player))throw new Problem("Seeking is unavailable for this song.");
                player.seekTo(Math.min(duration(player),Math.max(0,r.getLong("ms"))));return;
            case "retry":command(RETRY,Bundle.EMPTY);return;
            case "repeat":
                int mode=r.getInt("value");
                if(mode<0||mode>2)throw new Problem("Choose a valid repeat mode.");
                command(SET_REPEAT,repeatArgs(mode));return;
            case "video":
                command(SET_VIDEO,boolArgs(r.getBoolean("value")));return;
            case "shuffle":if(snapshot.getBoolean("shuffle")!=r.getBoolean("value"))
                command(SET_SHUFFLE,boolArgs(r.getBoolean("value")));return;
            case "playNext":case "append":case "playNow":case "replace":
                if(action.equals("replace"))checkVersion(r);
                List<NativeTrack> songs=p.selection(r);
                int slots=action.equals("replace")?200:200-queue.size();
                if(songs.isEmpty())throw new Problem("Choose a song first.");
                if(songs.size()>slots)throw new Problem(songs.size()+" selected, "+slots+" spaces left. Select fewer or replace the queue.");
                if(action.equals("playNow")){
                    if(songs.size()!=1)throw new Problem("Select one song.");
                    command(PLAY_NOW,trackArgs(songs.get(0)));
                }else command(action.equals("replace")?PLAY_COLLECTION:action.equals("playNext")?PLAY_NEXT_COLLECTION:ADD_COLLECTION,
                        collectionArgs(songs));
                return;
            case "undo":
                if(r.getLong("undo")!=snapshot.getLong("undoNumber")||r.getLong("undo")==0)
                    throw new Problem("That removal can no longer be undone.");
                command(UNDO,Bundle.EMPTY);return;
            default: checkVersion(r);
        }
        String entry=r.optString("entry");
        switch(action){
            case "remove":command(REMOVE,entryArgs(entry));break;
            case "reverse":command(REVERSE_UPCOMING,Bundle.EMPTY);break;
            case "clear":command(CLEAR_UPCOMING,Bundle.EMPTY);break;
            case "move":command(MOVE,moveArgs(entry,r.getString("before")));break;
            case "jump":
                for(int i=0;i<player.getMediaItemCount();i++)if(entry.equals(player.getMediaItemAt(i).mediaId)&&order.indexOf(entry)>order.indexOf(current)){
                    player.seekToDefaultPosition(i);player.prepare();player.play();return;
                }
                throw new Problem("That song is no longer upcoming.");
            default: throw new Problem("Unknown playback action.");
        }
    }
    private void checkVersion(JSONObject r){
        if(!version.equals(r.optString("version")))throw new Problem("Queue changed. Review the new order and try again.");
    }
}
