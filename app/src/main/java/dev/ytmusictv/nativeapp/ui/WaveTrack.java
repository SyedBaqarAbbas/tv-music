package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.widget.SeekBar;
import dev.ytmusictv.nativeapp.playback.PlaybackWaveform;

/** Keep the platform slider, thumb positioning, accessibility and touch handling. */
final class WaveTrack extends Drawable {
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float scale;
    private int alpha = 255;
    private PlaybackWaveform waveform;

    WaveTrack(SeekBar bar) {
        Context context = bar.getContext();
        scale = NativeUi.dp(context, 20) / 20f;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2f * scale);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        bar.setProgressDrawable(this);
        bar.setSplitTrack(false);
        GradientDrawable thumb = NativeUi.shape(context, Color.WHITE, 3, 0);
        thumb.setSize(NativeUi.dp(context, 4), NativeUi.dp(context, 24));
        bar.setThumb(thumb);
        bar.setThumbOffset(NativeUi.dp(context, 2));
        int inset = NativeUi.dp(context, 12);
        bar.setPadding(inset, 0, inset, 0);
    }

    void bind(PlaybackWaveform waveform) {
        this.waveform = waveform;
        invalidateSelf();
    }

    @Override public int getIntrinsicHeight() { return Math.round(24 * scale); }
    @Override protected boolean onLevelChange(int level) { invalidateSelf(); return true; }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        float width = bounds.width(), mid = bounds.exactCenterY();
        if (width <= 0) return;
        int count = 2 * Math.max(1, Math.min(64, Math.round(width / (14 * scale))));
        float step = width / count;
        path.rewind();
        path.moveTo(bounds.left, mid);
        for (int i = 0; i < count; i++) {
            float level = waveform == null ? -1 : waveform.amplitude(i, count);
            float height = level < 0 ? 3.5f : 1.5f + 9f * Math.min(1f, level * 3);
            float y = mid + (i % 2 == 0 ? -1 : 1) * height * scale * 4 / 3;
            float x = bounds.left + step * i;
            path.cubicTo(x + step * .32f, y, x + step * .68f, y, x + step, mid);
        }
        float head = bounds.left + width * getLevel() / 10000f;
        float gap = 4 * scale;
        canvas.save();
        canvas.clipRect(bounds.left, mid - 14 * scale, head - gap, mid + 14 * scale);
        stroke.setColor(Color.WHITE);
        stroke.setAlpha(alpha);
        canvas.drawPath(path, stroke);
        canvas.restore();
        canvas.save();
        canvas.clipRect(head + gap, mid - 14 * scale, bounds.right, mid + 14 * scale);
        stroke.setColor(0xff73737d);
        stroke.setAlpha(alpha);
        canvas.drawPath(path, stroke);
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) { this.alpha = alpha; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { stroke.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
