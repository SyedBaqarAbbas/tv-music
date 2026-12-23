package dev.ytmusictv.nativeapp.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import dev.ytmusictv.R;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Drafts stay inside the dialog. Unapplied colors stay in the preview, keeping controls readable. */
final class AppearanceDialog extends Dialog {
    private static final String[] ROLES = {"Accent", "Background", "Glow", "Text", "Secondary text"};
    private final TvTheme ui;
    private final Context context;
    private final ThemeStore store;
    private final Runnable applied;
    private final Button[] fields = new Button[ROLES.length];
    private final TextView[] codes = new TextView[ROLES.length];
    private TvTheme selected;
    private TvTheme.Face face;
    private boolean large, sleek, quiet;
    private int[] colors;
    private int role;
    private Button theme, layout, font, size, defaultStyle, quietStyle, delete, apply, save;
    private GradientDrawable themeDot;
    private LinearLayout sample, editor, dynamic;
    private CoverBackdrop preview;
    private View cover, label;
    private TextView title, credit, caption, hint, contrast, level, layoutHint;
    private ColorWheel wheel;
    private SeekBar brightness;
    private Dialog popup;

    AppearanceDialog(Context owner, ThemeStore store, Runnable applied) {
        super(owner, R.style.AppTheme);
        context = owner instanceof NativeTvActivity ? owner : getContext();
        ui = NativeUi.theme(context);
        this.store = store;
        this.applied = applied;
        face = store.face();
        large = store.large();
        sleek = store.sleek();
        quiet = store.quietButtons();
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        LinearLayout page = column();
        page.setPadding(dp(38), dp(22), dp(38), dp(18));
        if (ui == TvTheme.DYNAMIC) {
            GradientDrawable background = new GradientDrawable();
            background.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            page.setBackground(background);
            CoverControls.bind(page, palette -> background.setColors(new int[]{palette.tint, ui.bg}));
        } else page.setBackgroundColor(ui.bg);
        TextView heading = text("Appearance", 28, ui.ink);
        NativeUi.heading(heading);
        page.addView(heading, box(-1, 44));
        LinearLayout body = row();
        page.addView(body, box(-1, 386));
        body.addView(preferences(), box(344, -1));
        body.addView(new View(context), box(40, -1));
        editor = editor();
        body.addView(editor, box(500, -1));
        dynamic = albumPreview();
        body.addView(dynamic, box(500, -1));
        LinearLayout actions = row();
        page.addView(actions, box(-1, 62));
        delete = button("Delete theme", this::confirmDelete);
        actions.addView(delete, box(-2, 40));
        actions.addView(new View(context), fill(1));
        actions.addView(button("Cancel", this::dismiss), box(100, 40));
        save = button("Save as new…", this::saveCopy);
        apply = button("Apply", this::applySelection);
        NativeUi.primary(apply);
        actions.addView(save, spaced(148, 40, 12));
        actions.addView(apply, spaced(142, 40, 12));
        setContentView(page);
        select(store.active());
        theme.requestFocus();
    }

