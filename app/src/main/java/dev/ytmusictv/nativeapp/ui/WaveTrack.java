package dev.ytmusictv.nativeapp.ui;

import static dev.ytmusictv.nativeapp.playback.PlaybackWaveform.BINS;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Choreographer;
import android.widget.SeekBar;
import dev.ytmusictv.nativeapp.playback.PlaybackWaveform;
import java.util.function.LongSupplier;

/** Keep the platform slider, thumb positioning, accessibility and touch handling. */
final class WaveTrack extends Drawable implements Choreographer.FrameCallback {
    private static final double TAU = 2 * Math.PI;
    private static final float QUIET_HEIGHT = 1.1f, HEIGHT_RANGE = 12f;
    private static final long FRAME_NS = 1_000_000_000L / 30;
    private final SeekBar bar;
    private final TvTheme theme;
    private final boolean sleek;
    private final Choreographer frames = Choreographer.getInstance();
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float[] rms = new float[BINS], strength = new float[BINS], heights = new float[BINS];
    private final float scale;
    private int accent;
    private int alpha = 255;
    private PlaybackWaveform waveform;
    private LongSupplier clock;
    private long positionMs, durationMs, nextFrameNs;

    WaveTrack(SeekBar bar) {
        this.bar = bar;
        Context context = bar.getContext();
        theme = NativeUi.theme(context);
        accent = theme.accent;
        sleek = context instanceof NativeTvActivity && ((NativeTvActivity) context).sleek;
        scale = NativeUi.dp(context, 20) / 20f;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth((sleek ? 2.6f : 2f) * scale);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        bar.setMax(10000);
        bar.setProgressDrawable(this);
        bar.setSplitTrack(false);
        GradientDrawable thumb = NativeUi.shape(context, theme.accent, 3, 0);
        thumb.setSize(NativeUi.dp(context, 4), NativeUi.dp(context, 28));
        bar.setThumbTintList(null);
        bar.setThumb(thumb);
        bar.setThumbOffset(NativeUi.dp(context, 2));
        int inset = NativeUi.dp(context, 12);
        bar.setPadding(inset, 0, inset, 0);
    }

    void setAccent(int color) {
        if (color == accent) return;
        accent = color;
        bar.getThumb().setTint(color);
        invalidateSelf();
    }

    void bind(PlaybackWaveform waveform, LongSupplier clock) {
        this.waveform = waveform;
        if (this.clock != clock) {
            this.clock = clock;
            scheduleFrames();
        }
        invalidateSelf();
    }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (changed) scheduleFrames();
        return changed;
    }

    private void scheduleFrames() {
        frames.removeFrameCallback(this);
        nextFrameNs = 0;
        if (clock != null && isVisible()) frames.postFrameCallback(this);
    }

    @Override public void doFrame(long frameTimeNs) {
        if (clock == null || !isVisible()) return;
        // Follow display vsync, allowing for fractional refresh rates. Skip missed frames.
        long late = frameTimeNs - nextFrameNs;
        if (late >= -1_000_000L) {
            nextFrameNs = (late >= FRAME_NS ? frameTimeNs : nextFrameNs) + FRAME_NS;
            showPosition(clock.getAsLong(), durationMs);
        }
        frames.postFrameCallback(this);
    }

    void showPosition(long at, long duration) {
        durationMs = duration;
        int progress = duration > 0 ? (int) (Math.min(at, duration) * bar.getMax() / duration) : 0;
        if (progress != bar.getProgress()) bar.setProgress(progress);
        setPosition(at);
    }

    void setPosition(long positionMs) {
        if (this.positionMs == positionMs) return;
        this.positionMs = positionMs;
        invalidateSelf();
    }

    @Override public int getIntrinsicHeight() { return Math.round(28 * scale); }
    @Override protected boolean onLevelChange(int level) { invalidateSelf(); return true; }

    private void updateHeights() {
        boolean changed = heights[0] == 0;
        for (int i = 0; i < BINS; i++) {
            float level = waveform == null ? -1 : waveform.amplitude(i);
            if (rms[i] == level) continue;
            rms[i] = level;
            strength[i] = level < 0 ? -1 : (float) Math.min(1, Math.pow(level * 5.2, .86));
            changed = true;
        }
        if (!changed) return;
        // Smooth over adjacent timestamps without treating skipped regions as silence.
        for (int i = 0; i < BINS; i++) {
            float sum = 0;
            int weight = 0;
            for (int j = Math.max(0, i - 2); j <= Math.min(BINS - 1, i + 2); j++) {
                if (strength[j] < 0) continue;
                int w = 3 - Math.abs(i - j);
                sum += w * strength[j];
                weight += w;
            }
            heights[i] = weight == 0 ? 2.2f : QUIET_HEIGHT + HEIGHT_RANGE * sum / weight;
        }
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        float width = bounds.width(), mid = bounds.exactCenterY();
        if (width <= 0) return;
        float head = bounds.left + width * getLevel() / 10000f;
        float gap = 4 * scale;
        if (head + gap < bounds.right) {
            stroke.setColor(theme.inactive);
            stroke.setAlpha(sleek ? Math.round(alpha * .48f) : alpha);
            canvas.drawLine(head + gap, mid, bounds.right, mid, stroke);
        }
        float length = (head - gap - bounds.left) / scale;
        if (length <= 0) return;

        updateHeights();
        // Fit the entire envelope in the compact lyrics rail, including the round stroke
        // and a gap from the focus ring. Clamping individual points flattens the peaks.
        float inset = (bar.isFocused() ? 4f : 1.25f) * scale;
        float room = (bounds.height() - stroke.getStrokeWidth()) * .5f - inset;
        float verticalScale = Math.min(scale, Math.max(0f, room) / (QUIET_HEIGHT + HEIGHT_RANGE));
        float span = width / scale;
        // Only the phase travels. Sample the envelope against the entire song width.
        double phase = TAU * positionMs * .00068;
        double step = TAU / (span < 220 ? 15 : 20);
        double sin = Math.sin(phase), cos = Math.cos(phase);
        double sinStep = Math.sin(step), cosStep = Math.cos(step);
        path.rewind();
        path.moveTo(bounds.left, mid);
        for (int x = 1; x < length; x++) {
            // Advance one TV layout unit with a rotation instead of per-pixel trig.
            double nextSin = sin * cosStep + cos * sinStep;
            cos = cos * cosStep - sin * sinStep;
            sin = nextSin;
            float bin = Math.max(0, Math.min(BINS - 1, x / span * BINS - .5f));
            int a = (int) bin, b = Math.min(BINS - 1, a + 1);
            float height = heights[a] + (heights[b] - heights[a]) * (bin - a);
            float fade = Math.min(1, Math.min(x, length - x) / 5);
            path.lineTo(bounds.left + x * scale, mid + height * fade * verticalScale * (float) sin);
        }
        path.lineTo(head - gap, mid);
        stroke.setColor(accent);
        stroke.setAlpha(alpha);
        canvas.drawPath(path, stroke);
    }

    @Override public void setAlpha(int alpha) { this.alpha = alpha; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { stroke.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
