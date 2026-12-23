package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;

import android.graphics.Bitmap;
import android.graphics.Color;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30)
public class CoverColorsTest {
    @Test public void redRoseOutweighsBlackAndDullSurroundingsWithoutMutatingTheCover() {
        Bitmap cover = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888);
        cover.eraseColor(Color.BLACK);
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 640; x++) cover.setPixel(x, y, x < 100 ? 0xffb3050d : 0xff464f52);
        }
        int color = CoverColors.extract(cover);
        assertTrue(Color.red(color) > 180);
        assertTrue(Color.blue(color) < 20);
        assertTrue(Color.green(color) < 20);
        assertFalse(cover.isRecycled());
        assertEquals(0xffb3050d, cover.getPixel(20, 20));
    }

    @Test public void transparentNeutralAndTinyOutliersUseTheFallback() {
        Bitmap cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        for (int color : new int[]{Color.BLACK, Color.WHITE, Color.GRAY, 0x20ff0000}) {
            cover.eraseColor(color);
            cover.setPixel(0, 0, Color.RED);
            assertEquals(CoverColors.FALLBACK, CoverColors.extract(cover));
        }
        assertFalse(cover.isRecycled());
    }

    @Test public void brightAndDarkColorsKeepReadableAccents() {
        Bitmap cover = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        for (int hue = 0; hue < 360; hue += 10) {
            cover.eraseColor(Color.HSVToColor(new float[]{hue, .95f, .48f}));
            int color = CoverColors.extract(cover);
            assertNotEquals(CoverColors.FALLBACK, color);
            int accent = CoverColors.accent(color);
            assertTrue(TvTheme.contrast(accent, TvTheme.blend(CoverColors.BACKGROUND, color, .28f)) >= 4.5f);
            assertTrue(TvTheme.contrast(accent, CoverColors.BACKGROUND) >= 4.5f);
        }
    }
}
