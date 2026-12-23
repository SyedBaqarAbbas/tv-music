package dev.ytmusictv.nativeapp.ui;

import android.content.res.ColorStateList;
import android.view.View;
import android.widget.Button;
import dev.ytmusictv.R;
import java.util.HashSet;
import java.util.Set;

/** Only attached controls receive animation frames. Recycled views pick up the current palette on attach. */
final class CoverControls implements View.OnAttachStateChangeListener {
    interface Tint { void apply(CoverControls palette); }
    private final Set<View> attached = new HashSet<>();
    int accent, tint, panel, card;
    ColorStateList highlight, selected, navigation;

    CoverControls() {
        update(CoverColors.FALLBACK);
    }

    int surface(int original) {
        TvTheme base = TvTheme.DYNAMIC;
        if (original == base.tint) return tint;
        if (original == base.accent) return accent;
        if (original == base.card) return card;
        if (original == base.panel) return panel;
        return original;
    }

    static void bind(View view, Tint tint) {
        if (!(view.getContext() instanceof NativeTvActivity)) return;
        CoverControls colors = ((NativeTvActivity) view.getContext()).coverControls;
        if (colors == null) return;
        // A button can be restyled after creation. Replace the binding without duplicating listeners.
        if (view.getTag(R.id.cover_tint) == null) {
            view.addOnAttachStateChangeListener(colors);
            if (view.isAttachedToWindow()) colors.attached.add(view);
        }
        view.setTag(R.id.cover_tint, tint);
        tint.apply(colors);
    }

    static void selectable(Button button, boolean sidebar) {
        if (NativeUi.quiet(button.getContext()) != null) return; // Quiet binds all button states together.
        Tint background = (Tint) button.getTag(R.id.cover_tint);
        if (background == null) return;
        bind(button, colors -> {
            background.apply(colors);
            ColorStateList text = sidebar ? colors.navigation : colors.selected;
            button.setTextColor(text);
            button.setCompoundDrawableTintList(text);
        });
    }

    void update(int color) {
        if (accent == color) return;
        TvTheme base = TvTheme.DYNAMIC;
        accent = color;
        panel = TvTheme.blend(base.bg, color, .075f);
        card = TvTheme.blend(base.bg, color, .135f);
        tint = TvTheme.blend(base.bg, color, .21f);
        highlight = ColorStateList.valueOf(color);
        selected = NativeUi.secondaryText(base, color);
        navigation = NativeUi.navigationText(base, color);
        for (View view : attached) apply(view);
    }

    private void apply(View view) {
        ((Tint) view.getTag(R.id.cover_tint)).apply(this);
    }

    @Override public void onViewAttachedToWindow(View view) {
        attached.add(view);
        apply(view);
    }

    @Override public void onViewDetachedFromWindow(View view) {
        attached.remove(view);
    }
}
