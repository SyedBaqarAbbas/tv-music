package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/** Presentation helpers for the 960 x 540 layout in dev/color-study. */
final class SleekUi {
    private SleekUi() {}

    static Button tab(Context c, String label, boolean shelf, Runnable action) {
        TvTheme theme = NativeUi.theme(c);
        boolean quiet = NativeUi.quiet(c) != null;
        Button b = NativeUi.button(c, label, action);
        NativeUi.size(b, shelf ? 16 : 15);
        NativeUi.weight(b, quiet ? 590 : 550);
        b.setLetterSpacing(shelf ? -.018f : 0);
        b.setPadding(NativeUi.dp(c, 9), 0, NativeUi.dp(c, 9), 0);
        b.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused},
                {android.R.attr.state_selected}, {}}, new int[]{quiet ? theme.onAccent : theme.ink, theme.ink, theme.muted}));
        GradientDrawable line = NativeUi.shape(c, theme.accent, 2, 0);
        int width = Math.round(b.getPaint().measureText(label) * (shelf ? 1 : .6f));
        line.setSize(width, NativeUi.dp(c, 3));
        LayerDrawable underline = new LayerDrawable(new Drawable[]{line});
        underline.setLayerGravity(0, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        StateListDrawable states = new StateListDrawable();
        GradientDrawable focus = quiet ? NativeUi.shape(c, theme.accent, NativeUi.PILL_RADIUS, 0)
                : NativeUi.shape(c, theme.tint, 9, theme.accent);
        states.addState(new int[]{android.R.attr.state_focused}, focus);
        states.addState(new int[]{android.R.attr.state_selected}, underline);
        states.addState(new int[]{}, NativeUi.shape(c, 0, 0, 0));
        b.setBackground(states);
        if (theme == TvTheme.DYNAMIC) CoverControls.bind(b, palette -> {
            ((GradientDrawable) underline.getDrawable(0)).setColor(palette.accent);
            focus.setColor(quiet ? palette.accent : palette.tint);
            if (!quiet) focus.setStroke(NativeUi.dp(c, 2.5f), palette.accent);
        });
        return b;
    }

    static Button icon(Context c, int icon, String name, Runnable action) {
        Button b = NativeUi.button(c, "", action);
        NativeUi.glyph(b, icon, name, NativeUi.ICON_SIZE, false);
        return b;
    }

    static void kicker(TextView view, int icon) {
        NativeUi.weight(view, 690);
        view.setLetterSpacing(.16f);
        view.setAllCaps(true);
        view.setTextColor(NativeUi.theme(view.getContext()).accent);
        NativeUi.size(view, 12);
        NativeUi.icon(view, icon, 19, 10);
    }

    static void title(TextView view) {
        TvTheme.Face face = ((NativeTvActivity) view.getContext()).face;
        NativeUi.display(view, face == TvTheme.Face.FRAUNCES ? 590 : 670);
        view.setLetterSpacing(face == TvTheme.Face.FRAUNCES ? -.025f : -.04f);
    }

    static void utility(Button b, int icon) {
        Context c = b.getContext();
        TvTheme theme = NativeUi.theme(c);
        NativeUi.size(b, 14);
        b.setPadding(NativeUi.dp(c, 9), 0, NativeUi.dp(c, 9), 0);
        b.setTextColor(theme.muted);
        b.setCompoundDrawableTintList(b.getTextColors());
        NativeUi.icon(b, icon, 18, 8);
        NativeUi.focusable(b, 0, theme.tint, NativeUi.ACTION_RADIUS, 0);
    }

    /** Static grooved record. No animation or extra artwork decode while the player is open. */
    static final class Vinyl extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final SweepGradient sheen = new SweepGradient(0, 0, new int[]{
                0xff090910, 0xff23232c, 0xff777680, 0xff393943, 0xff15151b, 0xff09090e,
                0xff23232a, 0xff626069, 0xff19191c, 0xff07070b, 0xff090910},
                new float[]{0, 15/360f, 33/360f, 43/360f, 58/360f, 75/360f, 91/360f,
                        115/360f, 136/360f, 159/360f, 1});

        Vinyl(Context context) { super(context); }

        @Override protected void onDraw(Canvas canvas) {
            int saved = canvas.save();
            canvas.translate(getWidth() / 2f, getHeight() / 2f);
            canvas.scale(getWidth() / 324f, getHeight() / 324f);
            canvas.rotate(-74);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xff0e0e13);
            canvas.drawCircle(0, 0, 162, paint);
            paint.setShader(sheen);
            canvas.drawCircle(0, 0, 159, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1);
            paint.setColor(0x66000000);
            for (float r = 158; r > 90; r -= 2.6f) canvas.drawCircle(0, 0, r, paint);
            paint.setColor(0x33ffffff);
            canvas.drawCircle(0, 0, 161, paint);
            canvas.restoreToCount(saved);
        }
    }
}
