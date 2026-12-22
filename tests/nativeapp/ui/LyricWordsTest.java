package dev.ytmusictv.nativeapp.ui;

import java.util.List;

public final class LyricWordsTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        String text = "Don't   go, starlight!";
        List<LyricWords.Word> words = LyricWords.estimate(text, 2100);
        check(words.size() == 3, "keep apostrophes and punctuation with the word");
        StringBuilder joined = new StringBuilder();
        long previous = 0;
        for (LyricWords.Word word : words) {
            joined.append(text, word.from, word.to);
            check(word.start == previous && word.end > previous, "contiguous windows");
            check(word.progress(word.start - 1) == 0 && word.progress(word.end) == 1, "clamped");
            previous = word.end;
        }
        check(joined.toString().equals(text), "preserve the exact text and spacing");
        check(previous == 2100, "finish by next cue");
        LyricWords.Word shortWord = words.get(1), longWord = words.get(2);
        check(shortWord.end - shortWord.start < longWord.end - longWord.start, "weight by length");
        check(longWord.progress(1800) > 0 && longWord.progress(1800) < 1
                && longWord.progress(0) == 0, "seek backwards without remembered state");
        check(LyricWords.estimate("One two", 60000).get(1).end == 1700, "instrumental gap");
        check(LyricWords.estimate("One two", 0).get(1).end == 1700, "unknown track duration");
        check(LyricWords.estimate("Hold", 300).get(0).end == 300, "short final line");
        check(LyricWords.estimate("a b c", 3).get(2).start == 2, "tiny nonempty windows");
        check(LyricWords.estimate("♪", 9999).isEmpty(), "instrumental marker");
        check(LyricWords.estimate("  ", 100).isEmpty(), "blank line");
        check(LyricWords.estimate("سفر کی رات", 3000).size() == 3, "RTL words in logical order");
        check(LyricWords.estimate("cafe\u0301   🌙  déjà", 3400).size() == 2, "combining marks and symbols");
        check(LyricWords.estimate("word ".repeat(97), 3000).isEmpty(), "bounded span count");
        System.out.println("Lyric word timing checks passed");
    }
}
