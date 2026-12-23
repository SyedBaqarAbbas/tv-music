package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.util.function.IntConsumer;

/** An HSV wheel. The D-pad navigates normally until OK explicitly enters adjustment mode. */
final class ColorWheel extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] hsv = new float[3];
    private final IntConsumer changed;
    private final Runnable modeChanged;
    private Shader hues, fade;
    private float cx, cy, radius;
    private boolean adjusting;

    ColorWheel(Context context, IntConsumer changed, Runnable modeChanged) {
        super(context);
        this.changed = changed;
        this.modeChanged = modeChanged;
        setId(generateViewId());
        NativeUi.focusable(this, 0, 0, 18, 0);
        setOnClickListener(v -> adjust(!adjusting));
        setOnFocusChangeListener((v, focused) -> { if (!focused) adjust(false); });
    }

    void color(int color) {
        float hue = hsv[0];
        Color.colorToHSV(color, hsv);
        if (hsv[1] == 0) hsv[0] = hue;
        invalidate();
    }

    int brightness() { return Math.round(hsv[2] * 100); }

    void brightness(int value) {
        hsv[2] = value / 100f;
        publish();
    }

    private void publish() {
        changed.accept(Color.HSVToColor(hsv));
        invalidate();
    }

    boolean adjusting() { return adjusting; }

    void adjust(boolean active) {
        if (adjusting == active) return;
        adjusting = active;
        setSelected(active);
        modeChanged.run();
        invalidate();
    }

    @Override public boolean onKeyDown(int key, KeyEvent event) {
        if (!adjusting) return super.onKeyDown(key, event);
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT: hsv[0] = (hsv[0] + 357) % 360; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: hsv[0] = (hsv[0] + 3) % 360; break;
            case KeyEvent.KEYCODE_DPAD_UP: hsv[1] = Math.min(1, hsv[1] + .025f); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: hsv[1] = Math.max(0, hsv[1] - .025f); break;
            default: return super.onKeyDown(key, event);
        }
        publish();
        return true;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        cx = w / 2f;
        cy = h / 2f;
        radius = Math.max(1, Math.min(cx, cy) - NativeUi.dp(getContext(), 13));
        hues = new SweepGradient(cx, cy, new int[]{Color.RED, Color.YELLOW, Color.GREEN,
                Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED}, null);
        fade = new RadialGradient(cx, cy, radius, Color.WHITE, 0x00ffffff, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setShader(hues);
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(fade);
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
        paint.setColor(Color.argb(Math.round((1 - hsv[2]) * 255), 0, 0, 0));
        canvas.drawCircle(cx, cy, radius, paint);
        float x = cx + radius * hsv[1] * (float) Math.cos(Math.toRadians(hsv[0]));
        float y = cy + radius * hsv[1] * (float) Math.sin(Math.toRadians(hsv[0]));
        float size = NativeUi.dp(getContext(), adjusting ? 8 : 6);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(Color.BLACK);
        paint.setStrokeWidth(NativeUi.dp(getContext(), 4));
        canvas.drawCircle(x, y, size, paint);
        paint.setColor(Color.WHITE);
        paint.setStrokeWidth(NativeUi.dp(getContext(), 2));
        canvas.drawCircle(x, y, size, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
        float dx = event.getX() - cx, dy = event.getY() - cy;
        hsv[0] = (float) ((Math.toDegrees(Math.atan2(dy, dx)) + 360) % 360);
        hsv[1] = (float) Math.min(1, Math.hypot(dx, dy) / radius);
        publish();
        return true;
    }
}