    private LinearLayout preferences() {
        LinearLayout left = column();
        left.addView(text("Live preview", 14, ui.muted), box(-1, 30));
        sample = row();
        sample.setPadding(dp(18), 0, dp(10), 0);
        FrameLayout sleeve = new FrameLayout(context);
        cover = new View(context);
        sleeve.addView(cover);
        View disc = new View(context);
        disc.setBackground(NativeUi.shape(context, 0xe0060d13, 50, 0));
        sleeve.addView(disc, new FrameLayout.LayoutParams(dp(82), dp(82), Gravity.CENTER));
        label = new View(context);
        sleeve.addView(label, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
        View spindle = new View(context);
        spindle.setBackground(NativeUi.shape(context, ui.bg, 4, 0));
        sleeve.addView(spindle, new FrameLayout.LayoutParams(dp(6), dp(6), Gravity.CENTER));
        sample.addView(sleeve, box(104, 104));
        LinearLayout info = column();
        info.setGravity(Gravity.CENTER_VERTICAL);
        caption = text("NOW PLAYING", 10, ui.accent);
        caption.setLetterSpacing(.1f);
        NativeUi.icon(caption, R.drawable.ic_equalizer, 13, 6);
        title = text("Afterglow", 32, ui.ink);
        credit = text("Northline  •  Night Drives", 13, ui.muted);
        info.addView(caption, box(-1, 20));
        info.addView(title, box(-1, 48));
        info.addView(credit, box(-1, 24));
        sample.addView(info, spaced(-1, -1, 16));
        left.addView(sample, box(-1, 120));
        LinearLayout labels = row();
        labels.addView(text("Theme", 13, ui.muted), box(212, 32));
        labels.addView(text("Layout", 13, ui.muted), spaced(120, 32, 12));
        left.addView(labels);
        LinearLayout style = row();
        theme = selector(this::chooseTheme);
        themeDot = swatch(theme, ui.accent);
        CoverControls.bind(style, palette -> {
            if (selected == TvTheme.DYNAMIC) themeDot.setColor(palette.accent);
        });
        layout = selector(this::chooseLayout);
        style.addView(theme, box(212, 40));
        style.addView(layout, spaced(120, 40, 12));
        left.addView(style);
        LinearLayout headings = row();
        headings.addView(text("Display font", 13, ui.muted), box(212, 32));
        headings.addView(text("Text size", 13, ui.muted), spaced(120, 32, 12));
        left.addView(headings);
        LinearLayout type = row();
        font = selector(this::chooseFont);
        size = selector(() -> { large = !large; refresh(); });
        type.addView(font, box(212, 40));
        type.addView(size, spaced(120, 40, 12));
        left.addView(type);
        // Each choice demonstrates its own focus treatment before the viewer applies it.
        LinearLayout styles = row();
        styles.addView(text("Button style", 13, ui.muted), box(100, 40));
        defaultStyle = NativeUi.button(context, "Default", () -> selectStyle(false), null);
        quietStyle = NativeUi.button(context, "Quiet", () -> selectStyle(true), new QuietButtons(ui));
        styles.addView(defaultStyle, box(112, 40));
        styles.addView(quietStyle, spaced(120, 40, 12));
        left.addView(styles, box(-1, 56));
        font.setNextFocusDownId(defaultStyle.getId());
        size.setNextFocusDownId(quietStyle.getId());
        layoutHint = text("", 11, ui.muted);
        left.addView(layoutHint, box(-1, 32));
        selectStyle(quiet);
        return left;
    }

    private void selectStyle(boolean enabled) {
        quiet = enabled;
        defaultStyle.setSelected(!quiet);
        quietStyle.setSelected(quiet);
        NativeUi.icon(quiet ? quietStyle : defaultStyle, R.drawable.ic_style_check, 15, 6);
        NativeUi.setStartIcon(quiet ? defaultStyle : quietStyle, null);
    }

    private LinearLayout albumPreview() {
        LinearLayout right = column();
        TextView heading = text("Colors from album art", 18, ui.ink);
        NativeUi.heading(heading);
        right.addView(heading, box(-1, 40));
        right.addView(text("The current cover colors every page and its controls.", 15, ui.ink), box(-1, 36));
        right.addView(text("Missing or monochrome artwork uses soft blue.", 13, ui.muted), box(-1, 30));
        right.addView(text("Preview a color change", 14, ui.muted), box(-1, 58));
        int[] colors = {0xffdc1934, 0xff3348e0, 0xffe7a12d};
        String[] labels = {"Crimson", "Indigo", "Amber"};
        for (int i = 0; i < colors.length; i++) {
            int color = colors[i];
            Button example = selector(() -> preview.transitionTo(color));
            example.setText(labels[i]);
            swatch(example, color);
            LinearLayout.LayoutParams bounds = box(-1, 48);
            bounds.bottomMargin = dp(8);
            right.addView(example, bounds);
        }
        return right;
    }

    private LinearLayout editor() {
        LinearLayout right = column();
        LinearLayout head = row();
        TextView heading = text("Custom colors", 18, ui.ink);
        NativeUi.heading(heading);
        head.addView(heading, fill(40));
        Button reset = button("Reset colors", () -> select(selected));
        head.addView(reset, box(-2, NativeUi.ACTION_HEIGHT));
        right.addView(head, box(-1, 40));
        LinearLayout body = row();
        LinearLayout roles = column();
        for (int i = 0; i < ROLES.length; i++) {
            int index = i;
            FrameLayout field = new FrameLayout(context);
            Button b = fields[i] = button(ROLES[i], () -> editHex(index));
            // The hex value is a sibling over the button. Keep it above the focus fill.
            b.setStateListAnimator(null);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setOnFocusChangeListener((v, focused) -> {
                if (focused) setRole(index);
                codes[index].setTextColor(focused && NativeUi.quiet(context) != null ? ui.onAccent : ui.muted);
            });
            field.addView(b);
            TextView code = codes[i] = text("", 12, ui.muted);
            code.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            code.setPadding(0, 0, dp(14), 0);
            field.addView(code);
            LinearLayout.LayoutParams bounds = box(-1, 43);
            bounds.bottomMargin = dp(8);
            roles.addView(field, bounds);
        }
        roles.addView(text("OK to enter a hex code", 12, ui.muted), box(-1, 22));
        body.addView(roles, box(248, -2));
        LinearLayout picker = column();
        picker.setGravity(Gravity.CENTER_HORIZONTAL);
        wheel = new ColorWheel(context, this::changeColor, this::instructions);
        for (Button field : fields) field.setNextFocusRightId(wheel.getId());
        picker.addView(wheel, box(214, 214));
        level = text("", 12, ui.muted);
        level.setGravity(Gravity.CENTER);
        picker.addView(level, box(-1, 24));
        brightness = new SeekBar(context);
        brightness.setContentDescription("Brightness");
        brightness.setId(View.generateViewId());
        brightness.setMax(100);
        brightness.setKeyProgressIncrement(1);
        NativeUi.focusable(brightness, 0, ui.card, 10, 0);
        brightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean user) { if (user) wheel.brightness(value); }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        picker.addView(brightness, box(-1, 36));
        wheel.setNextFocusDownId(brightness.getId());
        brightness.setNextFocusUpId(wheel.getId());
        body.addView(picker, spaced(228, -2, 24));
        right.addView(body, box(-1, 286));
        hint = text("", 13, ui.ink);
        contrast = text("", 12, ui.muted);
        right.addView(hint, box(-1, 28));
        right.addView(contrast, box(-1, 26));
        return right;
    }

