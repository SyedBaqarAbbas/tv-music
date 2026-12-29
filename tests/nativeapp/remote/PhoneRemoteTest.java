package dev.ytmusictv.nativeapp.remote;

import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.model.NativeSongPage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import javax.net.ServerSocketFactory;
import org.json.*;

public final class PhoneRemoteTest {
    static int tests;
    static void check(boolean condition){if(!condition)throw new AssertionError("Check "+(tests+1));tests++;}
    interface Work {void run()throws Exception;}
    static void rejected(Work work)throws Exception{
        try{work.run();throw new AssertionError("Expected refusal");}catch(Problem expected){tests++;}
    }
    static void imports()throws Exception{
        Phones phones=new Phones();
        phones.panel(true);
        Phones.Phone phone=phones.request("Import",0);
        JSONObject lookup=new JSONObject().put("op","matchSong").put("q","Example");
        rejected(()->phone.reserveMatch(1));
        phones.allow(phone,1);
        phones.grant(phone,Phones.EDIT);
        rejected(()->phone.reserveMatch(1));
        rejected(()->Catalogue.call(phone,lookup));
        phones.grant(phone,Phones.LOCAL);
        phone.reserveMatch(0);
        rejected(()->phone.reserveMatch(299));
        phone.reserveMatch(300);
        rejected(()->Catalogue.call(phone,lookup.put("q"," ".repeat(3))));
        rejected(()->Catalogue.call(phone,lookup.put("q","x".repeat(257))));
        JSONArray ids=new JSONArray();
        for(int i=0;i<200;i++){
            List<NativeTrack> hits=new ArrayList<>();
            for(int j=0;j<4;j++)hits.add(new NativeTrack("track"+(100000+4*i+j),"Title","Artist","",120,"",false));
            JSONArray rows=Catalogue.matches(phone,hits);
            check(rows.length()==3);
            ids.put(rows.getJSONObject(i%3).getString("id"));
        }
        for(int i=0;i<200;i++)phone.remember(new NativeTrack("queue"+(100000+i),"Q","A","",120,"",false));
        check(phone.selection(new JSONObject().put("ids",ids)).size()==200);
        phones.grant(phone,0);
        rejected(()->Catalogue.matches(phone,List.of()));
        rejected(()->phone.selection(new JSONObject().put("ids",ids)));
        phones.clear();
    }
    static void sessions()throws Exception{
        Phones phones=new Phones();
        rejected(()->phones.request("Outside",1));
        phones.panel(true);
        Phones.Phone one=phones.request(" Test\nphone \u202e",1);
        Phones.Phone two=phones.request("Second",20000);
        check(one.name.equals("Testphone")&&!one.token.equals(two.token)&&!one.code.equals(two.code));
        check(one.code.matches("[0-9]{6}"));
        check(!one.allowed()&&phones.find(one.code,2)==null&&phones.find("",2)==null);
        rejected(()->phones.grant(one,Phones.EDIT));
        phones.allow(one,30000);
        check(one.allowed()&&!two.allowed()&&one.rights()==0);
        rejected(()->one.require(Phones.LOCAL));
        rejected(()->one.require(Phones.VIEW));
        phones.grant(one,Phones.EDIT);
        check(one.rights()==(Phones.EDIT|Phones.VIEW)&&two.rights()==0);
        phones.panel(false);
        check(phones.find(two.token,30001)==null&&one.allowed());
        phones.panel(true);
        Phones.Phone early=phones.request("Early",40000);
        Phones.Phone late=phones.request("Late",43000);
        Phones.Phone fourth=phones.request("Fourth",46000);
        rejected(()->phones.request("Fifth",47000));
        phones.allow(late,50000);
        phones.allow(early,40000+Phones.WINDOW);
        check(!early.allowed()&&late.allowed()&&phones.find(fourth.token,160001)==fourth);
        check(phones.find(fourth.token,166000)==null);
        one.accept(1);rejected(()->one.accept(1));one.accept(5);rejected(()->one.accept(4));
        late.accept(1);rejected(()->late.accept(Long.MAX_VALUE));
        String id="ABCDEFGHIJK";
        String original="https://lh3.googleusercontent.com/path";
        NativeTrack song=new NativeTrack(id,"Sample","Artist","",90,original,true);
        for(NativeTrack.Type type:NativeTrack.Type.values()){
            NativeTrack variant=new NativeTrack(id,"Sample","Artist","Single",90,original,type);
            if(Phones.Phone.decode(Phones.Phone.encode(variant)).type!=type)throw new AssertionError("Lost type");
        }
        NativeTrack clip=new NativeTrack("ABCDEFGHIJL","Clip","Artist","",100,original,true);
        PhonePreloads hints=new PhonePreloads();
        one.more=NativeSongPage.search(List.of(song,clip),"sample",NativeSongPage.Filter.SONG,"");
        late.more=NativeSongPage.search(List.of(clip),"clip",NativeSongPage.Filter.VIDEO,"");
        check(!hints.update(two,id,id,1));
        check(!hints.update(one,clip.videoId,id,1));
        check(hints.update(one,id,"absent",1)&&hints.focus()==null);
        check(hints.update(one,id,clip.videoId,2)&&hints.focus()==clip);
        check(!hints.update(one,id,clip.videoId,5)&&hints.nextExpiry()==5005);
        check(hints.update(late,clip.videoId,"",6)&&hints.rows().equals(List.of(clip,song,clip)));
        one.more=null;
        hints.expire(7);
        check(hints.focus()==null&&hints.rows().equals(List.of(clip)));
        hints.expire(5006);
        check(hints.rows().isEmpty()&&hints.nextExpiry()==Long.MAX_VALUE);
        JSONObject data=one.remember(song);
        check(Phones.Phone.decode(data).videoId.equals(id)&&!data.has("cookie")&&!data.has("url"));
        check(!data.toString().contains(original)&&one.artwork(data.getString("art")).equals(original));
        rejected(()->late.artwork(data.getString("art")));
        rejected(()->one.artwork(original));
        check(RemoteArtwork.trusted(URI.create(original)));
        for(String url:Arrays.asList("http://i.ytimg.com/a","https://i.ytimg.com.example.org/a",
                "https://localhost/a","https://example.org@i.ytimg.com/a","https://i.ytimg.com:80/a"))
            check(!RemoteArtwork.trusted(URI.create(url)));
        JSONObject batch=new JSONObject().put("ids",new JSONArray(Arrays.asList(id,id)));
        check(one.selection(batch).equals(Arrays.asList(song,song)));
        var linked=new NativeTrack(id,"Sample","Artist","Release",90,original,NativeTrack.Type.MUSIC_VIDEO,
                "UC_artist","MPRE_release");
        JSONObject visible=one.remember(linked);
        check(!visible.has("artistId")&&!visible.has("albumId"));
        var saved=Phones.Phone.decode(Phones.Phone.encode(linked));
        check(saved.artistId.equals("UC_artist")&&saved.albumId.equals("MPRE_release"));
        one.remember(song);
        check(one.selection(batch).get(0).type==NativeTrack.Type.MUSIC_VIDEO);
        check(one.selection(batch).get(0).album.equals("Release"));
        check(one.selection(batch).get(0).artistId.equals("UC_artist"));
        check(one.selection(batch).get(0).albumId.equals("MPRE_release"));
        rejected(()->late.selection(batch));
        rejected(()->one.selection(new JSONObject().put("ids",new JSONArray(Collections.nCopies(201,id)))));
        phones.grant(one,Phones.LOCAL);
        rejected(()->one.selection(batch));
        check(one.rightsVersion==2);
        phones.remove(late);check(!late.allowed()&&one.allowed());
        check(phones.find(one.token,12*3600000L+1)==null);
        phones.clear();
        rejected(()->Library.title(new JSONObject().put("title","  ")));
        rejected(()->Library.title(new JSONObject().put("title","a\nb")));
        for(int i=0;i<12;i++)phones.remove(phones.request("Rate",50000000));
        rejected(()->phones.request("Again",50000001));
        phones.remove(phones.request("After cooldown",50061000));
    }
    static String send(String path,String host,String origin,String type,String header,String body)throws Exception{
        try(Socket s=new Socket("127.0.0.1",8787)){
            s.setSoTimeout(3000);
            byte[] data=body.getBytes(StandardCharsets.UTF_8);
            String request=path+" HTTP/1.1\r\nHost: "+host+"\r\n"+(origin.isEmpty()?"":"Origin: "+origin+"\r\n")+
                "Content-Type: "+type+"\r\n"+header+"Content-Length: "+data.length+"\r\n\r\n";
            s.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            s.getOutputStream().write(data);
            return new String(s.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    static void web()throws Exception{
        File dir=Files.createTempDirectory("phone-config").toFile();
        File file=new File(dir,"phone-remote.properties");
        try{
            check(!new RemoteConfig(dir).supportsAccount());
            Files.writeString(file.toPath(),"hostname=invalid\n");
            try{new RemoteConfig(dir);throw new AssertionError("Expected configuration failure");}
            catch(IOException expected){tests++;}
        }finally{Files.deleteIfExists(file.toPath());Files.deleteIfExists(dir.toPath());}
        String host="127.0.0.1:8787",origin="http://"+host,post="POST /api",type="application/json",
                marker="X-TV-Remote: 1\r\n",json="{\"op\":\"state\"}";
        int[] calls={0};
        LanServer.Api api=new LanServer.Api(){
            public byte[] asset(String name){return name.getBytes(StandardCharsets.UTF_8);}
            public JSONObject call(String key,JSONObject input)throws Exception{
                calls[0]++;
                if(input.getString("op").equals("invalid"))throw new IOException("private error detail");
                return new JSONObject().put("active",key.equals("fixture"));
            }
        };
        try(LanServer server=new LanServer(InetAddress.getByName("127.0.0.1"),ServerSocketFactory.getDefault(),"",api)){
            server.start();check(origin.equals(server.origin)&&!origin.contains("?"));
            String page=send("GET /",host,"",type,"","");
            check(page.endsWith("index.html")&&page.contains("no-store")&&page.contains("frame-ancestors 'none'"));
            check(send("GET /spotify-import.js",host,"",type,"","").endsWith("spotify-import.js"));
            check(send("GET /api",host,"",type,"","").contains(" 404 "));
            check(send(post,"example.org",origin,type,marker,json).contains(" 403 "));
            check(send(post,host,"https://example.org",type,marker,json).contains(" 403 "));
            check(send(post,host,"",type,marker,json).contains(" 403 "));
            check(send(post,host,origin,"text/plain",marker,json).contains(" 403 "));
            check(send(post,host,origin,type,"",json).contains(" 403 "));
            check(send(post,host,origin,type,marker+"Transfer-Encoding: chunked\r\n",json).contains(" 403 "));
            check(send(post,host,origin,type,marker," ".repeat(32769)).contains(" 413 "));
            check(calls[0]==0);
            check(send(post,host,origin,type,marker,json).endsWith("{\"active\":false}"));
            check(send(post,host,origin,type,marker+"X-Session: fixture\r\n",json).endsWith("{\"active\":true}"));
            String error=send(post,host,origin,type,marker,"{\"op\":\"invalid\"}");
            check(error.contains("Request failed")&&!error.contains("private error detail")&&calls[0]==3);
        }
    }
    public static void main(String[] args)throws Exception{
        sessions();imports();web();System.out.println(tests+" phone permission and HTTP checks passed");
    }
}
