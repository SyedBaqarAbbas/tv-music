package dev.ytmusictv.nativeapp.ui;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import dev.ytmusictv.R;

/** One media surface, waveform, lyric list and set of controls shared by all player modes. */
final class SleekPlayer extends FrameLayout {
    private final NativeTvActivity tv;
    private final FrameLayout stage;
    private final NativeLyricsPanel lyrics;
    private final View vinyl;
    private final LinearLayout details, credits, times, controls, utilities, videoTools;
    private final TextView state, title, dot;
    private final NowPlayingLink artist, album;
    private final SeekBar seek;
    private final Button play, toggle;
    private boolean companion;
    private int mode = -1;

    SleekPlayer(NativeTvActivity tv, FrameLayout stage, NativeLyricsPanel lyrics, LinearLayout controls,
                LinearLayout utilities, LinearLayout videoTools, TextView state, TextView title,
                NowPlayingLink artist, NowPlayingLink album, SeekBar seek, TextView time, TextView endTime,
                Button play, Button toggle) {
        super(tv);
        this.tv = tv;
        this.stage = stage;
        this.lyrics = lyrics;
        this.controls = controls;
        this.utilities = utilities;
        this.videoTools = videoTools;
        this.state = state;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.seek = seek;
        this.play = play;
        this.toggle = toggle;
        vinyl = new SleekUi.Vinyl(tv);
        addView(vinyl, at(138, 45, 324, 324));
        addView(stage);
        addView(lyrics, at(416, 0, 484, 418));
        addView(videoTools);
        details = new LinearLayout(tv);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setGravity(Gravity.CENTER_VERTICAL);
        addView(details);
        SleekUi.kicker(state, R.drawable.ic_sleek_mark);
        details.addView(state, line(22));
        SleekUi.title(title);
        title.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
        details.addView(title);
        credits = row();
        credits.addView(artist, new LinearLayout.LayoutParams(-2, -1));
        dot = NativeUi.line(tv, "•", 13, tv.theme.muted);
        dot.setGravity(Gravity.CENTER);
        credits.addView(dot, new LinearLayout.LayoutParams(dp(14), -1));
        credits.addView(album, new LinearLayout.LayoutParams(-2, -1));
        details.addView(credits);

        GradientDrawable thumb = NativeUi.shape(tv, tv.theme.accent, 8, 0);
        thumb.setSize(dp(11), dp(11));
        seek.setThumb(thumb);
        seek.setThumbOffset(dp(5));
        seek.setPadding(0, 0, 0, 0);
        details.addView(seek);
        times = row();
        for (TextView t : new TextView[]{time, endTime}) {
            t.setTextColor(tv.theme.muted);
            times.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
        }
        details.addView(times, line(18));
        details.addView(controls);
        utilities.setGravity(Gravity.CENTER);
        addView(utilities);
        for (int i = 0; i < utilities.getChildCount(); i++) {
            View button = utilities.getChildAt(i);
            button.setNextFocusUpId(play.getId());
            button.setOnFocusChangeListener((v, focused) -> {
                if (companion && !focused) utilities.post(() -> {
                    if (companion && !utilities.hasFocus()) utilities.setVisibility(GONE);
                });
            });
        }
        for (int i = 0; i < controls.getChildCount(); i++) {
            View button = controls.getChildAt(i);
            button.setNextFocusUpId(seek.getId());
            button.setNextFocusDownId(toggle.getId());
            button.setOnKeyListener((v, key, event) -> {
                if (!companion || key != KeyEvent.KEYCODE_DPAD_DOWN || event.getAction() != KeyEvent.ACTION_DOWN)
                    return false;
                utilities.setVisibility(VISIBLE);
                toggle.requestFocus();
                return true;
            });
        }
        seek.setNextFocusDownId(play.getId());
        artist.setNextFocusDownId(seek.getId());
        album.setNextFocusDownId(seek.getId());
    }

    private int dp(int n) { return NativeUi.dp(tv, n); }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(tv);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LayoutParams at(int x, int y, int w, int h) {
        LayoutParams p = new LayoutParams(dp(w), dp(h), Gravity.TOP | Gravity.START);
        p.setMarginStart(dp(x));
        p.topMargin = dp(y);
        return p;
    }

    private LinearLayout.LayoutParams line(int height) {
        return new LinearLayout.LayoutParams(-1, height < 0 ? height : dp(height));
    }

    void credits(boolean hasArtist, boolean hasAlbum) {
        boolean both = hasArtist && hasAlbum;
        artist.compact(companion, both);
        album.compact(companion, both);
        dot.setVisibility(both ? VISIBLE : GONE);
        credits.setVisibility(hasArtist || hasAlbum ? VISIBLE : GONE);
        seek.setNextFocusUpId(hasArtist ? artist.getId() : hasAlbum ? album.getId() : NO_ID);
    }