    private void instructions() {
        hint.setText(wheel.adjusting() ? "Left / right for hue, up / down for saturation. OK to finish."
                : "Move right to the wheel. Press OK to adjust the color.");
        hint.setTextColor(wheel.adjusting() ? ui.accent : ui.ink);
    }

    @Override public void onBackPressed() {
        if (wheel.adjusting()) wheel.adjust(false);
        else super.onBackPressed();
    }

    @Override public void dismiss() {
        if (preview != null) preview.finish();
        if (popup != null) popup.dismiss();
        super.dismiss();
    }

    private void select(TvTheme palette) {
        if (preview != null) preview.finish();
        selected = palette;
        boolean fromAlbum = palette == TvTheme.DYNAMIC;
        themeDot.setColor(fromAlbum && context instanceof NativeTvActivity tv && tv.coverControls != null
                ? tv.coverControls.accent : palette.accent);
        editor.setVisibility(fromAlbum ? View.GONE : View.VISIBLE);
        dynamic.setVisibility(fromAlbum ? View.VISIBLE : View.GONE);
        save.setVisibility(fromAlbum ? View.GONE : View.VISIBLE);
        sample.setClipToOutline(fromAlbum);
        preview = fromAlbum ? new CoverBackdrop(accent -> tintPreview(accent, palette.glow)) : null;
        colors = selected.roles();
        setRole(role);
        if (fromAlbum && context instanceof NativeTvActivity tv && tv.coverControls != null) {
            preview.transitionTo(tv.coverColor());
            preview.finish();
        }
    }

