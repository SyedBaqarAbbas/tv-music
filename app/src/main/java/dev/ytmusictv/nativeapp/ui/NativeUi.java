package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import dev.ytmusictv.R;

/** Shared Android equivalents of the Music for TV screen, panel, pill and remote focus styles. */
final class NativeUi {
    static final int ACTION_HEIGHT=34, ACTION_RADIUS=10;
    static final int ICON_SIZE=36, ICON_RADIUS=9;
    // Android caps the radius at half the shorter edge, including the 68-unit Play button.
    static final int PILL_RADIUS=40;
    static TvTheme theme(Context c){
        return c instanceof NativeTvActivity ? ((NativeTvActivity)c).theme : TvTheme.JADE;
    }
    static boolean large(Context c){
        return !(c instanceof NativeTvActivity) || ((NativeTvActivity)c).largeType;
    }
    static QuietButtons quiet(Context c){
        return c instanceof NativeTvActivity tv ? tv.quietButtons : null;
    }
    private static final int[] FOCUSED={android.R.attr.state_focused}, SELECTED={android.R.attr.state_selected},
            PRESSED={android.R.attr.state_pressed}, DISABLED={-android.R.attr.state_enabled}, DEFAULT={};
    private NativeUi() {}

    // Keep the 960 x 540 TV composition at different output resolutions and densities.
    static int dp(Context c,float units){
        android.util.DisplayMetrics display=c.getResources().getDisplayMetrics();
        return Math.round(units*Math.min(display.widthPixels/960f,display.heightPixels/540f));
    }
    static GradientDrawable shape(Context c,int color,int radius,int border){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c,radius));
        if(border!=0)d.setStroke(Math.max(1,dp(c,border==theme(c).accent?2.5f:1)),border);
        return d;
    }
    static void surface(View view,int color,int radius,int border){
        GradientDrawable shape=shape(view.getContext(),color,radius,border);
        view.setBackground(shape);
        if(theme(view.getContext())==TvTheme.DYNAMIC)
            CoverControls.bind(view,palette->shape.setColor(palette.surface(color)));
    }
    static void focusable(View v,int color,int selected,int radius,int border){
        QuietButtons quiet=quiet(v.getContext());
        if(quiet!=null && v instanceof Button b){
            quiet.apply(b,QuietButtons.Kind.PLAIN);
            return;
        }
        ring(v,color,selected,radius,border);
    }
    private static void ring(View v,int color,int selected,int radius,int border){
        Context c=v.getContext();
        TvTheme theme=theme(c);
        v.setFocusable(true);
        v.setDefaultFocusHighlightEnabled(false);
        StateListDrawable states=new StateListDrawable();
        GradientDrawable normal=shape(c,color,radius,border);
        GradientDrawable focus=shape(c,selected,radius,theme.accent);
        GradientDrawable active=shape(c,selected,radius,border);
        int stroke=dp(c,2.5f);
        if(color==theme.accent){
            states.addState(DISABLED,shape(c,theme.card,radius,theme.line));
            LayerDrawable ring=new LayerDrawable(new Drawable[]{shape(c,theme.bg,radius,theme.accent),
                    shape(c,theme.accent,radius,0)});
            int gap=dp(c,c instanceof NativeTvActivity&&((NativeTvActivity)c).sleek?7:5);
            ring.setLayerInset(1,gap,gap,gap,gap);
            states.addState(FOCUSED,ring);
            if(theme==TvTheme.DYNAMIC){
                // LayerDrawable may clone its children when added to a state list.
                GradientDrawable rim=(GradientDrawable)ring.getDrawable(0);
                GradientDrawable center=(GradientDrawable)ring.getDrawable(1);
                CoverControls.bind(v,palette->{
                    rim.setStroke(stroke,palette.accent);
                    center.setColor(palette.accent);
                    normal.setColor(palette.accent);
                    focus.setColor(palette.accent);
                    focus.setStroke(stroke,palette.accent);
                    active.setColor(palette.accent);
                });
            }
        }else{
            states.addState(FOCUSED,focus);
            if(theme==TvTheme.DYNAMIC)CoverControls.bind(v,palette->{
                int fill=palette.surface(selected);
                focus.setStroke(stroke,palette.accent);
                focus.setColor(fill);
                active.setColor(fill);
                if(color!=0)normal.setColor(palette.surface(color));
            });
        }
        states.addState(PRESSED,focus);
        states.addState(SELECTED,active);
        states.addState(DEFAULT,normal);
        v.setBackground(states);
    }
    static void size(TextView view,int units){
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(view.getContext(),units));
    }
    static void weight(TextView v,int weight){
        weight(v,R.font.inter,weight);
    }
    // The bundled variable fonts start at different weights. Some TV builds synthesize
    // bold from that starting face unless the variable axis is explicitly set.
    private static final SparseArray<SparseArray<Typeface>> fonts=new SparseArray<>();
    static void weight(TextView v,int resource,int weight){
        SparseArray<Typeface> weights=fonts.get(resource);
        if(weights==null){weights=new SparseArray<>();fonts.put(resource,weights);}
        Typeface font=weights.get(weight);
        if(font==null){
            Paint paint=new Paint();
            paint.setTypeface(v.getResources().getFont(resource));
            paint.setFontVariationSettings("'wght' "+weight);
            font=paint.getTypeface();
            weights.put(weight,font);
        }
        v.setTypeface(font);
    }
    static void display(TextView v,int weight){
        Context c=v.getContext();
        TvTheme.Face face=c instanceof NativeTvActivity?((NativeTvActivity)c).face:TvTheme.Face.SPACE;
        weight(v,face.resource,weight);
        v.setLetterSpacing(face==TvTheme.Face.FRAUNCES?-.015f:-.035f);
    }
    static void heading(TextView v){display(v,650);}
    static void primary(Button b){
        QuietButtons quiet=quiet(b.getContext());
        if(quiet!=null){quiet.apply(b,QuietButtons.Kind.PRIMARY);return;}
        TvTheme t=theme(b.getContext());
        b.setTextColor(new ColorStateList(new int[][]{DISABLED,DEFAULT},new int[]{t.muted,t.onAccent}));
        b.setCompoundDrawableTintList(b.getTextColors());
        weight(b,650);
        focusable(b,t.accent,t.accent,PILL_RADIUS,0);
    }
    static void secondary(Button b){
        secondary(b,quiet(b.getContext()));
    }
    static void secondary(Button b,QuietButtons quiet){
        if(quiet!=null){quiet.apply(b,QuietButtons.Kind.ACTION);return;}
        TvTheme t=theme(b.getContext());
        b.setTextColor(secondaryText(t,t.accent));
        b.setCompoundDrawableTintList(b.getTextColors());
        weight(b,500);
        ring(b,t.card,t.tint,ACTION_RADIUS,t.border);
    }
    static ColorStateList secondaryText(TvTheme t,int accent){
        return new ColorStateList(new int[][]{DISABLED,SELECTED,DEFAULT},new int[]{t.inactive,accent,t.ink});
    }
    static ColorStateList navigationText(TvTheme t,int accent){
        return new ColorStateList(new int[][]{FOCUSED,SELECTED,DEFAULT},new int[]{t.ink,accent,t.muted});
    }
    static TextView text(Context c,String value,int units,int color){
        TextView v=new TextView(c);
        v.setText(value);size(v,units);v.setTextColor(color);
        v.setIncludeFontPadding(false);v.setGravity(Gravity.CENTER_VERTICAL);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    static TextView line(Context c,String value,int units,int color){
        TextView v=text(c,value,units,color);v.setMaxLines(1);return v;
    }
    static Button button(Context c,String label,Runnable action){
        return button(c,label,action,quiet(c));
    }
    static Button button(Context c,String label,Runnable action,QuietButtons quiet){
        Button b=new Button(c);
        b.setId(View.generateViewId());b.setText(label);b.setAllCaps(false);
        b.setLetterSpacing(0);size(b,quiet==null?12:13);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
        b.setMaxLines(1);b.setEllipsize(TextUtils.TruncateAt.END);b.setIncludeFontPadding(false);
        b.setStateListAnimator(null);b.setPadding(dp(c,14),0,dp(c,14),0);
        secondary(b,quiet);
        b.setOnClickListener(v->action.run());
        return b;
    }
    static void chip(Button b){
        Context c=b.getContext();
        if(quiet(c)!=null){b.setPadding(dp(c,12),0,dp(c,12),0);return;}
        size(b,11);b.setPadding(dp(c,10),0,dp(c,10),0);
        TvTheme t=theme(c);
        focusable(b,t.panel,t.tint,PILL_RADIUS,t.line);
    }
    static void icon(TextView v,int id,int units,int gap){
        Context c=v.getContext();
        Drawable drawable=c.getDrawable(id).mutate();
        drawable.setBounds(0,0,dp(c,units),dp(c,units));
        setStartIcon(v,drawable);
        v.setCompoundDrawablePadding(dp(c,gap));
        if(v.getCompoundDrawableTintList()==null)v.setCompoundDrawableTintList(v.getTextColors());
    }
    static Drawable startIcon(TextView v){
        Drawable[] icons=v.getCompoundDrawables();
        return icons[0]!=null?icons[0]:icons[2];
    }
    static void setStartIcon(TextView v,Drawable drawable){
        // The rail and retained pages can be bound before Android resolves their direction.
        boolean rtl=v.getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        v.setCompoundDrawables(rtl?null:drawable,null,rtl?drawable:null,null);
    }
    static void replaceIcon(Button b,int resource){
        Drawable previous=startIcon(b);
        Drawable next=b.getContext().getDrawable(resource).mutate();
        next.setBounds(previous.getBounds());
        setStartIcon(b,next);
    }
    static void iconButton(Button b,boolean filled){
        TvTheme t=theme(b.getContext());
        b.setPadding(0,0,0,0);
        QuietButtons quiet=quiet(b.getContext());
        if(quiet!=null){quiet.apply(b,filled?QuietButtons.Kind.ACTION:QuietButtons.Kind.PLAIN);return;}
        focusable(b,filled?t.card:0,filled?t.tint:t.card,ICON_RADIUS,filled?t.border:0);
    }
    static void glyph(Button b,int id,String label,int width,boolean circle){
        Context c=b.getContext();
        b.setText("");b.setContentDescription(label);
        int edge=circle?16:18;
        icon(b,id,edge,0);
        int inset=(dp(c,width)-dp(c,edge))/2;
        if(circle)primary(b);
        else iconButton(b,false);
        b.setPadding(inset,0,inset,0);
    }
    static void playing(Button b,boolean running){
        String label=running?"Pause":"Play";
        if(label.contentEquals(b.getContentDescription()))return;
        b.setContentDescription(label);
        replaceIcon(b,running?R.drawable.ic_pause:R.drawable.ic_play);
    }
    static String time(long ms){
        long seconds=Math.max(0,ms)/1000;
        return String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }
}
