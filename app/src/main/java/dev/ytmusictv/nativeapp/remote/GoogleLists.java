package dev.ytmusictv.nativeapp.remote;

import android.os.SystemClock;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.remote.Phones.Phone;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** A separate, owner-authorized device grant. No WebView cookies or credentials go to the remote. */
final class GoogleLists {
    private static final String API="https://www.googleapis.com/youtube/v3/";
    private final RemoteConfig config;
    private final Runnable changed;
    private volatile String token="",channel="",label="Link YouTube Music";
    private volatile int epoch;
    private volatile boolean connecting;
    private final Set<String> owned=ConcurrentHashMap.newKeySet();
    private final Object writes=new Object();

    GoogleLists(RemoteConfig config,Runnable changed){this.config=config;this.changed=changed;}
    String label(){return label;}
    boolean authorized(){return !channel.isEmpty()&&!token.isEmpty();}
    synchronized void unlink(){
        epoch++;token="";channel="";connecting=false;owned.clear();label="Link YouTube Music";changed.run();
    }
    synchronized void link(Executor executor){
        if(authorized()||connecting)return;
        connecting=true;label="Waiting for Google…";changed.run();
        int attempt=++epoch;
        executor.execute(()->{
            try{
                JSONObject code=oauth("device/code","client_id="+encode(config.client)+"&scope="+encode("https://www.googleapis.com/auth/youtube"));
                long deadline=SystemClock.elapsedRealtime()+code.getLong("expires_in")*1000;
                int wait=Math.max(5,code.optInt("interval",5));
                synchronized(this){
                    if(epoch!=attempt)return;
                    label="Open "+code.optString("verification_url","https://www.google.com/device")+"  ·  "+code.getString("user_code");
                    changed.run();
                }
                while(attempt==epoch&&SystemClock.elapsedRealtime()<deadline){
                    Thread.sleep(wait*1000L);
                    if(attempt!=epoch)return;
                    JSONObject reply=oauth("token","client_id="+encode(config.client)+"&client_secret="+encode(config.secret)
                            +"&device_code="+encode(code.getString("device_code"))+"&grant_type="+encode("urn:ietf:params:oauth:grant-type:device_code"));
                    String status=reply.optString("error");
                    if(status.equals("authorization_pending"))continue;
                    if(status.equals("slow_down")){wait+=5;continue;}
                    synchronized(this){if(attempt!=epoch)return;token=reply.getString("access_token");}
                    JSONObject me=api("GET","channels?part=snippet&mine=true",null).getJSONArray("items").getJSONObject(0);
                    synchronized(this){
                        if(attempt!=epoch)return;
                        channel=me.getString("id");label=me.getJSONObject("snippet").getString("title");
                        connecting=false;changed.run();
                    }
                    return;
                }
            }catch(Exception unavailable){/* Never display OAuth responses. */}
            synchronized(this){
                if(attempt==epoch){unlink();label="Link failed or expired. Select to retry.";changed.run();}
            }
        });
    }
    private static String encode(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
    private JSONObject oauth(String endpoint,String data)throws Exception{
        return request("POST","https://oauth2.googleapis.com/"+endpoint,data,false);
    }
    private JSONObject api(String method,String resource,JSONObject body)throws Exception{
        return request(method,API+resource,body==null?null:body.toString(),true);
    }
    private JSONObject request(String method,String url,String data,boolean auth)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(12000);
            c.setUseCaches(false);c.setRequestMethod(method);
            if(auth)c.setRequestProperty("Authorization","Bearer "+token);
            if(data!=null){
                byte[] bytes=data.getBytes(StandardCharsets.UTF_8);
                c.setRequestProperty("Content-Type",auth?"application/json":"application/x-www-form-urlencoded");
                c.setDoOutput(true);c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int status=c.getResponseCode();
            if(auth&&status==401){unlink();throw new Problem("Google authorization expired. Relink on the TV.");}
            if(auth&&(status<200||status>=300))throw new Problem("YouTube rejected this request. Check access, ordering and quota.");
            if(status==204)return new JSONObject();
            try(InputStream in=status>=400?c.getErrorStream():c.getInputStream()){
                if(in==null)throw new IOException();
                ByteArrayOutputStream b=new ByteArrayOutputStream();
                byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))!=-1;){if(b.size()+n>1024*1024)throw new IOException();b.write(buf,0,n);}
                return new JSONObject(b.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }

