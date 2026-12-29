package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.animation.ValueAnimator;
import android.provider.Settings;
import androidx.recyclerview.widget.LinearSmoothScroller;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import dev.ytmusictv.LyricsRepository;
import dev.ytmusictv.R;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recycled native lines. The activity supplies clock events; there is no hidden polling loop. */
public final class NativeLyricsPanel extends LinearLayout {
    public interface Clock { long position(); long duration(); boolean playing(); void seek(long position); }
    private static final Pattern TIME=Pattern.compile("\\[(\\d{1,3}):([0-5]\\d)(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET=Pattern.compile("(?im)^\\[offset:([+-]?\\d+)\\]");
    private final Handler main=new Handler(Looper.getMainLooper());
    private final TextView status,title;
    private final Button follow,again;
    private RecyclerView list;
    private final Lines adapter=new Lines();
    private final Clock clock;
    private LyricsRepository repository;
    private NativeTrack track;
    private boolean visible,following=true,loading,videoMode;
    private int active=-1,retry,lookupDuration;
    private long generation;
    private String loadedKey="";
    private final List<Line> lines=new ArrayList<>();
    private final Runnable frame=this::advance;
    private LyricHighlight highlight;
    private static final int TRANSITION_MS=560,FOCUS_MS=450;
    private int transitionMs,focusMs,scrollDistance,scrolled;
    private float progress=1f,focusProgress=1f;
    private int accent;
    private final TvTheme theme;
    private final boolean sleek;

    public NativeLyricsPanel(Context context,Clock clock){
        super(context);this.clock=clock;theme=NativeUi.theme(context);accent=theme.accent;setOrientation(VERTICAL);
        sleek=context instanceof NativeTvActivity&&((NativeTvActivity)context).sleek;
        if(!sleek){
            setPadding(dp(12),dp(6),dp(12),0);
            setBackground(NativeUi.shape(context,(theme.bg&0xffffff)|0xe8000000,12,0));
        }
        LinearLayout controls=new LinearLayout(context);
        controls.setGravity(android.view.Gravity.CENTER_VERTICAL);
        title=NativeUi.line(context,"Lyrics",14,theme.ink);NativeUi.heading(title);
        controls.addView(title,new LayoutParams(0,-1,1));
        follow=NativeUi.button(context,"Follow on",()->{
            setFollowing(!following);
            if(following){updateClock();if(active>=0)centerActive(true);}
        });
        NativeUi.chip(follow);controls.addView(follow,new LayoutParams(-2,dp(28)));
        again=NativeUi.button(context,"Retry",()->{retry++;load(true);});
        LayoutParams action=new LayoutParams(-2,dp(NativeUi.ACTION_HEIGHT));action.setMarginStart(dp(8));
        controls.addView(again,action);addView(controls,new LayoutParams(-1,dp(sleek?52:40)));
        list=new RecyclerView(context);list.setLayoutManager(new LinearLayoutManager(context));
        list.setAdapter(adapter);list.setItemAnimator(null);
        list.setPadding(0,dp(4),0,dp(4));
        list.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(visible&&following&&b-t!=ob-ot){finishTransition();centerActive(false);}
        });
        addView(list,new LayoutParams(-1,0,1));
        status=NativeUi.text(context,"Play a track to see lyrics.",12,theme.muted);status.setMaxLines(3);
        addView(status,new LayoutParams(-1,dp(46)));
        if(sleek){
            SleekUi.kicker(title,R.drawable.ic_sleek_lyrics);
            NativeUi.focusable(title,0,theme.tint,9,0);
            title.setOnClickListener(v->{
                if(follow.getVisibility()==VISIBLE)follow.requestFocus();
                else if(again.getVisibility()==VISIBLE)again.requestFocus();
            });
            for(View v:new View[]{title,follow,again})v.setOnFocusChangeListener((item,focused)->{
                if(focused)showOptions();
                else post(this::showOptions);
            });
            list.setPadding(0,dp(7),0,dp(34));
            list.setVerticalFadingEdgeEnabled(true);
            list.setFadingEdgeLength(dp(50));
            status.setGravity(android.view.Gravity.TOP);
        }
        setFollowing(true);
    }
    private void showOptions(){
        if(!sleek||lines.isEmpty())return;
        boolean show=title.hasFocus()||follow.hasFocus()||again.hasFocus();
        follow.setVisibility(show&&lines.get(0).start>=0?VISIBLE:GONE);
        again.setVisibility(show?VISIBLE:GONE);
        status.setVisibility(show?VISIBLE:GONE);
    }
    private int dp(int value){return NativeUi.dp(getContext(),value);}
    void setAccent(int color){
        accent=color;
        if(sleek){
            title.setTextColor(color);
            title.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(color));
        }
        if(highlight==null)return;
        highlight.setAccent(color);
        if(!visible)return;
        RecyclerView.ViewHolder holder=list.findViewHolderForAdapterPosition(active);
        if(holder!=null)holder.itemView.invalidate();
    }
    void setVideoMode(boolean video){
        if(videoMode==video)return;
        finishTransition();
        videoMode=video;
        adapter.notifyItemRangeChanged(0,lines.size(),Boolean.TRUE);
    }
    private void setFollowing(boolean value){
        following=value;
        if(!value)list.stopScroll();
        if(transitionMs>0)finishTransition();
        else styleAttachedLines();
        follow.setText(value?"Follow on":"Follow off");
        follow.setSelected(value);
    }
    public void showTrack(NativeTrack selected,boolean shown){
        boolean opening=shown&&!visible;
        String previous=track==null?"":track.videoId;
        track=selected;visible=shown;
        if(track==null||!previous.equals(track.videoId))lookupDuration=0;
        if(!shown){stop();return;}
        if(track==null){
            loadedKey="";clearLines();
            title.setText("Lyrics");status.setText("Choose a track to see lyrics.");
            follow.setVisibility(GONE);again.setVisibility(GONE);return;
        }
        if(!previous.equals(track.videoId)||!loadedKey.equals(lookupKey()))load(false);
        updateClock();
        if(opening&&following&&active>=0){finishTransition();centerActive(false);}
    }
    public void stop(){visible=false;removeCallbacks(frame);finishTransition();list.stopScroll();generation++;if(loading){loading=false;loadedKey="";}if(repository!=null){repository.close();repository=null;}}
    private void clearLines(){
        removeCallbacks(frame);
        finishTransition();list.stopScroll();
        status.setVisibility(VISIBLE);
        active=-1;highlight=null;lines.clear();adapter.notifyDataSetChanged();
    }
    private String lookupKey(){
        if(track==null)return "";
        long actual=clock.duration();
        int duration=actual>0?(int)Math.round(actual/1000d):lookupDuration>0?lookupDuration:track.durationSeconds;
        if(duration<1||duration>3600)duration=0;
        // Unknown → known is a new recording signature. Ignore tiny container
        // duration corrections rather than repeating network work every tick.
        if(duration>0&&(lookupDuration==0||Math.abs(duration-lookupDuration)>1))lookupDuration=duration;
        return track.videoId+"\n"+track.type+"\n"+track.title+"\n"+track.artist+"\n"+track.album+"\n"+lookupDuration;
    }
    private void load(boolean force){
        if(!visible||track==null)return;
        long request=++generation;String id=track.videoId;loading=true;
        loadedKey=lookupKey();setFollowing(true);clearLines();
        title.setText("Lyrics");follow.setVisibility(GONE);again.setVisibility(GONE);
        status.setText("Looking for lyrics…");
        if(repository==null)repository=new LyricsRepository(main);
        JSONObject metadata=new JSONObject();
        try{
            metadata.put("trackId",id);metadata.put("title",track.title);metadata.put("artist",track.artist);
            metadata.put("album",track.album);metadata.put("duration",lookupDuration);
            metadata.put("recordingType",track.type.name());metadata.put("videoRecording",track.isVideoSource);
            metadata.put("retryNonce",force?retry:0);
        }catch(Exception ignored){}
        repository.request(metadata,payload->{
            if(!visible||request!=generation||track==null||!id.equals(track.videoId))return;
            loading=false;String state=payload.optString("status");
            String synced=payload.optString("syncedLyrics","");
            String plain=payload.optString("plainLyrics","");
            if("synced".equals(state)&&!synced.isEmpty())parseSynced(synced);
            else if(!plain.isEmpty())for(String line:plain.split("\\r?\\n"))if(lines.size()<1000&&!line.trim().isEmpty())lines.add(new Line(-1,line.trim()));
            if(lines.isEmpty())status.setText(payload.optString("message","No lyrics found."));
            else status.setText("synced".equals(state)?"Lyrics by LRCLIB · Synchronized"
                    :payload.optBoolean("timingMatched",true)?"Lyrics by LRCLIB · Untimed":"Lyrics by LRCLIB · Untimed: different recording");
            boolean timed=!lines.isEmpty()&&lines.get(0).start>=0;
            title.setText(timed?"Synced Lyrics":"Lyrics");
            follow.setVisibility(timed?VISIBLE:GONE);again.setVisibility(VISIBLE);
            showOptions();
            adapter.notifyDataSetChanged();updateClock();
        });
    }
    private void parseSynced(String raw){
        long offset=0;Matcher shift=OFFSET.matcher(raw);
        if(shift.find())try{offset=Long.parseLong(shift.group(1));}catch(NumberFormatException ignored){}
        for(String text:raw.split("\\r?\\n")){
            Matcher times=TIME.matcher(text);List<Long> starts=new ArrayList<>(2);int end=0;
            while(times.find()&&starts.size()<12){
                String fraction=times.group(3);long millis=fraction==null?0:Long.parseLong((fraction+"00").substring(0,3));
                starts.add(Long.parseLong(times.group(1))*60_000+Long.parseLong(times.group(2))*1000+millis+offset);end=times.end();
            }
            String words=text.substring(end).trim();
            if(starts.isEmpty())continue;
            for(long start:starts)if(lines.size()<1000)lines.add(new Line(Math.max(0,start),words.isEmpty()?"♪":words));
        }
        lines.sort(Comparator.comparingLong(line->line.start));
    }
    public void updateClock(){
        removeCallbacks(frame);
        advance();
    }
    private void advance(){
        if(!visible||lines.isEmpty()||lines.get(0).start<0)return;
        long at=clock.position();
        int next=active;
        if(next>=0&&at<lines.get(next).start)next=-1;
        while(next+1<lines.size()&&lines.get(next+1).start<=at)next++;
        long boundary=next+1<lines.size()?lines.get(next+1).start:Long.MAX_VALUE;
        if(next!=active){
            int previous=active;active=next;
            highlight=null;
            if(active>=0){
                Line line=lines.get(active);
                long end=boundary==Long.MAX_VALUE?clock.duration():boundary;
                highlight=new LyricHighlight(line.text,end-line.start,theme,sleek);
                highlight.setAccent(accent);
            }
            if(previous>=0)adapter.notifyItemChanged(previous,Boolean.TRUE);
            if(active>=0)adapter.notifyItemChanged(active,Boolean.TRUE);
            beginTransition(previous,at,boundary);
        }
        if(transitionMs>0)advanceTransition(at);
        if(highlight!=null){
            boolean changed=highlight.update(at-lines.get(active).start,ValueAnimator.areAnimatorsEnabled());
            RecyclerView.ViewHolder holder=list.findViewHolderForAdapterPosition(active);
            if(changed&&holder!=null)holder.itemView.invalidate();
            if((transitionMs>0||highlight.animating())&&(holder!=null||following)&&clock.playing()){
                postOnAnimation(frame);
                return;
            }
        }
        // The regular transport tick is 500ms apart. Wake precisely at a nearby cue
        // even after the last word has settled, without animating through silence.
        if(boundary-at<500&&clock.playing())postDelayed(frame,boundary-at);
    }
    // The word highlights and the follow transition share a single playback clock and frame callback.
    private void beginTransition(int previous,long at,long boundary){
        transitionMs=0;
        progress=focusProgress=1f;
        if(following&&active>=0){
            list.stopScroll();
            View row=list.getLayoutManager().findViewByPosition(active);
            if(previous>=0&&active==previous+1&&row!=null&&clock.playing()&&ValueAnimator.areAnimatorsEnabled()){
                long start=lines.get(active).start;
                float scale=Settings.Global.getFloat(getContext().getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f);
                scale=Math.min(5,scale);
                int duration=(int)Math.min(boundary-start,Math.round(TRANSITION_MS*scale));
                if(at-start<duration){
                    transitionMs=duration;
                    focusMs=Math.max(1,Math.min(duration,Math.round(FOCUS_MS*scale)));
                    scrollDistance=Math.max(0,row.getTop()-centerTop(row));
                    scrolled=0;
                    return;
                }
            }
            centerActive(false);
        }
        styleAttachedLines();
    }
    private void advanceTransition(long at){
        long elapsed=clock.playing()&&ValueAnimator.areAnimatorsEnabled()
                ?at-lines.get(active).start:transitionMs;
        float t=Math.min(1f,elapsed/(float)transitionMs);
        progress=smooth(t);
        focusProgress=smooth(Math.min(1f,elapsed/(float)focusMs));
        float shift=smooth(1f-(1f-t)*(float)Math.sqrt(1f-t));
        int target=Math.round(scrollDistance*shift);
        if(scrolled!=target)list.scrollBy(0,target-scrolled);
        scrolled=target;
        if(t>=1f)transitionMs=0;
        styleAttachedLines();
    }
    private static float smooth(float t){return t*t*(3-2*t);}
    private void finishTransition(){
        if(transitionMs==0)return;
        transitionMs=0;
        progress=focusProgress=1f;
        styleAttachedLines();
    }
    private void styleAttachedLines(){
        for(int i=0;i<list.getChildCount();i++){
            LineHolder holder=(LineHolder)list.getChildViewHolder(list.getChildAt(i));
            int position=holder.getBindingAdapterPosition();
            if(position!=RecyclerView.NO_POSITION)adapter.style(holder,position);
        }
    }
    private int centerTop(View row){
        return list.getPaddingTop()+Math.max(0,(list.getHeight()-list.getPaddingTop()-list.getPaddingBottom()-row.getHeight())/2);
    }
    private void centerActive(boolean animate){
        if(active<0||!(list.getLayoutManager() instanceof LinearLayoutManager))return;
        LinearLayoutManager layout=(LinearLayoutManager)list.getLayoutManager();
        float scale=Settings.Global.getFloat(getContext().getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f);
        if(!animate||!ValueAnimator.areAnimatorsEnabled()||scale<=0){
            View row=layout.findViewByPosition(active);
            // Apply measured heights immediately. A pending offset can otherwise land on the
            // next cue change and move the list under the first frame of the transition.
            if(row!=null&&!list.isComputingLayout())list.scrollBy(0,row.getTop()-centerTop(row));
            else layout.scrollToPositionWithOffset(active,Math.max(0,(list.getHeight()-dp(58))/2-list.getPaddingTop()));
            return;
        }
        LinearSmoothScroller scroller=new LinearSmoothScroller(getContext()){
            @Override public int calculateDyToMakeVisible(View view,int preference){
                return centerTop(view)-view.getTop();
            }
            @Override protected int calculateTimeForDeceleration(int distance){return Math.max(1,Math.round(220*Math.min(5,scale)));}
        };
        scroller.setTargetPosition(active);layout.startSmoothScroll(scroller);
    }
    private static final class Line {final long start;final String text;Line(long s,String t){start=s;text=t;}}
    private final class Lines extends RecyclerView.Adapter<LineHolder>{
        @Override public LineHolder onCreateViewHolder(ViewGroup parent,int type){
            TextView text=NativeUi.text(getContext(),"",15,theme.muted);
            if(sleek)text.setPadding(0,dp(12),0,dp(12));
            else text.setPadding(dp(7),dp(7),dp(7),dp(7));
            NativeUi.focusable(text,0,theme.tint,6,0);
            text.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                v.setPivotX(v.getLayoutDirection()==LAYOUT_DIRECTION_RTL?r-l:0);
                v.setPivotY((b-t)/2f);
            });
            text.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
            LineHolder holder=new LineHolder(text);
            text.setOnFocusChangeListener((v,focused)->{
                if(focused)setFollowing(false);
                style(holder,holder.getBindingAdapterPosition());
            });
            text.setOnClickListener(v->{
                int position=holder.getBindingAdapterPosition();
                if(position==RecyclerView.NO_POSITION)return;
                long start=lines.get(position).start;
                if(start>=0){setFollowing(false);clock.seek(start);}
            });
            return holder;
        }
        @Override public void onBindViewHolder(LineHolder holder,int position){
            TextView text=holder.text;
            boolean timed=lines.get(position).start>=0;
            // Keep line breaks and row heights stable, including when a long cue wraps.
            NativeUi.display(text,timed?650:500);
            NativeUi.size(text,size(timed));
            holder.restScale=timed?dp(size(false))/Math.max(1f,text.getTextSize()):1f;
            if(timed){
                SpannableString content=new SpannableString(position==active&&highlight!=null
                        ?highlight.text:lines.get(position).text);
                // Apply focus after word colours so they come into focus with the whole line.
                content.setSpan(holder.focus,0,content.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setText(content);
            }else text.setText(lines.get(position).text);
            style(holder,position);
        }
        @Override public void onViewAttachedToWindow(LineHolder holder){
            // RecyclerView can reattach a cached row without binding it after manual browsing.
            style(holder,holder.getBindingAdapterPosition());
        }
        private int size(boolean selected){
            if(!sleek&&videoMode)return selected?15:14;
            if(!NativeUi.large(getContext()))return selected?22:19;
            return sleek?(selected?33:26):(selected?29:23);
        }
        private void style(LineHolder holder,int position){
            if(position<0||position>=lines.size())return;
            TextView text=holder.text;
            int delta=position-active;
            float emphasis=0;
            if(delta==0)emphasis=progress;
            else if(delta==-1)emphasis=1f-progress;
            float scale=holder.restScale+(1f-holder.restScale)*emphasis;
            text.setScaleX(scale);text.setScaleY(scale);
            float clarity=1f;
            boolean autoFollow=following&&active>=0&&!text.hasFocus();
            if(autoFollow)clarity=delta==0?focusProgress:delta==-1?1f-focusProgress:0f;
            holder.focus.setClarity(text,clarity);
            int color=autoFollow||delta==0||text.hasFocus()?theme.ink:theme.muted;
            if(autoFollow&&delta==-1)color=TvTheme.blend(theme.ink,accent,emphasis);
            if(text.getCurrentTextColor()!=color)text.setTextColor(color);
        }
        @Override public int getItemCount(){return lines.size();}
    }
    private static final class LineHolder extends RecyclerView.ViewHolder{
        final LineFocus focus=new LineFocus();
        float restScale=1f;
        final TextView text;LineHolder(TextView text){super(text);this.text=text;}
    }
    /** A centred text shadow gives us soft glyphs on Android 8–11 without a bitmap per line. */
    private static final class LineFocus extends CharacterStyle {
        private float clarity=1f;
        void setClarity(TextView text,float value){
            if(clarity==value)return;
            clarity=value;
            text.setAlpha(.3f+.7f*value);
            text.invalidate();
        }
        @Override public void updateDrawState(TextPaint paint){
            if(clarity>=1f)return;
            // Keep the shadow independent of the foreground alpha as the text sharpens.
            float radius=paint.getTextSize()*.04f*(1f-clarity);
            paint.setShadowLayer(radius,0,0,(paint.getColor()&0xffffff)|0xfe000000);
            paint.setAlpha(1);
        }
    }
}
