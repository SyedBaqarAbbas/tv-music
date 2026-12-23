package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import dev.ytmusictv.nativeapp.model.NativeArtworkUrl;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

/** Visible covers and the album palette share one activity budget. */
final class NativeArtworkView extends ImageView {
    private static final int MAX_BYTES=2*1024*1024;

    static final class Loader implements AutoCloseable {
        final Handler main=new Handler(Looper.getMainLooper());
        final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,15,TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(24));
        final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(4*1024*1024){
            @Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
        };
        // Home, the mini player and Now Playing use different resolutions of the same URL.
        final LruCache<String,Integer> colors=new LruCache<>(16);
        final Set<NativeArtworkView> attached=new HashSet<>();
        boolean running;

        Loader(){worker.allowCoreThreadTimeOut(true);}
        void setRunning(boolean value){
            running=value;
            for(NativeArtworkView view:attached)view.refresh();
        }
        @Override public void close(){
            setRunning(false);
            worker.shutdownNow();
            main.removeCallbacksAndMessages(null);
            attached.clear();
            cache.evictAll();
            colors.evictAll();
        }
    }

    private final Loader loader;
    private final int pixels, cornerRadius;
    private Path softwareClip;
    private String source="";
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean debug;
    private volatile HttpURLConnection active;
    private volatile long generation;
    private Future<?> pending;
    private String loadedKey="",inFlightKey="",failedKey="";
    private long retryAfter;
    private IntConsumer onColor;
    private boolean colorOnly;

    NativeArtworkView(Context context,Loader loader,int pixels){
        this(context,loader,pixels,6);
    }
    NativeArtworkView(Context context,Loader loader,int pixels,int radius){
        super(context);this.loader=loader;this.pixels=pixels;setScaleType(ScaleType.CENTER_CROP);paint.setColor(NativeUi.theme(context).accent);
        cornerRadius=NativeUi.dp(context,radius);
        NativeUi.surface(this,NativeUi.theme(context).card,radius,0);setClipToOutline(true);
        debug=(context.getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0;
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        loader.attached.add(this);
        refresh();
    }
    @Override protected void onDetachedFromWindow(){
        loader.attached.remove(this);
        stopLoading();
        loadedKey="";
        setImageDrawable(null);
        super.onDetachedFromWindow();
    }
    @Override protected void onVisibilityChanged(View changed,int visibility){
        super.onVisibilityChanged(changed,visibility);
        if(loader!=null)refresh();
    }
    void onColor(IntConsumer listener){onColor=listener;}
    void load(String url){load(url,false);}
    void load(String url,boolean colorOnly){
        if(!source.equals(url)){
            source=url;
            stopLoading();
            loadedKey="";
            setImageDrawable(null);
        }
        this.colorOnly=colorOnly&&onColor!=null;
        refresh();
    }
    void reportColor(){
        if(onColor==null||!loader.running)return;
        Integer color=loader.colors.get(source);
        // Hold the previous tint until the new cover has actually loaded or failed.
        if(color==null&&!inFlightKey.isEmpty())return;
        onColor.accept(color==null?CoverColors.FALLBACK:color);
    }
    private void refresh(){
        // Video covers the sleeve, but the visible player can still use its palette.
        if(!loader.running||!isAttachedToWindow()||(!isShown()&&!colorOnly)){stopLoading();return;}
        if(source.isEmpty()){reportColor();return;}
        if(!loadedKey.isEmpty()||!inFlightKey.isEmpty())return;
        // Small row icons already have a thumbnail. Avoid promoting video thumbnails to maxres.
        List<String> candidates=NativeArtworkUrl.candidates(source,pixels<=144?0:pixels);
        String key=candidates.isEmpty()?"":candidates.get(0)+"#"+pixels;
        if(key.isEmpty()){reportColor();return;}
        boolean extract=onColor!=null&&loader.colors.get(source)==null;
        Bitmap cached=loader.cache.get(key);
        if(cached!=null&&!extract){apply(cached,key);return;}
        loadedKey="";setImageDrawable(null);
        if(key.equals(failedKey)&&SystemClock.elapsedRealtime()<retryAfter){reportColor();return;}
        inFlightKey=key;
        long token=generation;
        try{
            pending=loader.worker.submit(()->fetchCover(candidates,key,token,extract));
        }catch(RejectedExecutionException busy){inFlightKey="";reportColor();}
    }
    private void fetchCover(List<String> candidates,String key,long token,boolean extract){
        // Album rows can all request the same cover before the worker starts.
        Bitmap bitmap=loader.cache.get(key);
        if(bitmap==null){
            for(int index=0;index<candidates.size()&&!stale(token);index++){
                try{bitmap=fetch(candidates.get(index),token,index<candidates.size()-1);}
                catch(Exception ignored){ }
                if(bitmap!=null)break;
            }
            if(stale(token)){if(bitmap!=null)bitmap.recycle();return;}
            if(bitmap!=null)loader.cache.put(key,bitmap);
        }
        final Bitmap result=bitmap;
        if(stale(token))return;
        int sampled=extract&&result!=null?CoverColors.extract(result):CoverColors.FALLBACK;
        loader.main.post(()->{
            if(stale(token))return;
            pending=null;inFlightKey="";
            if(result==null){failedKey=key;retryAfter=SystemClock.elapsedRealtime()+30_000;reportColor();return;}
            if(extract&&loader.colors.get(source)==null)loader.colors.put(source,sampled);
            failedKey="";apply(result,key);
        });
    }
    private boolean stale(long token){return token!=generation||Thread.currentThread().isInterrupted();}
    private Bitmap fetch(String url,long token,boolean enhanced) throws Exception {
        URI uri=URI.create(url);String host=uri.getHost()==null?"":uri.getHost().toLowerCase(Locale.ROOT);
        if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getUserInfo()!=null
                ||!(host.endsWith(".ytimg.com")||host.equals("ytimg.com")
                ||host.endsWith(".googleusercontent.com")||host.endsWith(".ggpht.com")))return null;
        HttpURLConnection request=(HttpURLConnection)uri.toURL().openConnection();
        active=request;
        try{
            if(stale(token))return null;
            request.setConnectTimeout(6000);request.setReadTimeout(6000);request.setInstanceFollowRedirects(false);
            if(request.getResponseCode()!=200||request.getContentLengthLong()>MAX_BYTES)return null;
            byte[] encoded;
            try(InputStream input=request.getInputStream();ByteArrayOutputStream output=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int count;
                while((count=input.read(buffer))!=-1){
                    if(stale(token)||output.size()+count>MAX_BYTES)return null;
                    output.write(buffer,0,count);
                }
                encoded=output.toByteArray();
            }
            if(stale(token))return null;
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(encoded,0,encoded.length,bounds);
            int edge=Math.max(bounds.outWidth,bounds.outHeight);
            if(bounds.outWidth<1||bounds.outHeight<1||edge>10000)return null;
            // Missing high-resolution renditions can return a tiny placeholder with HTTP 200.
            if(enhanced&&edge<pixels)return null;
            BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;options.inScaled=false;
            options.inPreferredConfig=Bitmap.Config.ARGB_8888;
            // Match CENTER_CROP before sampling. A 1280x720 thumbnail must retain its 720px
            // center square, rather than becoming a 640x360 image that is enlarged again.
            int square=Math.min(bounds.outWidth,bounds.outHeight);
            while(square/(options.inSampleSize*2)>=pixels)options.inSampleSize*=2;
            Bitmap decoded=null;
            if(bounds.outWidth!=bounds.outHeight){
                BitmapRegionDecoder region=null;
                try{
                    region=BitmapRegionDecoder.newInstance(encoded,0,encoded.length,false);
                    int left=(bounds.outWidth-square)/2,top=(bounds.outHeight-square)/2;
                    decoded=region.decodeRegion(new Rect(left,top,left+square,top+square),options);
                }catch(Exception unsupported){ /* Fall back to a bounded ordinary decode. */ }
                finally{if(region!=null)region.recycle();}
            }
            if(decoded==null){
                while(edge/(options.inSampleSize*2)>=pixels)options.inSampleSize*=2;
                decoded=BitmapFactory.decodeByteArray(encoded,0,encoded.length,options);
                if(decoded!=null&&decoded.getWidth()!=decoded.getHeight()){
                    int size=Math.min(decoded.getWidth(),decoded.getHeight());
                    Bitmap centered=Bitmap.createBitmap(decoded,(decoded.getWidth()-size)/2,
                            (decoded.getHeight()-size)/2,size,size);
                    if(centered!=decoded)decoded.recycle();decoded=centered;
                }
            }
            if(decoded==null)return null;
            if(stale(token)){decoded.recycle();return null;}
            int decodedEdge=Math.max(decoded.getWidth(),decoded.getHeight());
            if(decodedEdge>pixels){
                float scale=pixels/(float)decodedEdge;
                Bitmap bounded=Bitmap.createScaledBitmap(decoded,Math.max(1,Math.round(decoded.getWidth()*scale)),
                        Math.max(1,Math.round(decoded.getHeight()*scale)),true);
                if(bounded!=decoded)decoded.recycle();decoded=bounded;
            }
            if(debug)Log.d("NativeArtwork","source="+bounds.outWidth+"x"+bounds.outHeight
                    +" decoded="+decoded.getWidth()+"x"+decoded.getHeight()+" bytes="+encoded.length);
            return decoded;
        }finally{request.disconnect();if(active==request)active=null;}
    }
    private void apply(Bitmap bitmap,String key){
        loadedKey=key;setImageBitmap(bitmap);
        if(getDrawable() instanceof BitmapDrawable)((BitmapDrawable)getDrawable()).setFilterBitmap(true);
        reportColor();
    }
    void stopLoading(){
        colorOnly=false;
        generation++;inFlightKey="";
        if(pending!=null){pending.cancel(true);pending=null;loader.worker.purge();}
        HttpURLConnection request=active;if(request!=null)request.disconnect();
    }
    private Backdrop backdrop;

    void fadeAsBackdrop(){
        setBackground(null);
        setClipToOutline(false);
        backdrop=new Backdrop();
    }

    /** Crop the cached cover at 38% and feather both axes into the actual page background. */
    private static final class Backdrop {
        private final Paint cover=new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint mask=new Paint();
        private final RectF bounds=new RectF();
        private Shader horizontal,vertical;
        Backdrop(){
            cover.setAlpha(222);
            mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        }
        void size(int width,int height){
            if(width==0||height==0)return;
            horizontal=new LinearGradient(0,0,width*.52f,0,0,0xff000000,Shader.TileMode.CLAMP);
            vertical=new LinearGradient(0,0,0,height,new int[]{0,0xff000000,0xff000000,0},
                    new float[]{.08f,.35f,.64f,.98f},Shader.TileMode.CLAMP);
        }
        void draw(Canvas canvas,Bitmap bitmap,int width,int height){
            float scale=Math.max((float)width/bitmap.getWidth(),(float)height/bitmap.getHeight());
            float w=bitmap.getWidth()*scale,h=bitmap.getHeight()*scale;
            bounds.set(0,0,w,h);
            bounds.offset((width-w)/2,(height-h)*.38f);
            int saved=canvas.saveLayer(0,0,width,height,null);
            canvas.drawBitmap(bitmap,null,bounds,cover);
            mask.setShader(horizontal);
            canvas.drawRect(0,0,width,height,mask);
            mask.setShader(vertical);
            canvas.drawRect(0,0,width,height,mask);
            canvas.restoreToCount(saved);
        }
    }
    @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){
        super.onSizeChanged(width,height,oldWidth,oldHeight);
        if(backdrop!=null)backdrop.size(width,height);
        softwareClip=null;
    }
    @Override protected void onDraw(Canvas canvas){
        if(backdrop!=null){
            if(getDrawable() instanceof BitmapDrawable)
                backdrop.draw(canvas,((BitmapDrawable)getDrawable()).getBitmap(),getWidth(),getHeight());
            return;
        }
        // Android's outline clip only applies to hardware-accelerated canvases.
        if(!canvas.isHardwareAccelerated()&&cornerRadius>0){
            if(softwareClip==null){
                softwareClip=new Path();
                softwareClip.addRoundRect(0,0,getWidth(),getHeight(),cornerRadius,cornerRadius,Path.Direction.CW);
            }
            canvas.save();
            canvas.clipPath(softwareClip);
            super.onDraw(canvas);
            canvas.restore();
        }else super.onDraw(canvas);
        if(getDrawable()==null){
            if(getContext() instanceof NativeTvActivity tv&&tv.coverControls!=null)paint.setColor(tv.coverControls.accent);
            paint.setTextSize(Math.min(getWidth(),getHeight())*.45f);paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("♪",getWidth()/2f,getHeight()/2f-(paint.ascent()+paint.descent())/2,paint);}
    }
}
