package dev.ytmusictv.nativeapp.ui;

import android.animation.AnimatorInflater;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.widget.Button;
import dev.ytmusictv.R;

/** A filled focus target, with subdued actions and borderless transport controls at rest. */
final class QuietButtons {
    enum Kind { ACTION, PRIMARY, PLAIN, OVER_ART }
    private static final int[] DISABLED = {-android.R.attr.state_enabled};
    private static final int[] PRESSED = {android.R.attr.state_pressed};
    private static final int[] FOCUSED = {android.R.attr.state_focused};
    private static final int[] SELECTED = {android.R.attr.state_selected};
    private static final int[] DEFAULT = {};
    private static final int[][] STATES = {DISABLED, PRESSED, FOCUSED, SELECTED, DEFAULT};

    private final TvTheme theme;
    private int accent, tint;
    private ColorStateList secondary, primary;

    QuietButtons(TvTheme theme) {
        this.theme = theme;
        update(theme.accent, theme.tint);
    }

    // Share the two text/icon palettes across every button during an album fade.
    private void update(int color, int surface) {
        if (accent == color && secondary != null) return;
        accent = color;
        tint = surface;
        secondary = colors(theme.ink);
        primary = colors(accent);
    }

    private ColorStateList colors(int normal) {
        return new ColorStateList(STATES, new int[]{theme.inactive, theme.onAccent, theme.onAccent, accent, normal});
    }

    void apply(Button button, Kind kind) {
        var context = button.getContext();
        button.setFocusable(true);
        button.setDefaultFocusHighlightEnabled(false);
        if (button.getStateListAnimator() == null) {
            button.setStateListAnimator(AnimatorInflater.loadStateListAnimator(context, R.animator.quiet_button));
        }
        NativeUi.weight(button, kind == Kind.PRIMARY ? 660 : 590);
        button.setLetterSpacing(-.019f);
        int rest = switch (kind) {
            case PRIMARY -> tint;
            case PLAIN -> 0;
            case OVER_ART -> theme.panel;
            case ACTION -> (theme.ink & 0x00ffffff) | 0x12000000;
        };
        GradientDrawable normal = NativeUi.shape(context, rest, NativeUi.PILL_RADIUS, 0);
        GradientDrawable focused = NativeUi.shape(context, accent, NativeUi.PILL_RADIUS, 0);
        GradientDrawable selected = NativeUi.shape(context, tint, NativeUi.PILL_RADIUS, 0);
        StateListDrawable states = new StateListDrawable();
        states.addState(DISABLED, NativeUi.shape(context, theme.panel, NativeUi.PILL_RADIUS, 0));
        states.addState(FOCUSED, focused);
        states.addState(PRESSED, focused);
        states.addState(SELECTED, selected);
        states.addState(DEFAULT, normal);
        button.setBackground(states);
        button.setTextColor(kind == Kind.PRIMARY ? primary : secondary);
        button.setCompoundDrawableTintList(button.getTextColors());
        if (theme == TvTheme.DYNAMIC) CoverControls.bind(button, palette -> {
            update(palette.accent, palette.tint);
            focused.setColor(accent);
            selected.setColor(tint);
            if (kind == Kind.PRIMARY) normal.setColor(tint);
            if (kind == Kind.OVER_ART) normal.setColor(palette.panel);
            button.setTextColor(kind == Kind.PRIMARY ? primary : secondary);
            // Color swatches opt out of icon tinting.
            if (button.getCompoundDrawableTintList() != null)
                button.setCompoundDrawableTintList(button.getTextColors());
        });
    }
}