    private void setRole(int index) {
        role = index;
        wheel.color(colors[role]);
        wheel.setNextFocusLeftId(fields[role].getId());
        instructions();
        refresh();
    }

    private void changeColor(int color) {
        colors[role] = color;
        refresh();
    }

    private boolean edited() { return !Arrays.equals(colors, selected.roles()); }

    private void tintPreview(int accent, int glow) {
        GradientDrawable art = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{accent, glow});
        art.setCornerRadius(dp(8));
        cover.setBackground(art);
        label.setBackground(NativeUi.shape(context, accent, 30, 0));
        caption.setTextColor(accent);
        caption.setCompoundDrawableTintList(ColorStateList.valueOf(accent));
    }

    private void refresh() {
        boolean draft = edited();
        TvTheme t = draft ? TvTheme.custom("", colors) : selected;
        theme.setText(themeLabel(selected));
        layout.setText(sleek ? "Sleek" : "Classic");
        layoutHint.setText(sleek ? "Library or Menu opens the hidden sidebar." : "Menu expands or collapses the sidebar.");
        font.setText(face.label);
        NativeUi.weight(font, face.resource, 600);
        size.setText(large ? "Large" : "Standard");
        if (preview == null || sample.getBackground() != preview) {
            GradientDrawable backdrop = preview == null ? t.backdrop(dp(248)) : preview;
            backdrop.setCornerRadius(dp(15));
            sample.setBackground(backdrop);
            tintPreview(t.accent, t.glow);
        }
        title.setTextColor(t.ink);
        NativeUi.weight(title, face.resource, 660);
        title.setLetterSpacing(-.03f);
        NativeUi.size(title, large ? 32 : 25);
        credit.setTextColor(t.muted);
        for (int i = 0; i < fields.length; i++) {
            fields[i].setSelected(i == role);
            swatch(fields[i], colors[i]);
            String hex = TvTheme.hex(colors[i]);
            codes[i].setText(hex);
            fields[i].setContentDescription(ROLES[i] + " " + hex + ", edit hex code");
        }
        wheel.setContentDescription(ROLES[role] + " color wheel " + TvTheme.hex(colors[role]));
        brightness.setProgress(wheel.brightness());
        level.setText("Brightness   " + wheel.brightness() + "%");
        StringBuilder low = new StringBuilder();
        for (int i : new int[]{0, 3, 4}) {
            if (Math.min(TvTheme.contrast(colors[i], t.bg), TvTheme.contrast(colors[i], t.glow)) < 4.5f) {
                if (low.length() > 0) low.append(", ");
                low.append(ROLES[i]);
            }
        }
        contrast.setText(low.length() == 0 ? "Text and accent have good contrast." : "Low contrast for " + low);
        contrast.setTextColor(low.length() == 0 ? ui.muted : TvTheme.EMBER.accent);
        delete.setVisibility(selected.builtIn() ? View.INVISIBLE : View.VISIBLE);
        boolean newOnly = draft && selected.builtIn();
        apply.setVisibility(newOnly ? View.GONE : View.VISIBLE);
        apply.setText(draft ? "Update theme" : "Apply");
        if (newOnly != save.isSelected()) {
            save.setSelected(newOnly);
            if (newOnly) NativeUi.primary(save);
            else NativeUi.secondary(save);
        }
    }

    private void applySelection() {
        if (edited()) store.save(selected.name, colors, face, large, selected);
        else store.select(selected, face, large);
        applyStyle();
    }

    private void applyStyle() {
        store.setSleek(sleek);
        store.setQuietButtons(quiet);
        finishEditing();
    }

    private void finishEditing() {
        dismiss();
        applied.run();
    }

    private void saveCopy() {
        Set<String> taken = new HashSet<>();
        for (TvTheme t : store.themes()) taken.add(t.name.toLowerCase(Locale.ROOT));
        int number = 1;
        while (taken.contains("custom " + number)) number++;
        String name = "Custom " + number;
        input("Save as new theme", name, false, value -> {
            store.save(value, colors, face, large, null);
            applyStyle();
        });
    }

    private void confirmDelete() {
        LinearLayout panel = panel("Delete “" + selected.name + "”?");
        TvTheme current = store.active();
        boolean active = !current.builtIn() && current.name.equals(selected.name);
        panel.addView(text(active ? "The TV will switch back to Jade." : "This cannot be undone.", 13, ui.muted), box(-1, 38));
        LinearLayout row = row();
        Button cancel = button("Cancel", () -> popup.dismiss());
        row.addView(cancel, box(112, 40));
        row.addView(button("Delete", () -> {
            store.delete(selected);
            popup.dismiss();
            if (active) finishEditing();
            else select(store.active());
        }), spaced(112, 40, 12));
        panel.addView(row, box(-1, 54));
        showPopup(panel, cancel);
    }

    private String themeLabel(TvTheme t) {
        return t == TvTheme.DYNAMIC ? "Dynamic · Album art" : t.name;
    }

    private void chooseTheme() {
        LinearLayout panel = panel("Choose a theme");
        LinearLayout items = column();
        ScrollView scroll = new ScrollView(context);
        scroll.addView(items);
        Button focus = null;
        List<TvTheme> themes = store.themes();
        themes.add(3, TvTheme.DYNAMIC);
        int gap = NativeUi.quiet(context) == null ? 0 : 5;
        for (TvTheme t : themes) {
            Button item = selector(() -> { popup.dismiss(); select(t); });
            item.setText(themeLabel(t));
            GradientDrawable dot = swatch(item, t.accent);
            if (t == TvTheme.DYNAMIC) CoverControls.bind(items, palette -> dot.setColor(palette.accent));
            if (t.builtIn() == selected.builtIn() && t.name.equals(selected.name)) {
                item.setSelected(true);
                focus = item;
            }
            LinearLayout.LayoutParams bounds = box(-1, 42);
            if (items.getChildCount() > 0) bounds.topMargin = dp(gap);
            items.addView(item, bounds);
        }
        panel.addView(scroll, box(-1, Math.min(336, themes.size() * (42 + gap) - gap)));
        showPopup(panel, focus);
    }

    private void chooseLayout() {
        LinearLayout panel = panel("Layout");
        Button classic = selector(() -> { popup.dismiss(); sleek = false; refresh(); });
        classic.setText("Classic");
        Button minimal = selector(() -> { popup.dismiss(); sleek = true; refresh(); });
        minimal.setText("Sleek");
        Button current = sleek ? minimal : classic;
        current.setSelected(true);
        panel.addView(classic, box(-1, 42));
        panel.addView(text("Sidebar and mini player", 12, ui.muted), box(-1, 34));
        panel.addView(minimal, box(-1, 42));
        panel.addView(text("Fading artwork, hidden sidebar and side-by-side lyrics", 12, ui.muted), box(-1, 34));
        showPopup(panel, current);
    }

    private void chooseFont() {
        LinearLayout panel = panel("Display font");
        Button focus = null;
        for (TvTheme.Face f : TvTheme.Face.values()) {
            Button item = selector(() -> { popup.dismiss(); face = f; refresh(); });
            item.setText(f.label);
            NativeUi.weight(item, f.resource, 600);
            NativeUi.size(item, 18);
            if (f == face) {
                item.setSelected(true);
                focus = item;
            }
            panel.addView(item, box(-1, 50));
        }
        showPopup(panel, focus);
    }

    private void editHex(int index) {
        setRole(index);
        input(ROLES[index] + " hex code", TvTheme.hex(colors[index]), true, value -> {
            try { colors[index] = TvTheme.parseHex(value); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("Use 3 or 6 hex digits, like #76E5BE."); }
            setRole(index);
        });
    }

    private void input(String heading, String initial, boolean hex, Consumer<String> submit) {
        LinearLayout panel = panel(heading);
        EditText field = new EditText(context);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (hex ? InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS : InputType.TYPE_TEXT_FLAG_CAP_WORDS));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(hex ? 16 : 28)});
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        field.setText(initial);
        field.setSelectAllOnFocus(true);
        field.setTextColor(ui.ink);
        field.setPadding(dp(12), 0, dp(12), 0);
        NativeUi.size(field, 17);
        NativeUi.focusable(field, ui.bg, ui.bg, 8, ui.border);
        panel.addView(field, box(-1, 44));
        TextView hint = text(hex ? "Use 3 or 6 hex digits." : "Your other themes will be kept.", 12, ui.muted);
        panel.addView(hint, box(-1, 36));
        Runnable accept = () -> {
            try {
                submit.accept(field.getText().toString());
                popup.dismiss();
            } catch (IllegalArgumentException e) {
                hint.setText(e.getMessage());
                hint.setTextColor(TvTheme.EMBER.accent);
                field.requestFocus();
                field.selectAll();
            }
        };
        field.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            accept.run();
            return true;
        });
        LinearLayout commands = row();
        commands.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        commands.addView(button("Cancel", () -> popup.dismiss()), box(98, 40));
        Button done = button(hex ? "Set color" : "Save and apply", accept);
        NativeUi.primary(done);
        commands.addView(done, spaced(144, 40, 12));
        panel.addView(commands, box(-1, 46));
        showPopup(panel, hex ? field : done);
    }

    private LinearLayout panel(String title) {
        LinearLayout content = column();
        content.setPadding(dp(20), dp(14), dp(20), dp(18));
        TextView heading = text(title, 18, ui.ink);
        NativeUi.heading(heading);
        content.addView(heading, box(-1, 44));
        return content;
    }

    private void showPopup(LinearLayout content, View focus) {
        popup = new Dialog(context, R.style.AppDialogTheme);
        popup.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        popup.getWindow().setBackgroundDrawable(NativeUi.shape(context, ui.panel, 18, ui.border));
        popup.getWindow().setDimAmount(.78f);
        popup.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        popup.setContentView(content);
        popup.show();
        popup.getWindow().setLayout(dp(400), -2);
        if (focus != null) focus.requestFocus();
    }

    private GradientDrawable swatch(Button button, int color) {
        GradientDrawable dot = NativeUi.shape(context, color, 12, ui.border);
        if (NativeUi.quiet(context) != null) {
            // The selected palette's accent can match the focused button exactly.
            dot.setStroke(dp(2), new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}},
                    new int[]{ui.onAccent, ui.border}));
        }
        dot.setBounds(0, 0, dp(18), dp(18));
        // A swatch carries its own color. The normal icon tint follows the button text.
        button.setCompoundDrawableTintList(null);
        button.setCompoundDrawablesRelative(dot, null, null, null);
        button.setCompoundDrawablePadding(dp(10));
        return dot;
    }

    private Button selector(Runnable action) {
        Button b = button("", action);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        NativeUi.size(b, 14);
        return b;
    }

    private Button button(String name, Runnable action) { return NativeUi.button(context, name, action); }
    private TextView text(String name, int size, int color) { return NativeUi.line(context, name, size, color); }
    private int dp(int value) { return NativeUi.dp(context, value); }
    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(context);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        layout.setBaselineAligned(false);
        return layout;
    }
    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
    private LinearLayout.LayoutParams box(int w, int h) {
        return new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h));
    }
    private LinearLayout.LayoutParams spaced(int width, int height, int gap) {
        LinearLayout.LayoutParams bounds = box(width, height);
        bounds.setMarginStart(dp(gap));
        return bounds;
    }
    private LinearLayout.LayoutParams fill(int h) { return new LinearLayout.LayoutParams(0, dp(h), 1); }
}
