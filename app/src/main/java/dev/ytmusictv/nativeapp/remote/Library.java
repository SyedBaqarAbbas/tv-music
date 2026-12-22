package dev.ytmusictv.nativeapp.remote;

import android.content.Context;
import android.util.AtomicFile;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import static dev.ytmusictv.nativeapp.remote.Phones.*;

/** One small, atomic file per local playlist. No network or account dependency. */
final class Library {
    private static final Object lock=new Object();
    private final File root;
    Library(Context context){root=new File(context.getFilesDir(),"phone-lists");}
    private AtomicFile file(String id){
        if(!id.matches("[a-f0-9-]{36}"))throw new Problem("Invalid TV playlist.");
        return new AtomicFile(new File(root,id+".json"));
    }
    static String title(JSONObject r)throws JSONException{
        String value=r.getString("title").trim();
        if(value.isEmpty()||value.length()>100||value.matches("(?s).*[\\p{Cntrl}\\p{Cf}].*"))throw new Problem("Choose a name of 1–100 characters.");
        return value;
    }
    private JSONObject read(String id)throws Exception{
        return new JSONObject(new String(file(id).readFully(),StandardCharsets.UTF_8));
    }
    private JSONObject visible(Phone p,JSONObject list)throws JSONException{
        JSONArray rows=list.getJSONArray("tracks");
        for(int i=0;i<rows.length();i++)rows.put(i,p.remember(Phone.decode(rows.getJSONObject(i))));
        return list;
    }
    private File[] files(){
        File[] result=root.listFiles((dir,name)->name.endsWith(".json"));
        return result==null?new File[0]:result;
    }
    JSONObject call(Phone p,JSONObject request)throws Exception{
        synchronized(lock){
            p.require(LOCAL);
            String op=request.getString("op"),id=request.optString("id");
            if(op.equals("lists")){
                JSONArray lists=new JSONArray();
                for(File f:files()){
                    JSONObject item=read(f.getName().substring(0,36));
                    item.remove("tracks"); lists.put(item);
                }
                return new JSONObject().put("lists",lists);
            }
            JSONObject old=id.isEmpty()?null:read(id);
            if(op.equals("openList")&&old!=null){
                return visible(p,old);
            }
            if(old!=null&&!old.getString("version").equals(request.optString("version")))
                throw new Problem("Another phone changed this playlist. Reopen it and review your changes.");
            if(op.equals("deleteList")&&old!=null){
                p.require(LOCAL);file(id).delete();
                if(file(id).getBaseFile().exists())throw new IOException();
                return new JSONObject();
            }
            if(!op.equals("saveList"))throw new Problem("Unknown TV playlist.");
            if(old==null&&files().length>=100)throw new Problem("TV storage holds up to 100 playlists.");
            String name=title(request);
            if(id.isEmpty())id=UUID.randomUUID().toString();
            JSONArray rows=new JSONArray();
            for(NativeTrack track:p.selection(request))rows.put(Phone.encode(track));
            JSONObject result=new JSONObject().put("id",id).put("title",name).put("count",rows.length())
                    .put("version",UUID.randomUUID().toString()).put("tracks",rows);
            AtomicFile file=file(id);
            FileOutputStream out=file.startWrite();
            try{
                out.write(result.toString().getBytes(StandardCharsets.UTF_8));
                p.require(LOCAL);file.finishWrite(out);
            }catch(Exception error){file.failWrite(out);throw error;}
            return visible(p,read(id));
        }
    }
}
