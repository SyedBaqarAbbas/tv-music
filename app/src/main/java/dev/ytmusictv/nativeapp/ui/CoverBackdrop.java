package dev.ytmusictv.nativeapp.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import java.util.function.IntConsumer;

/** Animate only the change of album. Shapes rest between changes. */
final class CoverBackdrop extends GradientDrawable {
    private final IntConsumer tintPlayer;
    private final Paint shapes = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ArgbEvaluator mix = new ArgbEvaluator();
    private final ValueAnimator fade = ValueAnimator.ofFloat(0, 1);
    private int color = CoverColors.FALLBACK, target = color, from;
    private int accent = CoverColors.FALLBACK, targetAccent, fromAccent;

    CoverBackdrop(IntConsumer tintPlayer) {
        this.tintPlayer = tintPlayer;
        setOrientation(Orientation.LEFT_RIGHT);
        paintBackground();
        fade.setDuration(650);
        fade.addUpdateListener(frame -> {
            float fraction = frame.getAnimatedFraction();
            if (fraction == 0f) return;
            color = (int) mix.evaluate(fraction, from, target);
            accent = (int) mix.evaluate(fraction, fromAccent, targetAccent);
            paintBackground();
            tintPlayer.accept(accent);
        });
    }

    void transitionTo(int next) {
        if (target == next) return;
        fade.cancel();
        from = color;
        fromAccent = accent;
        target = next;
        targetAccent = CoverColors.accent(next);
        // A cancelled animator can retain a pending seek from its previous run.
        fade.setCurrentFraction(0);
        fade.start();
    }

    int color() { return color; }
    int accent() { return accent; }

    void finish() {
        if (fade.isStarted()) fade.end();
    }

    private void paintBackground() {
        setColors(new int[]{TvTheme.blend(CoverColors.BACKGROUND, color, .21f),
                TvTheme.blend(CoverColors.BACKGROUND, color, .025f)});
        shapes.setColor(color);
        shapes.setAlpha(10);
    }

    @Override public void draw(Canvas canvas) {
        super.draw(canvas);
        Rect r = getBounds();
        float drift = (Color.red(color) - Color.blue(color)) / 255f;
        float w = r.width(), h = r.height();
        canvas.drawCircle(r.left + .12f * w, r.bottom - (.10f + .05f * drift) * h, h * .38f, shapes);
        canvas.drawCircle(r.right - (.16f - .04f * drift) * w, r.top + .07f * h, h * .32f, shapes);
    }
}
