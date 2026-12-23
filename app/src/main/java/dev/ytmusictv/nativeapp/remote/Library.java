package dev.ytmusictv.nativeapp.remote;

import android.content.Context;
import android.util.AtomicFile;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import static dev.ytmusictv.nativeapp.remote.Phones.*;

/** One atomic file per TV playlist. Both the TV and the phone use the same lock and revisions. */
public final class Library {
    public static class Summary {
        public final String id,title,version;
        public final int count;

        private Summary(JSONObject item)throws JSONException{
            id=item.getString("id");title=item.getString("title");
            version=item.getString("version");count=item.getInt("count");
        }
    }

    public static final class Playlist extends Summary {
        public final List<NativeTrack> tracks;

        private Playlist(JSONObject item)throws JSONException{
            super(item);
            JSONArray rows=item.getJSONArray("tracks");
            ArrayList<NativeTrack> songs=new ArrayList<>();
            for(int i=0;i<rows.length();i++)songs.add(Phone.decode(rows.getJSONObject(i)));
            tracks=Collections.unmodifiableList(songs);
        }
    }

    private static final Object lock=new Object();
    private final File root;
    public Library(Context context){root=new File(context.getFilesDir(),"phone-lists");}

    /** Blocking operations. Keep file reads and writes off the TV's main thread. */
    public List<Summary> lists()throws Exception{
        synchronized(lock){
            List<Summary> result=new ArrayList<>();
            for(JSONObject item:index())result.add(new Summary(item));
            result.sort(Comparator.comparing((Summary item)->item.title,String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(item->item.id));
            return result;
        }
    }
    public Playlist open(String id)throws Exception{
        synchronized(lock){return new Playlist(read(id));}
    }
    public Playlist save(Playlist previous,String name,List<NativeTrack> songs)throws Exception{
        synchronized(lock){
            if(previous!=null)check(previous.id,previous.version);
            return new Playlist(write(previous==null?"":previous.id,validTitle(name),songs,()->{}));
        }
    }
    public Playlist append(Summary target,List<NativeTrack> songs)throws Exception{
        synchronized(lock){
            Playlist current=new Playlist(check(target.id,target.version));
            List<NativeTrack> updated=new ArrayList<>(current.tracks);
            updated.addAll(songs);
            return new Playlist(write(current.id,current.title,updated,()->{}));
        }
    }
    public void delete(Playlist previous)throws Exception{
        synchronized(lock){
            check(previous.id,previous.version);
            remove(previous.id);
        }
    }
    private AtomicFile file(String id){
        if(!id.matches("[a-f0-9-]{36}"))throw new Problem("Invalid TV playlist.");
        return new AtomicFile(new File(root,id+".json"));
    }
    static String title(JSONObject r)throws JSONException{return validTitle(r.getString("title"));}
    public static String validTitle(String title){
        String value=title.trim();
        if(value.isEmpty()||value.length()>100||value.matches("(?s).*[\\p{Cntrl}\\p{Cf}].*"))throw new Problem("Choose a name of 1–100 characters.");
        return value;
    }
    private JSONObject read(String id)throws Exception{
        try{
            return new JSONObject(new String(file(id).readFully(),StandardCharsets.UTF_8));
        }catch(FileNotFoundException missing){
            throw new Problem("Playlist unavailable. Refresh Playlists and try again.");
        }
    }
    private JSONObject check(String id,String version)throws Exception{
        JSONObject old=read(id);
        if(!old.getString("version").equals(version))
            throw new Problem("This playlist changed. Reopen it and review your changes.");
        return old;
    }
    private JSONObject visible(Phone p,JSONObject list)throws JSONException{
        JSONArray rows=list.getJSONArray("tracks");
        for(int i=0;i<rows.length();i++)rows.put(i,p.remember(Phone.decode(rows.getJSONObject(i))));
        return list;
    }
    private File[] files(){
        File[] result=root.listFiles((dir,name)->name.matches("[a-f0-9-]{36}\\.json"));
        return result==null?new File[0]:result;
    }
    private List<JSONObject> index()throws Exception{
        List<JSONObject> lists=new ArrayList<>();
        for(File f:files()){
            JSONObject item=read(f.getName().substring(0,36));
            item.remove("tracks");lists.add(item);
        }
        return lists;
    }
    private void remove(String id)throws IOException{
        AtomicFile file=file(id);file.delete();
        if(file.getBaseFile().exists())throw new IOException();
    }
    private JSONObject write(String id,String name,List<NativeTrack> songs,Runnable authorize)throws Exception{
        if(id.isEmpty()){
            if(files().length>=100)throw new Problem("TV storage holds up to 100 playlists.");
            id=UUID.randomUUID().toString();
        }
        if(songs.size()>200)throw new Problem("A TV playlist holds up to 200 songs.");
        JSONArray rows=new JSONArray();
        for(NativeTrack track:songs){
            if(!track.videoId.matches("[A-Za-z0-9_-]{11}"))throw new Problem("This recording is unavailable.");
            rows.put(Phone.encode(track));
        }
        String version=UUID.randomUUID().toString();
        JSONObject result=new JSONObject().put("id",id).put("title",name).put("count",rows.length())
                .put("version",version).put("tracks",rows);
        AtomicFile file=file(id);
        FileOutputStream out=file.startWrite();
        try{
            out.write(result.toString().getBytes(StandardCharsets.UTF_8));
            authorize.run();file.finishWrite(out);
        }catch(Exception error){file.failWrite(out);throw error;}
        return check(id,version);
    }
    JSONObject call(Phone p,JSONObject request)throws Exception{
        synchronized(lock){
            p.require(LOCAL);
            String op=request.getString("op"),id=request.optString("id");
            if(op.equals("lists"))return new JSONObject().put("lists",new JSONArray(index()));
            if(op.equals("openList"))return visible(p,read(id));
            if(!id.isEmpty())check(id,request.optString("version"));
            if(op.equals("deleteList")&&!id.isEmpty()){
                p.require(LOCAL);remove(id);
                return new JSONObject();
            }
            if(!op.equals("saveList"))throw new Problem("Unknown TV playlist.");
            return visible(p,write(id,title(request),p.selection(request),()->p.require(LOCAL)));
        }
    }
}
