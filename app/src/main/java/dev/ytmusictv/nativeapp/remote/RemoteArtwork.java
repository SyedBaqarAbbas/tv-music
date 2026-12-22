package dev.ytmusictv.nativeapp.remote;

import dev.ytmusictv.nativeapp.model.NativeArtworkUrl;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Owns only encoded images for approved sessions. Never accepts a URL from a browser. */
final class RemoteArtwork implements AutoCloseable {
    private static final int MAX_BYTES=256*1024;
    private final LinkedHashMap<String,String> cache=new LinkedHashMap<>(32,.75f,true);
    private final Semaphore transfers=new Semaphore(2,true);
    private final Set<HttpsURLConnection> active=ConcurrentHashMap.newKeySet();
    private int characters;
    private volatile boolean closed;

    static boolean trusted(URI uri){
        String host=uri.getHost();
        return "https".equals(uri.getScheme())&&uri.getPort()==-1&&uri.getUserInfo()==null
                &&host!=null&&host.matches("(?i)(?:lh[3-6]|yt3)\\.(googleusercontent|ggpht)\\.com|i\\.ytimg\\.com");
    }

    JSONObject get(Phones.Phone p,JSONObject request)throws Exception{
        String original=p.artwork(request.getString("key"));
        List<String> urls=NativeArtworkUrl.candidates(original,request.optBoolean("large")?448:0);
        for(String url:urls){
            String value;
            synchronized(cache){value=cache.get(url);}
            if(value==null){
                if(!transfers.tryAcquire(4,TimeUnit.SECONDS))break;
                try{
                    p.require(0);
                    synchronized(cache){value=cache.get(url);}
                    if(value==null&&!closed)value=fetch(URI.create(url));
                }catch(IOException|IllegalArgumentException unavailable){continue;}
                finally{transfers.release();}
            }
            if(value!=null)return new JSONObject().put("image",value);
        }
        return new JSONObject();
    }
    private String fetch(URI uri)throws IOException{
        if(!trusted(uri))return null;
        HttpsURLConnection connection=(HttpsURLConnection)uri.toURL().openConnection();
        active.add(connection);
        try{
            if(closed)return null;
            connection.setConnectTimeout(3500);connection.setReadTimeout(4000);
            connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);
            if(connection.getResponseCode()!=200||connection.getContentLengthLong()>MAX_BYTES)return null;
            String type=connection.getContentType();
            if(type==null||!type.matches("image/(jpeg|jpg|png|webp|avif)"))return null;
            try(InputStream input=connection.getInputStream();ByteArrayOutputStream output=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];
                for(int n;(n=input.read(buf))!=-1;){
                    if(closed||output.size()+n>MAX_BYTES)return null;
                    output.write(buf,0,n);
                }
                String value="data:"+type+";base64,"+Base64.getEncoder().encodeToString(output.toByteArray());
                synchronized(cache){
                    if(closed)return null;
                    String old=cache.put(uri.toString(),value);
                    characters+=value.length()-(old==null?0:old.length());
                    while(characters>768*1024||cache.size()>100)
                        characters-=cache.remove(cache.keySet().iterator().next()).length();
                }
                return value;
            }
        }finally{active.remove(connection);connection.disconnect();}
    }
    @Override public void close(){
        closed=true;
        synchronized(cache){cache.clear();characters=0;}
        for(HttpsURLConnection connection:active)connection.disconnect();
    }
}
