package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.getField;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class AppearanceDialogTest {
    private ActivityController<Activity> host;
    private ThemeStore store;
    private AppearanceDialog editor;
    private int applied;

    @Before public void start() {
        host = Robolectric.buildActivity(Activity.class).setup();
        store = new ThemeStore(host.get());
        // Exercise the editor from the classic layout with the fixed Jade palette.
        store.select(TvTheme.JADE, TvTheme.Face.SPACE, true);
        store.setSleek(false);
        store.setQuietButtons(false);
        open();
    }

    private void open() {
        editor = new AppearanceDialog(host.get(), store, () -> applied++);
        editor.show();
        idle();
    }

    @After public void stop() {
        editor.dismiss();
        host.pause().stop().destroy();
    }

    private void idle() { Shadows.shadowOf(Looper.getMainLooper()).idle(); }

    private View find(View v, String label) {
        if (v instanceof TextView && label.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) v;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View target = find(parent.getChildAt(i), label);
                if (target != null) return target;
            }
        }
        return null;
    }

    private View lookup(String text) {
        Dialog popup = getField(editor, "popup");
        Dialog active = popup != null && popup.isShowing() ? popup : editor;
        View v = find(active.getWindow().getDecorView(), text);
        assertNotNull(text, v);
        return v;
    }

    private void click(String text) {
        View v = lookup(text);
        assertTrue(v.isShown());
        assertTrue(v.performClick());
        idle();
    }

    private void checkSwatch(String name, int expected) {
        Button button = (Button) lookup(name);
        assertNull(name, button.getCompoundDrawableTintList());
        var dot = button.getCompoundDrawablesRelative()[0];
        assertNotNull(name, dot);
        int edge = dot.getBounds().width();
        Bitmap sample = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888);
        dot.draw(new Canvas(sample));
        assertEquals(name, expected, sample.getPixel(edge / 2, edge / 2));
        sample.recycle();
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void swatchesKeepTheirOwnColorsOnSelectorsAndFocusedPickerRows() {
        int[] custom = TvTheme.JADE.roles();
        custom[0] = 0xffec5492;
        store.save("Rose", custom, store.face(), store.large(), null);
        checkSwatch("Jade", TvTheme.JADE.accent);
        checkSwatch("Background", TvTheme.JADE.bg);
        click("Jade");
        for (TvTheme t : store.themes()) {
            assertTrue(lookup(t.name).requestFocusFromTouch());
            checkSwatch(t.name, t.accent);
        }
        checkSwatch("Dynamic · Album art", TvTheme.DYNAMIC.accent);
        click("Rose");
        checkSwatch("Rose", custom[0]);
        checkSwatch("Accent", custom[0]);
        click("Rose");
        click("Dynamic · Album art");
        checkSwatch("Crimson", 0xffdc1934);
    }

    @Test public void resettingABuiltInPaletteRestoresTheWholeSaveButtonStyle() {
        Button save = (Button) lookup("Save as new…");
        View apply = lookup("Apply");
        var initialFace = save.getTypeface();
        int initialColor = save.getCurrentTextColor();
        float radius = ((GradientDrawable) save.getBackground().getCurrent()).getCornerRadius();
        assertEquals(10f, radius, 0f);
        click("Accent");
        ((EditText) lookup("#76E5BE")).setText("#EDAC7D");
        click("Set color");
        assertTrue(save.isSelected());
        assertFalse(apply.isShown());
        click("Reset colors");
        assertFalse(save.isSelected());
        assertTrue(apply.isShown());
        assertEquals(initialColor, save.getCurrentTextColor());
        assertSame(initialFace, save.getTypeface());
        assertEquals(radius, ((GradientDrawable) save.getBackground().getCurrent()).getCornerRadius(), 0f);
        assertTrue(save.requestFocusFromTouch());
        assertEquals(radius, ((GradientDrawable) save.getBackground().getCurrent()).getCornerRadius(), 0f);
    }

    @Test public void wheelRequiresOKAndBackDoesNotSaveDraft() {
        ColorWheel wheel = getField(editor, "wheel");
        Button[] colors = getField(editor, "fields");
        assertTrue(colors[0].requestFocusFromTouch());
        assertSame(wheel, colors[0].focusSearch(View.FOCUS_RIGHT));
        assertTrue(wheel.requestFocus());
        assertFalse(wheel.adjusting());
        wheel.performClick();
        assertTrue(wheel.adjusting());
        wheel.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
        int[] draft = getField(editor, "colors");
        assertNotEquals(store.active().accent, draft[0]);
        editor.onBackPressed();
        assertFalse(wheel.adjusting());
        assertTrue(editor.isShowing());
        assertSame(colors[0], wheel.focusSearch(View.FOCUS_LEFT));
        click("Cancel");
        assertEquals(0, applied);
        assertSame(TvTheme.JADE, store.active());
    }

    @Test public void hexFontAndMultipleThemesCanBeSavedAndReselected() {
        click("Classic");
        click("Sleek");
        click("Quiet");
        click("Space Grotesk");
        click("Fraunces");
        click("Large");
        click("Accent");
        EditText input = (EditText) lookup("#76E5BE");
        input.setText("oops");
        click("Set color");
        assertNotNull(lookup("Use 3 or 6 hex digits, like #76E5BE."));
        input.setText("fed");
        click("Set color");
        click("Save as new…");
        click("Save and apply");
        assertEquals("Custom 1", store.active().name);
        assertTrue(store.sleek());
        assertTrue(store.quietButtons());
        assertEquals(0xffffeedd, store.active().accent);
        assertEquals(TvTheme.Face.FRAUNCES, store.face());
        assertFalse(store.large());
        open();
        click("Custom 1");
        click("Iris");
        click("Save as new…");
        click("Save and apply");
        assertEquals("Custom 2", store.active().name);
        assertEquals(TvTheme.IRIS.accent, store.active().accent);
        open();
        click("Custom 2");
        click("Custom 1");
        click("Apply");
        assertEquals(0xffffeedd, store.active().accent);
        assertEquals(5, store.themes().size());
        assertTrue(store.quietButtons());
        assertEquals(3, applied);
    }

    @Test public void quietIsAnIndependentDraftThatCanBeAppliedAndReverted() {
        assertFalse(store.quietButtons());
        assertTrue(lookup("Default").isSelected());
        assertSame(lookup("Quiet"), lookup("Large").focusSearch(View.FOCUS_DOWN));
        click("Quiet");
        assertTrue(lookup("Quiet").isSelected());
        assertFalse(lookup("Default").isSelected());
        assertFalse(store.quietButtons());
        click("Cancel");
        assertEquals(0, applied);
        open();
        assertTrue(lookup("Default").isSelected());
        click("Quiet");
        click("Jade");
        click("Dynamic · Album art");
        click("Apply");
        ThemeStore reopened = new ThemeStore(host.get());
        assertTrue(reopened.quietButtons());
        assertFalse(reopened.sleek());
        assertSame(TvTheme.DYNAMIC, reopened.active());
        assertSame(TvTheme.Face.SPACE, reopened.face());
        open();
        assertTrue(lookup("Quiet").isSelected());
        click("Default");
        click("Apply");
        assertFalse(reopened.quietButtons());
        assertSame(TvTheme.DYNAMIC, reopened.active());
        assertEquals(2, applied);
    }

    @Test public void dynamicColorsArePreviewedBeforeApplyingAndStaticThemesRemainAvailable() {
        click("Jade");
        click("Dynamic · Album art");
        click("Crimson");
        assertFalse(lookup("Save as new…").isShown());
        assertFalse(lookup("Custom colors").isShown());
        assertSame(TvTheme.JADE, store.active());
        click("Apply");
        assertSame(TvTheme.DYNAMIC, store.active());
        open();
        click("Dynamic · Album art");
        click("Iris");
        assertTrue(lookup("Custom colors").isShown());
        click("Apply");
        assertSame(TvTheme.IRIS, store.active());
    }

    @Test public void layoutIsIndependentOfPalette() {
        assertFalse(store.sleek());
        click("Classic");
        click("Sleek");
        click("Cancel");
        assertFalse(store.sleek());
        open();
        click("Classic");
        click("Sleek");
        click("Apply");
        assertTrue(store.sleek());
        open();
        click("Jade");
        click("Ember");
        click("Apply");
        assertTrue(store.sleek());
        assertSame(TvTheme.EMBER, store.active());
        open();
        click("Sleek");
        click("Classic");
        click("Apply");
        assertFalse(store.sleek());
        assertSame(TvTheme.EMBER, store.active());
    }
}