    private JSONObject lists(Phone phone)throws Exception{
        JSONArray lists=new JSONArray();
        String cursor="";
        do{
            phone.require(Phones.VIEW);
            JSONObject page=api("GET","playlists?part=snippet,contentDetails&mine=true&maxResults=50&pageToken="+encode(cursor),null);
            JSONArray items=page.getJSONArray("items");
            for(int i=0;i<items.length();i++){
                JSONObject item=items.getJSONObject(i),snippet=item.getJSONObject("snippet");
                String id=item.getString("id");
                boolean owner=channel.equals(snippet.getString("channelId"));
                if(owner)owned.add(id);
                lists.put(new JSONObject().put("title",snippet.getString("title")).put("id",id).put("owner",owner)
                        .put("count",item.getJSONObject("contentDetails").getInt("itemCount")));
            }
            cursor=page.optString("nextPageToken");
        }while(!cursor.isEmpty()&&lists.length()<200);
        return new JSONObject().put("lists",lists).put("partial",!cursor.isEmpty());
    }

    private static class Copy {
        final JSONObject snippet,view;
        final JSONArray tracks=new JSONArray();
        final List<String> ids=new ArrayList<>(),items=new ArrayList<>();
        Copy(JSONObject raw)throws JSONException{
            snippet=raw.getJSONObject("snippet");
            view=new JSONObject().put("id",raw.getString("id")).put("title",snippet.getString("title")).put("tracks",tracks);
        }
    }
    private Copy read(Phone p,String id)throws Exception{
        String query=encode(id);
        JSONObject raw=api("GET","playlists?part=snippet,contentDetails&id="+query,null).getJSONArray("items").getJSONObject(0);
        Copy result=new Copy(raw);
        int count=raw.getJSONObject("contentDetails").getInt("itemCount");
        String cursor="";
        StringBuilder version=new StringBuilder(raw.getString("etag"));
        int unavailable=0,pages=0;
        do{
            p.require(Phones.VIEW);
            JSONObject page=api("GET","playlistItems?part=snippet&maxResults=50&playlistId="+query+"&pageToken="+encode(cursor),null);
            JSONArray entries=page.getJSONArray("items");
            for(int i=0;i<entries.length();i++){
                JSONObject item=entries.getJSONObject(i),s=item.getJSONObject("snippet");
                String title=s.optString("title"),video=s.getJSONObject("resourceId").optString("videoId");
                version.append('|').append(item.getString("etag"));
                if(!video.matches("[A-Za-z0-9_-]{11}")||title.equals("Private video")||title.equals("Deleted video")){
                    unavailable++;continue;
                }
                result.items.add(item.getString("id"));result.ids.add(video);
                result.tracks.put(p.remember(new NativeTrack(video,title,s.optString("videoOwnerChannelTitle"),"",0,
                        "https://i.ytimg.com/vi/"+video+"/hqdefault.jpg",false)));
            }
            cursor=page.optString("nextPageToken");
        }while(!cursor.isEmpty()&&++pages<4);
        boolean partial=unavailable>0||!cursor.isEmpty()||result.ids.size()!=count;
        result.view.put("partial",partial).put("unavailable",unavailable).put("count",count)
                .put("version",UUID.nameUUIDFromBytes(version.toString().getBytes(StandardCharsets.UTF_8)).toString())
                .put("owner",!partial&&channel.equals(result.snippet.getString("channelId"))&&owned.contains(id));
        return result;
    }

    JSONObject call(Phone p,JSONObject r,BiConsumer<String,CompletableFuture<Boolean>> ask)throws Exception{
        int session=epoch;
        p.require(Phones.VIEW);
        String op=r.getString("op");
        if(op.equals("accountLists"))return lists(p);
        String id=r.optString("id");
        if(!id.isEmpty()&&!id.matches("[A-Za-z0-9_-]{2,128}"))throw new Problem("Invalid playlist.");
        if(op.equals("accountOpen"))return read(p,id).view;
        p.require(Phones.EDIT);
        synchronized(writes){
            return edit(p,r,ask,session,id);
        }
    }

