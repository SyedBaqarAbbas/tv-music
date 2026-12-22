package dev.ytmusictv.nativeapp.remote;

import android.os.SystemClock;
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
final class YouTubeAccount {
    private static final String API="https://www.googleapis.com/youtube/v3/";
    private final RemoteConfig config;
    private final Runnable changed;
    private volatile String label="Link YouTube Music";
    private volatile GoogleLists playlists;
    private volatile int epoch;
    private volatile boolean connecting;

    YouTubeAccount(RemoteConfig config,Runnable changed){this.config=config;this.changed=changed;}
    String label(){return label;}
    boolean authorized(){return playlists!=null;}
    JSONObject call(Phone p,JSONObject request,BiConsumer<String,CompletableFuture<Boolean>> ask)throws Exception{
        GoogleLists current=playlists;
        if(current==null)throw new Problem("Link YouTube Music on the TV first.");
        return current.call(p,request,ask);
    }
    synchronized void unlink(){
        epoch++;playlists=null;connecting=false;label="Link YouTube Music";changed.run();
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
                    String token=reply.getString("access_token");
                    GoogleLists.Service service=(method,resource,body)->{
                        if(attempt!=epoch)throw new Problem("Account disconnected.");
                        JSONObject result=request(method,API+resource,body==null?null:body.toString(),token,attempt);
                        if(attempt!=epoch)throw new Problem("Account disconnected.");
                        return result;
                    };
                    JSONObject me=service.send("GET","channels?part=snippet&mine=true",null).getJSONArray("items").getJSONObject(0);
                    synchronized(this){
                        if(attempt!=epoch)return;
                        label=me.getJSONObject("snippet").getString("title");
                        playlists=new GoogleLists(service,me.getString("id"),label);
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
        return request("POST","https://oauth2.googleapis.com/"+endpoint,data,null,-1);
    }
    private JSONObject request(String method,String url,String data,String token,int attempt)throws Exception{
        boolean auth=token!=null;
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
            if(auth&&status==401){synchronized(this){if(epoch==attempt)unlink();}throw new Problem("Google authorization expired. Relink on the TV.");}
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
}
