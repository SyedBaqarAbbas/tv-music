package dev.ytmusictv.nativeapp.ui;

import android.graphics.Bitmap;
import android.graphics.Color;

/** A small, hue-based quantizer for the player cover. Run once on the artwork worker. */
final class CoverColors {
    static final int BACKGROUND = 0xff0b0d14;
    static final int FALLBACK = 0xffa7bcea;
    private static final int EDGE = 64, HUES = 24, BUCKETS = HUES * 4 * 4;

    private CoverColors() {}

    static int extract(Bitmap artwork) {
        int edge = Math.min(EDGE, Math.min(artwork.getWidth(), artwork.getHeight()));
        Bitmap sample = Bitmap.createScaledBitmap(artwork, edge, edge, true);
        int[] pixels = new int[edge * edge];
        sample.getPixels(pixels, 0, edge, 0, 0, edge, edge);
        if (sample != artwork) sample.recycle();

        // Group similar pigments before scoring. Center the first hue bin on red so
        // small differences either side of 360 degrees count towards the same color.
        int[] count = new int[BUCKETS], red = new int[BUCKETS], green = new int[BUCKETS], blue = new int[BUCKETS];
        float[] hsv = new float[3];
        for (int pixel : pixels) {
            if (Color.alpha(pixel) < 128) continue;
            Color.colorToHSV(pixel, hsv);
            float lightness = hsv[2] * (1 - hsv[1] / 2);
            if (hsv[1] < .12f || lightness < .06f || lightness > .94f) continue;
            int hue = Math.round(hsv[0] * HUES / 360) % HUES;
            int bucket = (hue * 4 + Math.min(3, (int) (hsv[1] * 4))) * 4 + (int) (lightness * 4);
            count[bucket]++;
            red[bucket] += Color.red(pixel);
            green[bucket] += Color.green(pixel);
            blue[bucket] += Color.blue(pixel);
        }

        int best = FALLBACK;
        double score = 0;
        for (int i = 0; i < BUCKETS; i++) {
            int n = count[i];
            if (n < Math.max(1, pixels.length / 512)) continue;
            int color = Color.rgb(red[i] / n, green[i] / n, blue[i] / n);
            Color.colorToHSV(color, hsv);
            float lightness = hsv[2] * (1 - hsv[1] / 2);
            double value = Math.sqrt(n) * hsv[1] * (1 - Math.abs(2 * lightness - 1));
            if (value <= score) continue;
            score = value;
            // Lift dim covers without washing out their hue in the background.
            hsv[2] = Math.max(.75f, hsv[2]);
            best = Color.HSVToColor(hsv);
        }
        return best;
    }

    static int accent(int color) {
        // Allow for the strongest end of the gradient plus the soft background shapes.
        int behind = TvTheme.blend(BACKGROUND, color, .28f);
        for (int step = 0; step < 20; step++) {
            int trial = TvTheme.blend(color, Color.WHITE, step / 20f);
            if (TvTheme.contrast(trial, behind) >= 4.5f) return trial;
        }
        return Color.WHITE;
    }
}
