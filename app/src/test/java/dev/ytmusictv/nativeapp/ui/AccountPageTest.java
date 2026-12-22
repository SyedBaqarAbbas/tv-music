package dev.ytmusictv.nativeapp.ui;

import static dev.ytmusictv.nativeapp.ui.AccountPage.State.*;
import static org.junit.Assert.*;

import android.app.Activity;
import android.os.Looper;
import android.view.FocusFinder;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider.AccountProfile;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-mdpi")
public class AccountPageTest {
    private final AccountProfile channel = new AccountProfile("Northline", "@northline", "");
    private final NativeTrack song = new NativeTrack("song_id_100", "Open Skies", "Northline", "", 180, "", false);
    private final List<Object> actions = new ArrayList<>();
    private NativeArtworkView.Loader covers;
    private ActivityController<Activity> host;
    private AccountPage page;

    @Before public void create() {
        host = Robolectric.buildActivity(Activity.class).setup();
        covers = new NativeArtworkView.Loader();
        page = new AccountPage(host.get(), covers, actions::add, actions::add, t -> actions.add(t.videoId));
        host.get().setContentView(page.root);
    }
    @After public void close() {
        covers.close();
        host.destroy();
    }
    private void layout(int width) {
        page.root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(418, View.MeasureSpec.EXACTLY));
        page.root.layout(0, 0, width, 418);
    }
    private TextView find(View view, String text) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView label && label.getText().toString().startsWith(text)) return label;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            TextView match = find(group.getChildAt(i), text);
            if (match != null) return match;
        }
        return null;
    }
    private TextView label(String text) {
        TextView match = find(page.root, text);
        assertNotNull(text, match);
        return match;
    }
    private View control(String text) {
        View view = label(text);
        while (!view.isClickable()) view = (View) view.getParent();
        return view;
    }
    private int top(String text) {
        int[] xy = new int[2];
        label(text).getLocationInWindow(xy);
        return xy[1];
    }

    @Test public void refreshAndSessionChangesCannotLeaveAnotherChannelsProfileOnScreen() {
        page.bind(CONNECTED, channel, List.of(song));
        label("Northline"); label("@northline"); label("Switch account");
        for (var state : List.of(CHECKING, SIGNED_OUT, EXPIRED)) {
            page.bind(state, channel, List.of(song));
            assertNull(find(page.root, "@northline"));
            assertNull(find(page.root, "Northline"));
            assertNull(find(page.root, "Open Skies"));
        }
        label("Sign in again");
        page.bind(SIGNED_OUT, null, List.of());
        label("Signed out");
        page.signIn.performClick();
        control("Find music").performClick();
        assertEquals(List.of(AccountPage.Action.SIGN_IN, AccountPage.Action.SEARCH), actions);
    }

    @Test public void emptyLibraryAndMissingProfileAreDifferentFromFailedRefresh() {
        page.bind(CONNECTED, null, List.of());
        label("Signed in"); label("YouTube Music"); label("Like a song");
        page.bind(UNAVAILABLE, null, List.of(song));
        label("Connection issue"); label("Open Skies"); label("Try again");
        assertNull(find(page.root, "Signed out"));
        control("Try again").performClick();
        assertEquals(List.of(AccountPage.Action.REFRESH), actions);
    }

    @Test public void aConfirmedChannelCanStillSwitchAccountsDuringALibraryOutage() {
        page.bind(UNAVAILABLE, channel, List.of());
        label("Signed in · Library unavailable");
        label("@northline"); label("Switch account"); label("Try again");
        label("Your liked songs are unavailable");
        assertNull(find(page.root, "Like a song"));
        page.bind(UNAVAILABLE, new AccountProfile("", "", ""), List.of());
        assertNull(find(page.root, "Switch account"));
        label("Connection issue");
    }

    @Test public void longPressRepeatOpensActionsWithoutPlayingOnRelease() {
        page.bind(CONNECTED, channel, List.of(song));
        layout(698);
        View liked = control("Open Skies");
        int ok = KeyEvent.KEYCODE_DPAD_CENTER;
        liked.requestFocus();
        KeyEvent down = new KeyEvent(KeyEvent.ACTION_DOWN, ok);
        liked.dispatchKeyEvent(down);
        liked.dispatchKeyEvent(KeyEvent.changeTimeRepeat(down, down.getEventTime(), 1, KeyEvent.FLAG_LONG_PRESS));
        liked.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, ok));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(List.of(song.videoId), actions);
        liked.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, ok));
        liked.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, ok));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(song.videoId, song), actions);
    }

    @Test public void dpadReachesProfileSongsAndTvControlsWithEitherRailWidth() {
        FocusFinder focus = FocusFinder.getInstance();
        for (int width : new int[]{698, 844}) {
            page.bind(SIGNED_OUT, null, List.of());
            layout(width);
            assertSame(control("Find music"), focus.findNextFocus(page.root, page.signIn, View.FOCUS_DOWN));
            assertSame(page.signIn, focus.findNextFocus(page.root, control("Find music"), View.FOCUS_UP));
            page.bind(CONNECTED, channel, List.of(song));
            layout(width);
            View liked = control("Open Skies"), phone = control("Phone remote");
            assertSame(control("Refresh library"), focus.findNextFocus(page.root, page.signIn, View.FOCUS_RIGHT));
            assertSame(control("Home"), focus.findNextFocus(page.root, page.signIn, View.FOCUS_UP));
            assertSame(liked, focus.findNextFocus(page.root, page.signIn, View.FOCUS_DOWN));
            assertSame(phone, focus.findNextFocus(page.root, liked, View.FOCUS_RIGHT));
            assertSame(control("Playback settings"), focus.findNextFocus(page.root, phone, View.FOCUS_DOWN));
            page.bind(CONNECTED, channel, java.util.Collections.nCopies(4, song));
            layout(width);
            assertSame(liked, focus.findNextFocus(page.root, page.signIn, View.FOCUS_DOWN));
            assertSame(control("View all"), focus.findNextFocus(page.root, liked, View.FOCUS_UP));
            assertSame(control("View all"), focus.findNextFocus(page.root, control("Refresh library"), View.FOCUS_DOWN));
        }
    }

    @Test public void shortcutsUseTheDisplayedTrackAndAllPrimaryActionsFitBothRailWidths() {
        var next = new NativeTrack("song_id_101", "First Train", "Northline", "", 200, "", false);
        page.bind(CONNECTED, channel, List.of(song, next, song, next));
        control("First Train").performClick();
        control("First Train").performLongClick();
        control("View all").performClick();
        control("Phone remote").performClick();
        control("Playback settings").performClick();
        control("Home").performClick();
        assertEquals(List.of(next, next.videoId, AccountPage.Action.LIBRARY, AccountPage.Action.PHONES,
                AccountPage.Action.SETTINGS, AccountPage.Action.HOME), actions);
        for (int width : new int[]{698, 844}) {
            for (int count = 0; count <= 4; count++) {
                page.bind(CONNECTED, new AccountProfile("Long channel name ".repeat(7), "@music", ""),
                        java.util.Collections.nCopies(count, song));
                layout(width);
                assertEquals(top("Liked songs"), top("On this TV"));
                assertEquals(count > 3, find(page.root, "View all") != null);
                for (String text : List.of("Switch account", "Refresh library", "Home")) {
                    Button button = (Button) control(text);
                    assertTrue(button.getWidth() > 0);
                    assertEquals(0, button.getLayout().getEllipsisCount(0));
                }
            }
        }
    }
}
