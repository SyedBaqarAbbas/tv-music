package dev.ytmusictv.nativeapp.remote;

import android.content.Context;
import android.net.*;
import android.os.*;
import dev.ytmusictv.nativeapp.remote.Phones.Phone;
import dev.ytmusictv.nativeapp.playback.NativePlaybackService;
import dev.ytmusictv.nativeapp.playback.PlaybackDiagnostics;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Owned by the native activity, active only from explicit opt-in until pause or shutdown. */
public final class RemoteHost implements LanServer.Api,AutoCloseable {
    public interface Listener {
        void refresh();
        void stopped(String reason);
        void confirm(String summary, CompletableFuture<Boolean> decision);
    }
    private final Context context;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Listener ui;
    private final ConnectivityManager cm;
    private final Library library;
    private final PlaybackDiagnostics logs;
    private final RemoteArtwork artwork=new RemoteArtwork();
    private final PlayerRemote player=new PlayerRemote();
    private final Phones phones=new Phones();
    private final PhonePreloads previews=new PhonePreloads();
    private final Runnable expirePreviews=this::publishPreviews;

    private void publishPreviews(){
        main.removeCallbacks(expirePreviews);
        long now=SystemClock.elapsedRealtime();
        previews.expire(now);
        var engine=NativePlaybackService.foregroundPlayer();
        if(engine!=null)engine.setPhonePreloads(previews.rows(),previews.focus());
        long next=previews.nextExpiry();
        if(next!=Long.MAX_VALUE)main.postDelayed(expirePreviews,next-now);
    }

    private final ExecutorService setup=Executors.newSingleThreadExecutor();
    private final Semaphore jobs=new Semaphore(4);
    private final Map<String,byte[]> assets=new HashMap<>();
    private Network network;
    private InetAddress address;
    private LanServer server;
    private YouTubeAccount account;
    private volatile boolean closed;
    private boolean registered;
    private final ConnectivityManager.NetworkCallback changes=new ConnectivityManager.NetworkCallback(){
        @Override public void onLost(Network n){if(n.equals(network))networkChanged();}
        @Override public void onAvailable(Network n){if(!n.equals(network))networkChanged();}
        @Override public void onLinkPropertiesChanged(Network n,LinkProperties props){
            if(n.equals(network)&&!address.equals(ip(props)))networkChanged();
        }
    };
    private void networkChanged(){
        if(!closed){close();ui.stopped("TV network changed. Open Connect phone again for the new address.");}
    }
    private static InetAddress ip(LinkProperties props){
        if(props!=null)for(LinkAddress link:props.getLinkAddresses()){
            InetAddress candidate=link.getAddress();
            if(candidate instanceof Inet4Address&&candidate.isSiteLocalAddress())return candidate;
        }
        return null;
    }

