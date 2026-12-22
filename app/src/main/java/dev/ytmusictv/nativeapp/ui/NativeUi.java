package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import dev.ytmusictv.R;

/** Shared Android equivalents of the Music for TV screen, panel, pill and remote focus styles. */
final class NativeUi {
    static final int BG=0xff080709, PANEL=0xff101012, CARD=0xff202020, CHIP=0xff171717,
            LINE=0xff222222, BORDER=0xff444444, INK=0xffeeeeee, SCREEN=0xffdddddd,
            MUTED=0xff999999, INACTIVE=0xff777777, BLUE=0xff1c69e9, TINT=0x47124bcc;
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
        if(border!=0)d.setStroke(Math.max(1,dp(c,border==BLUE?3:1)),border);
        return d;
    }
    static StateListDrawable states(Context c,int color,int selected,int radius,int border){
        StateListDrawable d=new StateListDrawable();
        d.addState(FOCUSED,shape(c,selected,radius,BLUE));
        d.addState(PRESSED,shape(c,TINT,radius,BLUE));
        d.addState(SELECTED,shape(c,selected,radius,border));
        d.addState(DEFAULT,shape(c,color,radius,border));
        return d;
    }
    static void focusable(View v,int color,int selected,int radius,int border){
        v.setFocusable(true);
        v.setDefaultFocusHighlightEnabled(false);
        v.setBackground(states(v.getContext(),color,selected,radius,border));
    }
    static void size(TextView view,int units){
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(view.getContext(),units));
    }
    static void weight(TextView v,int weight){
        Typeface font=v.getResources().getFont(R.font.inter);
        if(Build.VERSION.SDK_INT>=28)v.setTypeface(Typeface.create(font,weight,false));
        else{v.setTypeface(font);v.setFontVariationSettings("'wght' "+weight);}
    }
    static void heading(TextView v){weight(v,600);v.setLetterSpacing(-.018f);}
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
        Button b=new Button(c);
        b.setId(View.generateViewId());b.setText(label);b.setAllCaps(false);
        b.setLetterSpacing(0);size(b,12);weight(b,500);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
        b.setMaxLines(1);b.setEllipsize(TextUtils.TruncateAt.END);b.setIncludeFontPadding(false);
        b.setStateListAnimator(null);b.setPadding(dp(c,14),0,dp(c,14),0);
        b.setTextColor(new ColorStateList(new int[][]{DISABLED,DEFAULT},new int[]{INACTIVE,INK}));
        focusable(b,CARD,CARD,10,BORDER);
        b.setOnClickListener(v->action.run());
        return b;
    }
    static void chip(Button b){
        Context c=b.getContext();
        size(b,11);b.setPadding(dp(c,10),0,dp(c,10),0);
        focusable(b,CHIP,0xff333333,32,LINE);
    }
    static void icon(TextView v,int id,int units,int gap){
        Context c=v.getContext();
        Drawable drawable=c.getDrawable(id).mutate();
        drawable.setBounds(0,0,dp(c,units),dp(c,units));
        // The rail and retained pages can be bound before Android resolves their direction.
        boolean rtl=c.getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        v.setCompoundDrawables(rtl?null:drawable,null,rtl?drawable:null,null);
        v.setCompoundDrawablePadding(dp(c,gap));
    }
    static void glyph(Button b,int id,String label,int width,boolean circle){
        Context c=b.getContext();
        b.setText("");b.setContentDescription(label);
        int edge=circle?16:18;
        icon(b,id,edge,0);
        int inset=(dp(c,width)-dp(c,edge))/2;
        b.setPadding(inset,0,inset,0);
        if(circle)b.setCompoundDrawableTintList(ColorStateList.valueOf(Color.BLACK));
        focusable(b,circle?Color.WHITE:0,circle?Color.WHITE:CARD,circle?32:6,0);
    }
    static void playing(Button b,boolean running){
        String label=running?"Pause":"Play";
        if(label.contentEquals(b.getContentDescription()))return;
        b.setContentDescription(label);
        icon(b,running?R.drawable.ic_pause:R.drawable.ic_play,16,0);
    }
    static String time(long ms){
        long seconds=Math.max(0,ms)/1000;
        return String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }
}
