package dev.ytmusictv.nativeapp.ui;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.media3.common.Player;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.MusicHttpShadow;
import java.time.Duration;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi", shadows = MusicHttpShadow.class)
public class QuietButtonsTest {
    private final ThemeStore prefs = new ThemeStore(RuntimeEnvironment.getApplication());

    private void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(160));
    }

    private void checkFocus(Button button, int accent, int onAccent) {
        assertTrue(button.isShown());
        assertTrue(button.requestFocusFromTouch());
        idle();
        GradientDrawable fill = (GradientDrawable) button.getBackground().getCurrent();
        assertTrue(fill.getCornerRadius() >= button.getHeight() / 2f);
        assertEquals(accent, fill.getColor().getDefaultColor());
        assertEquals(onAccent, button.getCurrentTextColor());
        if (NativeUi.startIcon(button) != null) {
            assertEquals(onAccent, button.getCompoundDrawableTintList()
                    .getColorForState(button.getDrawableState(), 0));
        }
    }

    @Test public void selectedControlsKeepTheirIconsWhenTheAlbumChanges() {
        assertTrue(prefs.sleek());
        assertTrue(prefs.quietButtons());
        assertTrue(prefs.large());
        assertSame(TvTheme.DYNAMIC, prefs.active());
        assertSame(TvTheme.Face.INTER, prefs.face());
        var host = Robolectric.buildActivity(NativeTvActivity.class).create().visible().windowFocusChanged(true);
        NativeTvActivity app = host.get();
        try {
            NativeTrack song = new NativeTrack("test_song", "Afterglow", "Northline", "", 238, "", false);
            List<NativeTrack> library = getField(app, "library");
            library.add(song);
            setField(app, "playing", song);
            Bundle snapshot = new Bundle();
            snapshot.putInt("repeat", Player.REPEAT_MODE_ONE);
            callInstanceMethod(app, "applySnapshot", ClassParameter.from(Bundle.class, snapshot));
            idle();
            Button hero = getField(app, "heroPlay");
            hero.performClick();
            idle();
            Button play = getField(app, "play");
            Button repeat = getField(app, "nowRepeat");
            Button heart = getField(app, "heart");
            Button lyrics = getField(app, "lyricsButton");
            assertSame(lyrics, play.focusSearch(View.FOCUS_DOWN));
            assertTrue(heart.isSelected());
            assertTrue(repeat.isSelected());
            CoverBackdrop background = getField(app, "coverBackdrop");
            for (int color : new int[]{Color.RED, Color.BLUE}) {
                background.transitionTo(color);
                background.finish();
                int accent = CoverColors.accent(color);
                checkFocus(repeat, accent, app.theme.onAccent);
                checkFocus(play, accent, app.theme.onAccent);
                assertEquals(accent, repeat.getCurrentTextColor());
                checkFocus(heart, accent, app.theme.onAccent);
                checkFocus(lyrics, accent, app.theme.onAccent);
            }
        } finally { host.destroy(); }
    }

    @Test public void classicKeepsCustomContrastAndDefaultReturnsAfterRestart() {
        prefs.setSleek(false);
        int[] roles = TvTheme.EMBER.roles();
        roles[0] = 0xff492051;
        prefs.save("Quiet", roles, TvTheme.Face.FRAUNCES, false, null);
        prefs.setQuietButtons(true);
        var host = Robolectric.buildActivity(NativeTvActivity.class).create().visible().windowFocusChanged(true);
        try {
            NativeTvActivity app = host.get();
            assertFalse(app.sleek);
            assertSame(TvTheme.Face.FRAUNCES, app.face);
            Button play = getField(app, "heroPlay");
            checkFocus(play, roles[0], Color.WHITE);
            assertEquals("Quiet", prefs.active().name);
            AppearanceDialog dialog = new AppearanceDialog(app, prefs, () -> {});
            dialog.show();
            idle();
            Button accent = ((Button[]) getField(dialog, "fields"))[0];
            TextView hex = ((TextView[]) getField(dialog, "codes"))[0];
            assertTrue(accent.requestFocusFromTouch());
            idle();
            assertTrue(hex.isShown() && hex.getZ() >= accent.getZ());
            assertEquals("#492051", hex.getText().toString());
            assertEquals(Color.WHITE, hex.getCurrentTextColor());
            assertNull(accent.getCompoundDrawableTintList());
            dialog.dismiss();
            prefs.setQuietButtons(false);
        } finally { host.destroy(); }
        var reopened = Robolectric.buildActivity(NativeTvActivity.class).create().visible();
        try {
            assertNull(reopened.get().quietButtons);
            assertEquals(roles[0], reopened.get().theme.accent);
        } finally { reopened.destroy(); }
    }
}