    public RemoteHost(Context c,Listener listener){
        context=c.getApplicationContext();ui=listener;
        logs=new PlaybackDiagnostics(context);
        cm=context.getSystemService(ConnectivityManager.class);library=new Library(context);
    }
    public void start(){
        network=cm.getActiveNetwork();
        NetworkCapabilities caps=network==null?null:cm.getNetworkCapabilities(network);
        if(caps==null||(!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                ||(address=ip(cm.getLinkProperties(network)))==null){
            close();ui.stopped("Connect the TV to home Wi-Fi or Ethernet, then try again.");return;
        }
        cm.registerDefaultNetworkCallback(changes,main);registered=true;
        setup.execute(()->{
            try{
                RemoteConfig settings=new RemoteConfig(context.getFilesDir());
                for(String name:new String[]{"index.html","remote.js","remote.css","spotify-import.js"}){
                    try(InputStream input=context.getAssets().open("remote/"+name)){
                        ByteArrayOutputStream sink=new ByteArrayOutputStream();
                        byte[] buffer=new byte[8192];
                        for(int n;(n=input.read(buffer))!=-1;)sink.write(buffer,0,n);
                        assets.put(name,sink.toByteArray());
                    }
                }
                LanServer bound=new LanServer(address,settings.factory,settings.name,this);
                main.post(()->{
                    if(closed){bound.close();return;}
                    server=bound;
                    if(settings.supportsAccount())account=new YouTubeAccount(settings,()->main.post(this::accountChanged));
                    server.start();ui.refresh();
                });
            }catch(Exception error){
                main.post(()->{if(!closed){close();ui.stopped("Cannot start phone control. Check the network, port 8787 and optional HTTPS settings.");}});
            }
        });
    }
    public String origin(){return server==null?"":server.origin;}
    public byte[] asset(String name){return assets.get(name);}
    public void panel(boolean visible){phones.panel(visible);}
    public List<Phone> devices(){return phones.list();}
    public void allow(Phone p){phones.allow(p,SystemClock.elapsedRealtime());ui.refresh();}
    public void remove(Phone p){phones.remove(p);if(previews.remove(p))publishPreviews();ui.refresh();}
    public void clear(){phones.clear();previews.clear();publishPreviews();ui.refresh();}
    public void grant(Phone p,int mask){
        if(!logs.isEnabled())mask&=~Phones.LOGS;
        if(p.allowed())phones.grant(p,linked()?mask:mask&Phones.DEVICE_ACCESS);
        ui.refresh();
    }
    public boolean logsEnabled(){return logs.isEnabled();}
    public void revokePlaybackLogs(){
        for(Phone p:devices())if(p.allowed())phones.grant(p,p.rights()&~Phones.LOGS);
        ui.refresh();
    }
    public boolean configured(){return account!=null;}
    public boolean linked(){return account!=null&&account.authorized();}
    public String accountLabel(){return account==null?"":account.label();}
    public void link(){if(account!=null)account.link(setup);}
    public void unlink(){if(account!=null)account.unlink();}
    private void accountChanged(){
        if(closed)return;
        if(!linked())for(Phone p:devices())if(p.allowed())phones.grant(p,p.rights()&Phones.DEVICE_ACCESS);
        ui.refresh();
    }
    private <T> T onTV(Callable<T> work)throws Exception{
        FutureTask<T> task=new FutureTask<>(()->{if(closed)throw new Problem("Disconnected.");return work.call();});
        main.post(task);
        try{return task.get(4,TimeUnit.SECONDS);}
        catch(ExecutionException failure){
            if(failure.getCause() instanceof Problem)throw (Problem)failure.getCause();
            throw failure;
        }finally{task.cancel(false);}
    }
    private void expire(){
        if(closed)return;
        int size=devices().size();
        phones.expire(SystemClock.elapsedRealtime());
        if(devices().size()!=size)ui.refresh();
    }
    private JSONObject handle(String key,JSONObject r,String op,Phone[] worker)throws Exception{
        long now=SystemClock.elapsedRealtime();
        if(op.equals("pair")){
            Phone p=phones.request(r.getString("name"),now);
            main.postDelayed(this::expire,Phones.WINDOW+10);
            main.postDelayed(this::expire,12*3600_000L+10);
            ui.refresh();
            return new JSONObject().put("token",p.token).put("code",p.code);
        }
        Phone p=phones.find(key,now);
        if(p==null)return new JSONObject().put("disconnected",true);
        if(op.equals("bye")){remove(p);return new JSONObject().put("disconnected",true);}
        if(!p.allowed())return new JSONObject().put("waiting",p.code);
        if(op.equals("playbackLogs")){
            // Check access and take the bounded snapshot in the same TV turn as revocations.
            p.require(Phones.LOGS);
            if(!logs.isEnabled())throw new Problem("Playback logs are off on the TV.");
            return new JSONObject().put("log",logs.read());
        }
        if(op.equals("state")){
            if(previews.update(p,r.optString("first"),r.optString("focus"),now))publishPreviews();
            return player.state(p,p.rightsVersion==r.optLong("rightsVersion",-1)?r.optString("known"):"")
                .put("rights",p.rights()).put("rightsVersion",p.rightsVersion)
                .put("tv",Build.MODEL).put("account",linked()&&(p.rights()&Phones.VIEW)!=0?account.label():"");
        }
        switch(op){
            case "control":p.accept(r.getLong("seq"));player.apply(p,r);return new JSONObject();
            case "saveList":case "deleteList":case "accountWrite":p.accept(r.getLong("seq"));break;
            case "search":case "collection":case "link":
                if(previews.remove(p))publishPreviews();
                break;
            case "matchSong":p.reserveMatch(now);break;
            case "art":case "lists":case "openList":case "more":
            case "accountLists":case "accountOpen":break;
            default:throw new Problem("Unknown request.");
        }
        worker[0]=p;return null;
    }
    @Override public JSONObject call(String key,JSONObject r)throws Exception{
        String op=r.getString("op");
        Phone[] worker=new Phone[1];
        JSONObject quick=onTV(()->handle(key,r,op,worker));
        if(quick!=null)return quick;
        Phone p=worker[0];long rights=p.rightsVersion;
        if(op.equals("art")){
            JSONObject result=artwork.get(p,r);
            if(!p.allowed()||p.rightsVersion!=rights)throw new Problem("Access changed.");
            return result;
        }
        if(!jobs.tryAcquire())throw new Problem("TV busy. Please try again.");
        try{
            JSONObject result;
            switch(op){
                case "lists":case "openList":case "saveList":case "deleteList":
                    result=library.call(p,r);break;
                case "accountLists":case "accountOpen":case "accountWrite":
                    if(!linked())throw new Problem("Link YouTube Music on the TV first.");
                    result=account.call(p,r,(summary,choice)->main.post(()->{
                        if(!closed&&p.allowed()&&rights==p.rightsVersion)ui.confirm(summary,choice);
                        else choice.complete(false);
                    }));break;
                default:result=Catalogue.call(p,r);
            }
            if(!p.allowed()||rights!=p.rightsVersion)throw new Problem("Access changed. Reload the list.");
            return result;
        }finally{jobs.release();}
    }
    @Override public void close(){
        if(closed)return;
        closed=true;phones.clear();previews.clear();publishPreviews();main.removeCallbacksAndMessages(null);
        if(account!=null)account.unlink();
        if(registered)cm.unregisterNetworkCallback(changes);
        if(server!=null)server.close();
        artwork.close();
        setup.shutdownNow();
    }
}
