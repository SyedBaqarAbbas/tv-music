package dev.ytmusictv.nativeapp.ui;

import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import java.util.List;

/** Only the active row owns spans. Moving the playhead changes paint, never text or layout. */
final class LyricHighlight {
    final SpannableString text;
    private final List<LyricWords.Word> words;
    private long elapsed = -1;
    private boolean motion;
    private final TvTheme theme;
    private int accent;
    private final int upcoming;

    LyricHighlight(String line, long duration, TvTheme theme, boolean sleek) {
        this.theme = theme;
        accent = theme.accent;
        upcoming = sleek ? theme.ink : theme.muted;
        text = new SpannableString(line);
        words = LyricWords.estimate(line, duration);
        for (LyricWords.Word word : words) {
            text.setSpan(new Highlight(word), word.from, word.to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    void setAccent(int color) { accent = color; }

    boolean update(long position, boolean animate) {
        if (words.isEmpty()) return false;
        long at = Math.min(position, words.get(words.size() - 1).end);
        if (elapsed == at && motion == animate) return false;
        elapsed = at;
        motion = animate;
        return true;
    }

    boolean animating() {
        return motion && !words.isEmpty() && elapsed < words.get(words.size() - 1).end;
    }

    private final class Highlight extends CharacterStyle {
        private final LyricWords.Word word;

        Highlight(LyricWords.Word word) { this.word = word; }

        @Override public void updateDrawState(TextPaint paint) {
            float progress = word.progress(elapsed);
            if (progress >= 1f || !motion) {
                paint.setColor(elapsed >= word.start ? accent : upcoming);
                return;
            }

            // Fast attack followed by a softer return to the sung line's resting color.
            float rise = smooth(progress / .32f);
            float pulse = rise * smooth((1f - progress) / .62f);
            int resting = TvTheme.blend(upcoming, accent, rise);
            paint.setColor(TvTheme.blend(resting, theme.ink, pulse));
            if (pulse > 0) {
                paint.baselineShift -= Math.round(.14f * paint.getTextSize() * pulse);
                paint.setShadowLayer(.32f * paint.getTextSize(), 0, 0,
                        Color.argb(Math.round(155 * pulse), Color.red(accent), Color.green(accent), Color.blue(accent)));
            }
        }
    }

    private static float smooth(float t) {
        t = Math.min(t, 1f);
        return t * t * (3 - 2 * t);
    }
}
