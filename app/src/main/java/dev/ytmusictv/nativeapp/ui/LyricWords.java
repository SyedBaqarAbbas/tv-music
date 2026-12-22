package dev.ytmusictv.nativeapp.ui;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Visual pacing within an LRC cue. Only the original line time is a seek target. */
final class LyricWords {
    static final class Word {
        final int from, to;
        final long start, end;

        Word(int from, int to, long start, long end) {
            this.from = from;
            this.to = to;
            this.start = start;
            this.end = end;
        }

        float progress(long elapsed) {
            return Math.max(0f, Math.min(1f, (float) (elapsed - start) / (end - start)));
        }
    }

    // Guard the active TextView against malformed LRC with an entire song in one cue.
    private static final int MAX_WORDS = 96;

    static List<Word> estimate(String text, long availableMs) {
        if (text.length() > 1000) return Collections.emptyList();
        // Android uses ICU word boundaries here, including scripts without spaces.
        BreakIterator breaks = BreakIterator.getWordInstance(Locale.ROOT);
        breaks.setText(text);
        List<Integer> starts = new ArrayList<>();
        for (int i = breaks.first(); i != BreakIterator.DONE; i = breaks.next()) {
            if (i < text.length() && Character.isLetterOrDigit(text.codePointAt(i))) {
                if (starts.size() == MAX_WORDS) return Collections.emptyList();
                starts.add(starts.isEmpty() ? 0 : i);
            }
        }
        int count = starts.size();
        if (count == 0) return Collections.emptyList();
        starts.add(text.length());

        // Keep short words visible, give longer ones more time, and finish before a long break.
        int[] weights = new int[count];
        int total = 0;
        for (int i = 0; i < count; i++) {
            int from = starts.get(i), to = starts.get(i + 1);
            while (to > from && Character.isWhitespace(text.charAt(to - 1))) to--;
            weights[i] = 2 + Math.min(8, text.codePointCount(from, to));
            total += weights[i];
        }
        long duration = Math.min(availableMs > 0 ? availableMs : 5000, Math.max(1600, 850 * count));
        if (duration < count) return Collections.emptyList();
        List<Word> words = new ArrayList<>(count);
        long start = 0;
        int cumulative = 0;
        for (int i = 0; i < count; i++) {
            cumulative += weights[i];
            long end = i + 1 + (duration - count) * cumulative / total;
            words.add(new Word(starts.get(i), starts.get(i + 1), start, end));
            start = end;
        }
        return words;
    }
}
