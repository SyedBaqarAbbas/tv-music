package dev.ytmusictv.nativeapp.ui;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import dev.ytmusictv.R;
import java.util.Locale;

/** A snapshot for one activity or editor preview. Only the five editable roles are stored. */
final class TvTheme {
    enum Face {
        SPACE("Space Grotesk", R.font.space_grotesk),
        INTER("Inter", R.font.inter),
        FRAUNCES("Fraunces", R.font.fraunces);

        final String label;
        final int resource;
        Face(String label, int resource) {
            this.label = label;
            this.resource = resource;
        }
    }

    static final TvTheme JADE = new TvTheme("Jade", 0xff76e5be, 0xff051a1b, 0xff145953,
            0xfff0fffa, 0xffb2d4ce, 0xff0b2526, 0xff163b39, 0xff042b25);
    static final TvTheme IRIS = new TvTheme("Iris", 0xffc0b1ff, 0xff0d0e1c, 0xff493f78,
            0xfffaf9ff, 0xffc2c1d9, 0xff18192d, 0xff27283f, 0xff1a1334);
    static final TvTheme EMBER = new TvTheme("Ember", 0xffffb577, 0xff190f11, 0xff803c2c,
            0xfffff5e9, 0xffddc3b6, 0xff27191a, 0xff402824, 0xff301707);
    static final TvTheme DYNAMIC = new TvTheme("Dynamic", CoverColors.FALLBACK, CoverColors.BACKGROUND, 0xff2f3a53,
            0xfff8faff, 0xffc5cddd, 0xff171b24, 0xff282d3b, CoverColors.BACKGROUND);

    final String name;
    final int accent, bg, glow, ink, muted, panel, card, onAccent;
    final int line, border, tint, inactive;

    private TvTheme(String name, int accent, int bg, int glow, int ink, int muted,
                    int panel, int card, int onAccent) {
        this.name = name;
        this.accent = accent;
        this.bg = bg;
        this.glow = glow;
        this.ink = ink;
        this.muted = muted;
        this.panel = panel;
        this.card = card;
        this.onAccent = onAccent;
        line = blend(panel, ink, .11f);
        border = blend(panel, ink, .23f);
        tint = blend(panel, accent, .16f);
        inactive = blend(bg, muted, .67f);
    }

    static TvTheme custom(String name, int[] roles) {
        int accent = roles[0], bg = roles[1], ink = roles[3];
        return new TvTheme(name, accent, bg, roles[2], ink, roles[4],
                blend(bg, ink, .06f), blend(bg, ink, .13f),
                contrast(accent, Color.BLACK) >= contrast(accent, Color.WHITE) ? Color.BLACK : Color.WHITE);
    }

    int[] roles() { return new int[]{accent, bg, glow, ink, muted}; }

    boolean builtIn() { return this == JADE || this == IRIS || this == EMBER || this == DYNAMIC; }

    GradientDrawable backdrop(int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{glow, bg});
        d.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        d.setGradientCenter(.14f, .21f);
        d.setGradientRadius(radius);
        return d;
    }

    static int blend(int a, int b, float amount) {
        return Color.rgb(Math.round(Color.red(a) * (1 - amount) + Color.red(b) * amount),
                Math.round(Color.green(a) * (1 - amount) + Color.green(b) * amount),
                Math.round(Color.blue(a) * (1 - amount) + Color.blue(b) * amount));
    }

    static float contrast(int a, int b) {
        float x = Color.luminance(a) + .05f, y = Color.luminance(b) + .05f;
        return Math.max(x, y) / Math.min(x, y);
    }

    static String hex(int color) { return String.format(Locale.ROOT, "#%06X", color & 0xffffff); }

    static int parseHex(String input) {
        String digits = input.trim().replaceFirst("^#", "");
        if (!digits.matches("(?i)[0-9a-f]{3}([0-9a-f]{3})?")) throw new IllegalArgumentException();
        if (digits.length() == 3) digits = digits.replaceAll("(.)", "$1$1");
        return Color.parseColor("#" + digits);
    }
}
