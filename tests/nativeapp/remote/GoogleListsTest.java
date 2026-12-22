package dev.ytmusictv.nativeapp.remote;

import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import org.json.*;

/** Owner decisions, ordered duplicates and interrupted writes with an entirely in-memory API. */
public final class GoogleListsTest {
    private static final String A="aaaaaaaaaaa",B="bbbbbbbbbbb",ID="PL1234567890";
    private static int checks;
    private static void expect(boolean result){checks++;if(!result)throw new AssertionError("Assertion "+checks);}
    private interface Task {void run()throws Exception;}
    private static void denied(Task task)throws Exception{
        try{task.run();throw new AssertionError("Expected refusal");}catch(Problem expected){checks++;}
    }
    private static class Fake implements GoogleLists.Service {
        final List<JSONObject> entries=new ArrayList<>();
        int version,changes,failAt=-1;
        String title="Start",owner="test";
        boolean offline;
        public JSONObject send(String method,String path,JSONObject body)throws Exception{
            boolean list=path.startsWith("playlists?");
            if(method.equals("GET")){
                if(offline)throw new IOException();
                if(!list)return new JSONObject().put("items",new JSONArray(entries));
                JSONObject snippet=new JSONObject().put("title",title).put("channelId",owner)
                        .put("tags",new JSONArray().put("old")).put("description","keep").put("defaultLanguage","en");
                JSONObject row=new JSONObject().put("id",ID).put("snippet",snippet).put("etag","v"+version)
                        .put("contentDetails",new JSONObject().put("itemCount",entries.size()));
                return new JSONObject().put("items",new JSONArray().put(row));
            }
            if(changes==failAt)throw new IOException("Interrupted");
            changes++;version++;
            if(list){
                JSONObject s=body.getJSONObject("snippet");
                if(method.equals("POST")){
                    expect("private".equals(body.getJSONObject("status").getString("privacyStatus")));
                }else{
                    expect(method.equals("PUT")&&!body.has("status")&&"keep".equals(s.getString("description")));
                    expect("en".equals(s.getString("defaultLanguage"))&&"old".equals(s.getJSONArray("tags").getString(0)));
                }
                title=s.getString("title");
                return new JSONObject().put("id",ID);
            }
            if(method.equals("POST")){
                String video=body.getJSONObject("snippet").getJSONObject("resourceId").getString("videoId");
                entries.add(new JSONObject().put("id","i"+version).put("etag","e"+version).put("snippet",
                        new JSONObject().put("title","Name "+video).put("resourceId",new JSONObject().put("videoId",video))));
                return new JSONObject();
            }
            String target=method.equals("DELETE")?path.substring(path.indexOf('=')+1):body.getString("id");
            for(int i=0;i<entries.size();i++)if(target.equals(entries.get(i).getString("id"))){
                JSONObject old=entries.remove(i);
                if(method.equals("PUT"))entries.add(body.getJSONObject("snippet").getInt("position"),old);
                return new JSONObject();
            }
            throw new AssertionError("Missing playlist item");
        }
    }
    private static JSONObject edit(JSONObject list,String action)throws JSONException{
        return new JSONObject().put("op","accountWrite").put("action",action).put("id",list.getString("id"))
                .put("version",list.getString("version"));
    }
    private static final BiConsumer<String,CompletableFuture<Boolean>> confirm=(message,decision)->{
        expect(message.contains("Sample channel")&&message.contains("Test phone")&&message.contains("Playlist"));
        decision.complete(true);
    };
    public static void main(String[] args)throws Exception{
        Fake service=new Fake();
        GoogleLists lists=new GoogleLists(service,"test","Sample channel");
        Phones phones=new Phones();
        phones.panel(true);
        Phones.Phone p=phones.request("Test phone",0);
        phones.allow(p,0);
        JSONObject open=new JSONObject().put("op","accountOpen").put("id",ID);
        JSONObject create=new JSONObject().put("op","accountWrite").put("action","create").put("title","My list")
                .put("ids",new JSONArray(Arrays.asList(A,B,A)));
        denied(()->lists.call(p,open,confirm));
        phones.grant(p,Phones.VIEW);
        denied(()->lists.call(p,create,confirm));
        phones.grant(p,Phones.EDIT);
        for(String id:new String[]{A,B})p.remember(new NativeTrack(id,id,"","",0,"",false));
        denied(()->lists.call(p,create,(message,decision)->decision.complete(false)));
        expect(service.changes==0);
        service.failAt=2;
        JSONObject partial=lists.call(p,create,confirm);
        expect(partial.getJSONArray("tracks").length()==1&&partial.has("notice"));
        JSONArray missing=partial.getJSONArray("missing");
        expect(missing.length()==2&&missing.getString(0).equals(B)&&missing.getString(1).equals(A));
        service.failAt=-1;
        JSONObject complete=lists.call(p,edit(partial,"add").put("ids",missing),confirm);
        expect(!complete.has("notice")&&complete.getInt("count")==3&&complete.getBoolean("owner"));
        denied(()->lists.call(p,edit(partial,"rename").put("title","Stale"),confirm));
        JSONObject renamed=lists.call(p,edit(complete,"rename").put("title","New"),confirm);
        expect("New".equals(renamed.getString("title")));
        String movedItem=service.entries.get(2).getString("id");
        JSONObject moved=lists.call(p,edit(renamed,"move").put("from",2).put("to",1),confirm);
        expect(movedItem.equals(service.entries.get(1).getString("id"))&&!moved.has("notice"));
        JSONObject shorter=lists.call(p,edit(moved,"remove").put("from",1),confirm);
        expect(shorter.getInt("count")==2&&shorter.getJSONArray("tracks").getJSONObject(1).getString("id").equals(B));
        int before=service.changes;
        denied(()->lists.call(p,edit(shorter,"remove").put("from",0),(message,decision)->{
            service.version++;decision.complete(true);
        }));
        service.owner="someone else";
        JSONObject readOnly=lists.call(p,open,confirm);
        expect(!readOnly.getBoolean("owner"));
        denied(()->lists.call(p,edit(readOnly,"remove").put("from",0),confirm));
        service.owner="test";
        service.entries.get(1).getJSONObject("snippet").put("title","Private video");
        JSONObject unavailable=lists.call(p,open,confirm);
        expect(unavailable.getBoolean("partial")&&unavailable.getInt("unavailable")==1&&!unavailable.getBoolean("owner"));
        denied(()->lists.call(p,create,(message,decision)->{
            phones.grant(p,Phones.VIEW);phones.grant(p,Phones.EDIT);decision.complete(true);
        }));
        expect(service.changes==before);
        for(String id:new String[]{A,B})p.remember(new NativeTrack(id,id,"","",0,"",false));
        denied(()->lists.call(p,create,(message,decision)->{service.offline=true;decision.complete(true);}));
        phones.clear();
        System.out.println(checks+" YouTube playlist checks passed");
    }
}