    void render(boolean words, boolean video, boolean fullscreen, String song) {
        int next = fullscreen ? 4 : (words ? 2 : 0) + (video ? 1 : 0);
        boolean changed = next != mode;
        if (changed || !song.contentEquals(title.getText())) {
            boolean longer = song.length() > 14;
            int units = words ? (longer ? 20 : 25) : !tv.largeType ? 32 : longer ? 37 : 55;
            NativeUi.size(title, units);
            title.setText(song);
        }
        if (!changed) return;
        mode = next;
        companion = words;
        boolean focusPlayer = !fullscreen && (utilities.hasFocus() && words || lyrics.hasFocus() && !words
                || !video && videoTools.hasFocus());
        details.setVisibility(fullscreen ? GONE : VISIBLE);
        videoTools.setVisibility(video && !fullscreen ? VISIBLE : GONE);
        vinyl.setVisibility(video || words || fullscreen ? GONE : VISIBLE);
        utilities.setVisibility(words || fullscreen ? GONE : VISIBLE);
        lyrics.setVisibility(words && !fullscreen ? VISIBLE : GONE);
        stage.setElevation(video || fullscreen ? 0 : dp(words ? 10 : 16));
        if (fullscreen) {
            stage.setLayoutParams(new LayoutParams(-1, -1));
            return;
        }
        if (words) {
            stage.setLayoutParams(video ? at(60, 12, 284, 160) : at(110, 30, 184, 184));
            videoTools.setLayoutParams(at(60, 174, 284, 40));
            details.setLayoutParams(at(60, 221, 284, 176));
            utilities.setLayoutParams(at(40, 403, 324, 42));
        } else {
            stage.setLayoutParams(video ? at(46, 65, 434, 244) : at(56, 39, 336, 336));
            videoTools.setLayoutParams(at(46, 321, 434, 44));
            details.setLayoutParams(at(524, 5, 380, 360));
            utilities.setLayoutParams(at(524, 340, 380, 44));
        }
        state.setVisibility(words ? GONE : VISIBLE);
        title.setGravity((words ? Gravity.CENTER_HORIZONTAL : Gravity.START) | Gravity.CENTER_VERTICAL);
        title.setMaxLines(words ? 1 : 2);
        title.setMinHeight(dp(words ? 36 : 72));
        title.setLayoutParams(line(words ? 36 : -2));
        credits.setGravity((words ? Gravity.CENTER_HORIZONTAL : Gravity.START) | Gravity.CENTER_VERTICAL);
        credits.setTranslationX(words ? 0 : -dp(6));
        credits.setLayoutParams(line(words ? 28 : 36));
        LinearLayout.LayoutParams timeline = line(words ? 26 : 32);
        timeline.topMargin = dp(words ? 9 : 25);
        seek.setLayoutParams(timeline);
        for (int i = 0; i < times.getChildCount(); i++)
            NativeUi.size((TextView) times.getChildAt(i), !tv.largeType ? 11 : words ? 12 : 13);
        LinearLayout.LayoutParams buttons = line(words ? 60 : 74);
        buttons.topMargin = dp(words ? 0 : 5);
        controls.setLayoutParams(buttons);
        boolean quiet = tv.quietButtons != null;
        int playSize = words ? 57 : quiet ? 60 : 68;
        int sideSize = quiet && !words ? 40 : NativeUi.ICON_SIZE;
        // Split the remaining pixels after scaling so rounding can't clip Repeat.
        int sideButtons = controls.getChildCount() - 1;
        int gap = words ? dp(17) : (details.getLayoutParams().width - dp(playSize)) / sideButtons - dp(sideSize);
        for (int i = 0; i < controls.getChildCount(); i++) {
            Button b = (Button) controls.getChildAt(i);
            boolean skip = i == 1 || i == 5;
            b.setVisibility(words && skip ? GONE : VISIBLE);
            int width = b == play ? playSize : sideSize;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(width), dp(width));
            if (i > 0) p.setMarginStart(gap);
            b.setLayoutParams(p);
            if (skip) NativeUi.size(b, quiet ? 14 : 15);
            else {
                int edge = b == play ? (words ? 20 : 26) : (words ? 18 : 22);
                int inset = (dp(width) - dp(edge)) / 2;
                b.setPadding(inset, 0, inset, 0);
                Drawable icon = NativeUi.startIcon(b);
                icon.setBounds(0, 0, dp(edge), dp(edge));
                NativeUi.setStartIcon(b, icon);
            }
        }
        credits(artist.getVisibility() == VISIBLE, album.getVisibility() == VISIBLE);
        if (focusPlayer) play.requestFocus();
    }
}
