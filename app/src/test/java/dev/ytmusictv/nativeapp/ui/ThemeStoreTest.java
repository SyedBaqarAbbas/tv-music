package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;

import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class ThemeStoreTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final ThemeStore store = new ThemeStore(context);

    @Test public void defaultsAndIndependentTypographySurviveReopen() {
        assertSame(TvTheme.DYNAMIC, store.active());
        assertSame(TvTheme.Face.INTER, store.face());
        assertTrue(store.sleek());
        assertTrue(store.quietButtons());
        assertTrue(store.large());
        store.setSleek(false);
        store.setQuietButtons(false);
        store.select(TvTheme.EMBER, TvTheme.Face.FRAUNCES, false);
        ThemeStore reopened = new ThemeStore(context);
        assertSame(TvTheme.EMBER, reopened.active());
        assertSame(TvTheme.Face.FRAUNCES, reopened.face());
        assertFalse(reopened.large());
        assertFalse(reopened.sleek());
        assertFalse(reopened.quietButtons());
    }

    @Test public void existingProfilesKeepTheirPreviousDefaults() {
        context.getSharedPreferences("appearance", 0).edit().clear().putString("palette", "Ember").apply();
        ThemeStore upgraded = new ThemeStore(context);
        assertSame(TvTheme.EMBER, upgraded.active());
        assertSame(TvTheme.Face.SPACE, upgraded.face());
        assertFalse(upgraded.sleek());
        assertFalse(upgraded.quietButtons());
        assertTrue(upgraded.large());
    }

    @Test public void savingUpdatingAndDeletingOnlyTouchOneCustomEntry() {
        store.save("Ocean", TvTheme.JADE.roles(), store.face(), true, null);
        TvTheme first = store.active();
        store.save("Dusk", TvTheme.IRIS.roles(), store.face(), true, null);
        assertEquals("Dusk", store.active().name);
        assertEquals(5, store.themes().size());
        assertThrows(IllegalArgumentException.class, () -> store.save(" ocean ", TvTheme.EMBER.roles(), store.face(), true, null));
        assertThrows(IllegalArgumentException.class, () -> store.save("Jade", TvTheme.EMBER.roles(), store.face(), true, null));
        assertThrows(IllegalArgumentException.class, () -> store.save("Iris", TvTheme.EMBER.roles(), store.face(), true, TvTheme.IRIS));
        store.save("Ocean", TvTheme.EMBER.roles(), store.face(), true, first);
        assertArrayEquals(TvTheme.EMBER.roles(), store.active().roles());
        assertArrayEquals(TvTheme.IRIS.roles(), store.themes().get(3).roles());
        store.delete(first);
        assertSame(TvTheme.JADE, store.active());
        assertEquals("Dusk", store.themes().get(3).name);
        store.select(store.themes().get(3), store.face(), false);
        assertArrayEquals(TvTheme.IRIS.roles(), new ThemeStore(context).active().roles());
    }

    @Test public void dynamicModeKeepsACustomPaletteWithTheSameName() {
        store.save("Dynamic", TvTheme.EMBER.roles(), TvTheme.Face.INTER, true, null);
        TvTheme saved = store.active();
        assertFalse(saved.builtIn());
        store.select(TvTheme.DYNAMIC, store.face(), true);
        assertSame(TvTheme.DYNAMIC, new ThemeStore(context).active());
        assertEquals(TvTheme.Face.INTER, store.face());
        store.select(saved, store.face(), true);
        assertArrayEquals(TvTheme.EMBER.roles(), new ThemeStore(context).active().roles());
    }

    @Test public void brokenSelectionFallsBackAndInvalidColorsAreRejected() {
        context.getSharedPreferences("appearance", 0).edit().putString("palette", "Bad")
                .putString("custom.Bad", "#ccc,abc,ccc,ddd,orange").apply();
        assertSame(TvTheme.JADE, store.active());
        assertEquals("#AABBCC", TvTheme.hex(TvTheme.parseHex(" aBc ")));
        assertEquals(0xff76e5be, TvTheme.parseHex("#76e5be"));
        assertThrows(IllegalArgumentException.class, () -> TvTheme.parseHex("FFFF"));
        assertThrows(IllegalArgumentException.class, () -> TvTheme.parseHex("#00000000"));
    }
}