    private void check(Phone p,int session){
        p.require(Phones.EDIT);
        if(epoch!=session||!authorized()||Thread.currentThread().isInterrupted())throw new Problem("Account disconnected.");
    }
    private JSONObject edit(Phone p,JSONObject r,BiConsumer<String,CompletableFuture<Boolean>> ask,int session,String id)throws Exception{
        check(p,session);
        String action=r.getString("action");
        boolean create=action.equals("create");
        if(create!=id.isEmpty())throw new Problem("Check the destination.");
        Copy before=create?null:read(p,id);
        if(!create&&(!before.view.getBoolean("owner")||!before.view.getString("version").equals(r.optString("version"))))
            throw new Problem("Playlist changed or read-only. Open it again.");
        String title=create||action.equals("rename")?Library.title(r):before.view.getString("title");
        int from=r.optInt("from",-1),to=r.optInt("to",-1);
        List<NativeTrack> adding=create||action.equals("add")?p.selection(r):Collections.emptyList();
        List<String> expected=create?new ArrayList<>():new ArrayList<>(before.ids);
        if(expected.size()+adding.size()>200)throw new Problem("Choose a playlist and selection of up to 200 songs in total.");
        String change;
        switch(action){
            case "create": case "add":
                change=(create?"Create private playlist and add ":"Add ")+adding.size()+" songs";
                for(NativeTrack t:adding)expected.add(t.videoId);
                break;
            case "rename":change="Rename “"+before.view.getString("title")+"”";break;
            case "remove":case "move":
                if(from<0||from>=expected.size())throw new Problem("Invalid position.");
                change=(action.equals("remove")?"Remove ":"Move ")+before.tracks.getJSONObject(from).getString("title");
                String song=expected.remove(from);
                if(action.equals("move")){expected.add(to,song);change+=" to position "+(to+1);}
                break;
            default:throw new Problem("Unknown playlist change.");
        }
        CompletableFuture<Boolean> decision=new CompletableFuture<>();
        ask.accept(label+"  ·  "+p.name+"\n"+change+"\nPlaylist “"+title+"”",decision);
        if(!decision.get(60,TimeUnit.SECONDS))throw new Problem("The TV declined the change.");
        check(p,session);
        if(!create&&!read(p,id).view.getString("version").equals(before.view.getString("version")))
            throw new Problem("Playlist changed while awaiting approval. Reopen it.");
        check(p,session);
        if(create){
            JSONObject body=new JSONObject().put("snippet",new JSONObject().put("title",title))
                    .put("status",new JSONObject().put("privacyStatus","private"));
            id=api("POST","playlists?part=snippet,status",body).getString("id");owned.add(id);
        }
        try{
            if(action.equals("rename")){
                JSONObject s=before.snippet;
                JSONObject patch=new JSONObject().put("title",title).put("description",s.optString("description"));
                if(s.has("defaultLanguage"))patch.put("defaultLanguage",s.getString("defaultLanguage"));
                api("PUT","playlists?part=snippet",new JSONObject().put("id",id).put("snippet",patch));
            }else if(action.equals("remove")){
                api("DELETE","playlistItems?id="+encode(before.items.get(from)),null);
            }else if(action.equals("move")){
                JSONObject snippet=item(id,before.ids.get(from)).put("position",to);
                api("PUT","playlistItems?part=snippet",new JSONObject().put("id",before.items.get(from)).put("snippet",snippet));
            }
            for(NativeTrack t:adding){
                check(p,session);
                api("POST","playlistItems?part=snippet",new JSONObject().put("snippet",item(id,t.videoId)));
            }
        }catch(Exception uncertain){check(p,session);}
        Copy after;
        try{after=read(p,id);}catch(Exception e){throw new Problem("Could not verify the result. Reopen YouTube Music before retrying.");}
        check(p,session);
        if(!after.ids.equals(expected)||!after.view.getString("title").equals(title)||after.view.optBoolean("partial")){
            int done=after.ids.size();
            if(!adding.isEmpty()&&done>=expected.size()-adding.size()&&done<expected.size()
                    &&!after.view.optBoolean("partial")&&expected.subList(0,done).equals(after.ids)){
                after.view.put("missing",new JSONArray(expected.subList(done,expected.size())));
                after.view.put("notice",(expected.size()-done)+" songs still missing. Review and retry only these songs.");
            }else after.view.put("notice","Result differs from the request. Review the refreshed playlist.");
        }
        return after.view;
    }
    private static JSONObject item(String playlist,String video)throws JSONException{
        return new JSONObject().put("playlistId",playlist).put("resourceId",
                new JSONObject().put("kind","youtube#video").put("videoId",video));
    }
}
