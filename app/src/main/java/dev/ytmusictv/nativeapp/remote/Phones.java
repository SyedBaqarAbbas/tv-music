package dev.ytmusictv.nativeapp.remote;

import dev.ytmusictv.nativeapp.model.*;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

/** Session and approval decisions are serialized with TV commands on the player thread. */
public final class Phones {
    public static final int LOCAL=1, VIEW=2, EDIT=4, LOGS=8, LIMIT=4;
    static final int DEVICE_ACCESS=LOCAL|LOGS;
    public static final long WINDOW=120_000;
    private final SecureRandom random = new SecureRandom();
    private final LinkedHashMap<String,Phone> devices = new LinkedHashMap<>();
    private final ArrayDeque<Long> attempts = new ArrayDeque<>();
    private boolean pairing;

    public static final class Phone {
        public final String name,code;
        final String token;
        final long created;
        volatile boolean approved,revoked;
        volatile int permissions;
        volatile long rightsVersion;
        long lastSequence;
        final AtomicBoolean browsing=new AtomicBoolean();
        final NativeMusicProvider provider=new NativeMusicProvider(null,null);
        volatile NativeSongPage more;
        String playlist="",cursor="";
        final Map<String,NativeCollection> collections = bounded(256);
        private final Map<String,NativeTrack> songs=bounded(800);
        private final Map<String,String> covers=bounded(1024);
        synchronized String cover(String url){
            if(url==null||url.isEmpty())return "";
            String key=UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
            covers.put(key,url);return key;
        }
        synchronized String artwork(String key){
            require(0);
            String url=covers.get(key);
            if(url==null)throw new Problem("Artwork unavailable.");
            return url;
        }
        private static <T> Map<String,T> bounded(int max){
            return new LinkedHashMap<String,T>(32,.75f,true){
                @Override protected boolean removeEldestEntry(Map.Entry<String,T> e){return size()>max;}
            };
        }
        Phone(String token,String name,String code,long now){
            this.token=token;this.name=name;this.code=code;created=now;
        }
        public boolean allowed(){return approved&&!revoked;}
        public int rights(){return permissions;}
        public void require(int mask){
            if(!allowed()||(permissions&mask)!=mask)throw new Problem("Permission required on the TV.");
        }
        public synchronized JSONObject remember(NativeTrack track) throws JSONException {
            String id=track.videoId;
            if(!id.matches("[A-Za-z0-9_-]{11}"))throw new Problem("This recording is unavailable.");
            // A queue refresh can contain an older copy of the same ID without release metadata.
            NativeTrack known=songs.get(id);
            if(known!=null&&known!=track){
                NativeTrack.Type type=track.type;
                if(type==NativeTrack.Type.UNKNOWN||type==NativeTrack.Type.VIDEO&&known.isVideoSource)type=known.type;
                boolean retainArtist=track.artistId.isEmpty()&&!known.artistId.isEmpty()
                        &&(track.artist.isEmpty()||track.artist.equals(known.artist));
                boolean retainAlbum=track.albumId.isEmpty()&&!known.albumId.isEmpty()
                        &&(track.album.isEmpty()||track.album.equals(known.album));
                if(type!=track.type||track.artist.isEmpty()||track.album.isEmpty()||track.durationSeconds==0||retainArtist||retainAlbum){
                    track=new NativeTrack(id,track.title,track.artist.isEmpty()?known.artist:track.artist,
                            track.album.isEmpty()?known.album:track.album,
                            track.durationSeconds==0?known.durationSeconds:track.durationSeconds,
                            track.thumbnailUrl.isEmpty()?known.thumbnailUrl:track.thumbnailUrl,type,
                            retainArtist?known.artistId:track.artistId,retainAlbum?known.albumId:track.albumId);
                }
            }
            songs.put(id,track);
            return publicTrack(track).put("art",cover(track.thumbnailUrl));
        }
        public synchronized List<NativeTrack> selection(JSONObject request) throws JSONException {
            JSONArray ids=request.getJSONArray("ids");
            if(ids.length()>200)throw new Problem("Select up to 200 songs.");
            List<NativeTrack> selected=new ArrayList<>();
            for(int i=0;i<ids.length();i++){
                NativeTrack track=songs.get(ids.getString(i));
                if(track==null)throw new Problem("Selection expired. Reopen the list and try again.");
                selected.add(track);
            }
            return selected;
        }
        public static JSONObject encode(NativeTrack t) throws JSONException {
            JSONObject saved=publicTrack(t);
            if(!t.artistId.isEmpty())saved.put("artistId",t.artistId);
            if(!t.albumId.isEmpty())saved.put("albumId",t.albumId);
            return saved;
        }
        private static JSONObject publicTrack(NativeTrack t) throws JSONException {
            return new JSONObject().put("id",t.videoId).put("title",t.title).put("artist",t.artist)
                    .put("album",t.album).put("duration",t.durationSeconds).put("art",t.thumbnailUrl).put("video",t.isVideoSource)
                    .put("type",t.type.name());
        }
        public static NativeTrack decode(JSONObject o) throws JSONException {
            return new NativeTrack(o.getString("id"),o.getString("title"),o.optString("artist"),o.optString("album"),
                    o.optInt("duration"),o.optString("art"),NativeTrack.Type.restore(o.optString("type"),o.optBoolean("video")),
                    o.optString("artistId"),o.optString("albumId"));
        }
        synchronized void change(int mask){
            if(permissions!=mask){permissions=mask;rightsVersion++;songs.clear();covers.clear();}
        }
        private long nextMatch;
        void reserveMatch(long now){
            require(LOCAL);
            if(now<nextMatch)throw new Problem("Wait a moment before matching another song.");
            nextMatch=now+300;
        }
        void accept(long seq){
            if(seq<=lastSequence)throw new Problem("Request already received. Check the updated list.");
            if(seq<=0||seq>9007199254740991L)throw new Problem("Invalid request number.");
            lastSequence=seq;
        }
    }
    public void panel(boolean visible){
        pairing=visible;
        if(!visible)for(Phone p:list())if(!p.allowed())remove(p);
    }
    public Phone request(String name,long now){
        if(!pairing)throw new Problem("Open Connect phone on the TV first.");
        expire(now);
        while(!attempts.isEmpty()&&now-attempts.peekFirst()>60_000)attempts.removeFirst();
        if(attempts.size()>=12)throw new Problem("Too many requests. Wait a minute.");
        if(devices.size()>=LIMIT)throw new Problem("Four phones are connected or waiting. Disconnect one on the TV.");
        attempts.addLast(now);
        String label=name.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}]","").trim();
        if(label.isEmpty()||label.length()>32)throw new Problem("Enter a short phone name.");
        String code;
        do {code=Integer.toString(100000+random.nextInt(900000));} while(hasCode(code));
        String token=UUID.randomUUID().toString()+UUID.randomUUID();
        Phone p=new Phone(token,label,code,now);
        devices.put(token,p);return p;
    }
    private boolean hasCode(String code){for(Phone p:devices.values())if(p.code.equals(code))return true;return false;}
    public List<Phone> list(){return new ArrayList<>(devices.values());}
    public Phone find(String key,long now){
        expire(now);
        return devices.get(key);
    }
    public void expire(long now){
        for(Phone p:list())if(now-p.created>=(p.approved?12*3600_000L:WINDOW))remove(p);
    }
    public void allow(Phone p,long now){
        if(pairing&&find(p.token,now)==p)p.approved=true;
    }
    public void grant(Phone p,int flags){
        p.require(0);p.change((flags&EDIT)!=0?flags|VIEW:flags);
    }
    public void remove(Phone p){
        devices.remove(p.token);p.revoked=true;p.change(0);p.provider.close();
    }
    public void clear(){for(Phone p:list())remove(p);}
}
