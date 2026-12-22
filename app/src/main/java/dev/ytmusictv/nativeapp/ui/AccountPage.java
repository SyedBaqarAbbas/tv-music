package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import dev.ytmusictv.R;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider.AccountProfile;
import java.util.List;
import java.util.function.Consumer;

/** TV-only profile. The phone remote's optional playlist account is separate. */
final class AccountPage {
    enum State {
        CHECKING, SIGNED_OUT, EXPIRED, CONNECTED, UNAVAILABLE;
        boolean signedIn(AccountProfile profile) {
            return this == CONNECTED || this == UNAVAILABLE && profile != null
                    && (!profile.name.isEmpty() || !profile.handle.isEmpty());
        }
    }
    enum Action { SIGN_IN, REFRESH, HOME, LIBRARY, SEARCH, PHONES, SETTINGS }

    final LinearLayout root;
    final Button signIn;
    private final Context context;
    private final NativeArtworkView.Loader covers;
    private final Consumer<Action> action;
    private final Consumer<NativeTrack> play, options;
    private final NativeArtworkView photo;
    private final ImageView guest;
    private final View dot;
    private final TextView status, title, detail, likedTitle, hint;
    private final Button refresh, viewAll, find;
    private final SongRow[] songs = new SongRow[3];

    AccountPage(Context context, NativeArtworkView.Loader covers, Consumer<Action> action,
            Consumer<NativeTrack> play, Consumer<NativeTrack> options) {
        this.context = context;
        this.covers = covers;
        this.action = action;
        this.play = play;
        this.options = options;
        root = column();
        LinearLayout header = row();
        header.addView(heading("Account", 22), fill());
        Button home = button("Home", R.drawable.ic_home, Action.HOME);
        NativeUi.chip(home);
        header.addView(home, box(-2, 30));
        root.addView(header, box(-1, 40));
        space(root, 0, 10);

        LinearLayout banner = row();
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff151b2b, 0xff172541, 0xff25438a});
        background.setCornerRadius(dp(14));
        banner.setBackground(background);
        banner.setClipToOutline(true);
        banner.setPadding(dp(24), 0, 0, 0);
        FrameLayout avatar = new FrameLayout(context);
        avatar.setBackground(NativeUi.shape(context, 0xff263b61, 60, 0xff4c628b));
        guest = icon(R.drawable.ic_account);
        avatar.addView(guest, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER));
        photo = new NativeArtworkView(context, covers, 208, 60);
        avatar.addView(photo, new FrameLayout.LayoutParams(dp(98), dp(98), Gravity.CENTER));
        banner.addView(avatar, box(104, 104));
        space(banner, 22, 0);

        LinearLayout identity = column();
        LinearLayout badge = row();
        dot = new View(context);
        badge.addView(dot, box(7, 7));
        space(badge, 7, 0);
        status = NativeUi.line(context, "", 12, 0xffcddafa);
        badge.addView(status, fill());
        identity.addView(badge, box(-1, 18));
        title = heading("", 26);
        identity.addView(title, box(-1, 37));
        detail = NativeUi.line(context, "", 13, 0xffbfcae2);
        identity.addView(detail, box(-1, 20));
        space(identity, 0, 14);
        LinearLayout actions = row();
        signIn = button("Sign in", R.drawable.ic_account, Action.SIGN_IN);
        NativeUi.focusable(signIn, 0xfff1f5ff, 0xffffffff, 22, 0);
        signIn.setTextColor(0xff111521);
        signIn.setCompoundDrawableTintList(ColorStateList.valueOf(0xff111521));
        actions.addView(signIn, box(-2, 36));
        space(actions, 10, 0);
        refresh = button("Refresh library", R.drawable.ic_refresh, Action.REFRESH);
        NativeUi.focusable(refresh, 0x1affffff, 0xff293f6a, 22, 0x44ffffff);
        actions.addView(refresh, box(-2, 36));
        signIn.setNextFocusUpId(home.getId());
        refresh.setNextFocusUpId(home.getId());
        home.setNextFocusDownId(refresh.getId());
        identity.addView(actions, box(-1, 38));
        banner.addView(identity, fill());
        ImageView record = icon(R.drawable.account_record);
        record.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        banner.addView(record, box(200, 164));
        root.addView(banner, box(-1, 164));
        space(root, 0, 10);

        LinearLayout lower = row();
        LinearLayout likes = column(), devices = column();
        likes.setGravity(Gravity.TOP);
        devices.setGravity(Gravity.TOP);
        LinearLayout likedHeader = row();
        likedTitle = heading("Liked songs", 16);
        likedHeader.addView(likedTitle, fill());
        viewAll = button("View all", R.drawable.ic_expand, Action.LIBRARY);
        NativeUi.chip(viewAll);
        likedHeader.addView(viewAll, box(-2, 28));
        likes.addView(likedHeader, box(-1, 42));
        for (int i = 0; i < songs.length; i++) {
            songs[i] = new SongRow();
            likes.addView(songs[i].view, box(-1, 46));
        }
        hint = NativeUi.text(context, "", 13, 0xffb0b3be);
        hint.setMaxLines(3);
        likes.addView(hint, box(-1, 66));
        find = button("Find music", R.drawable.ic_search, Action.SEARCH);
        find.setNextFocusUpId(signIn.getId());
        viewAll.setNextFocusUpId(refresh.getId());
        songs[0].view.setId(View.generateViewId());
        likes.addView(find, box(-2, 34));
        devices.addView(heading("On this TV", 16), box(-1, 42));
        devices.addView(shortcut(R.drawable.ic_remote, "Phone remote", "Pair a phone or manage access", Action.PHONES), box(-1, 63));
        space(devices, 0, 10);
        devices.addView(shortcut(R.drawable.ic_preferences, "Playback settings", "Audio and saved queue", Action.SETTINGS), box(-1, 63));
        lower.addView(likes, new LinearLayout.LayoutParams(0, -1, 1.25f));
        space(lower, 32, 0);
        lower.addView(devices, fill());
        root.addView(lower, new LinearLayout.LayoutParams(-1, 0, 1));
        bind(State.CHECKING, null, java.util.Collections.emptyList());
    }

    void bind(State state, AccountProfile profile, List<NativeTrack> tracks) {
        boolean hadFocus = root.hasFocus();
        boolean signedIn = state.signedIn(profile);
        boolean offline = state == State.UNAVAILABLE;
        boolean checking = state == State.CHECKING;
        String name = signedIn && profile != null ? profile.name : "";
        String handle = signedIn && profile != null ? profile.handle : "";
        String portrait = signedIn && profile != null ? profile.photo : "";
        dot.setBackground(NativeUi.shape(context, signedIn ? 0xff6ce4b4 : offline || state == State.EXPIRED
                ? 0xffffbf78 : 0xff9fbfff, 4, 0));
        photo.load(portrait);
        photo.setVisibility(portrait.isEmpty() ? View.GONE : View.VISIBLE);
        guest.setVisibility(portrait.isEmpty() ? View.VISIBLE : View.GONE);
        status.setText(offline && signedIn ? "Signed in · Library unavailable" : signedIn ? "Signed in"
                : checking ? "Checking account" : offline ? "Connection issue"
                : state == State.EXPIRED ? "Sign-in required" : "Signed out");
        signIn.setText(signedIn ? "Switch account" : state == State.EXPIRED ? "Sign in again" : "Sign in");
        NativeUi.icon(signIn, signedIn ? R.drawable.ic_switch_account : R.drawable.ic_account, 15, 7);
        refresh.setText(checking ? "Refreshing…" : offline ? "Try again" : signedIn ? "Refresh library" : "Check sign-in");
        if (signedIn) {
            title.setText(!name.isEmpty() ? name : !handle.isEmpty() ? handle : "YouTube Music");
            detail.setText(!name.isEmpty() && !handle.isEmpty() ? handle + "  ·  YouTube Music"
                    : name.isEmpty() && handle.isEmpty() ? "Your library is connected on this TV." : "YouTube Music");
        } else {
            title.setText(offline ? "Unable to sync" : state == State.EXPIRED ? "Reconnect your library"
                    : checking ? "YouTube Music" : "Your music on TV");
            detail.setText(offline ? "Check your connection and try again." : checking ? "Loading your library…"
                    : "Sign in to see your YouTube Music library.");
        }
        int count = signedIn || offline ? tracks.size() : 0;
        likedTitle.setText(count == 0 ? "Liked songs" : offline ? "Liked songs  ·  Last sync" : "Liked songs  ·  " + count + " loaded");
        viewAll.setVisibility(count > songs.length ? View.VISIBLE : View.GONE);
        for (int i = 0; i < songs.length; i++) songs[i].bind(i < count ? tracks.get(i) : null);
        hint.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        find.setVisibility(count == 0 && !checking ? View.VISIBLE : View.GONE);
        // The guest action sits below the hint. Spatial navigation alone skips it for the right column.
        int first = checking ? View.NO_ID : count > 0 ? songs[0].view.getId() : find.getId();
        signIn.setNextFocusDownId(first);
        refresh.setNextFocusDownId(count > songs.length ? viewAll.getId() : first);
        songs[0].view.setNextFocusUpId(count > songs.length ? viewAll.getId() : signIn.getId());
        hint.setText(checking ? "Checking for liked songs…"
                : offline ? "Your liked songs are unavailable. You can retry the sync or search for music."
                : signedIn ? "Like a song in YouTube Music, then refresh your library to see it here."
                : "You can search and play as a guest. Sign in to bring your liked songs to this TV.");
        if (hadFocus && !root.hasFocus()) signIn.requestFocus();
    }

    private final class SongRow {
        final LinearLayout view = row();
        final NativeArtworkView cover = new NativeArtworkView(context, covers, 96, 5);
        final TextView name = heading("", 13), artist = NativeUi.line(context, "", 11, 0xffb0b3be);
        NativeTrack track;
        SongRow() {
            NativeUi.focusable(view, 0, NativeUi.TINT, 9, 0);
            view.setPadding(dp(6), 0, dp(10), 0);
            view.addView(cover, box(34, 34));
            space(view, 11, 0);
            view.addView(labels(name, artist), fill());
            view.addView(icon(R.drawable.ic_play), box(15, 15));
            view.setOnClickListener(v -> { if (track != null) play.accept(track); });
            view.setOnLongClickListener(v -> { if (track != null) options.accept(track); return true; });
            // Some remotes deliver a flagged repeat before Android's long-click timer fires.
            // Clear the pending click so releasing OK cannot start playback as well.
            view.setOnKeyListener((v, key, event) -> {
                if ((key != KeyEvent.KEYCODE_DPAD_CENTER && key != KeyEvent.KEYCODE_ENTER)
                        || event.getAction() != KeyEvent.ACTION_DOWN || !event.isLongPress()
                        || !v.isPressed()) return false;
                v.cancelLongPress();
                v.setPressed(false);
                return v.performLongClick();
            });
        }
        void bind(NativeTrack value) {
            track = value;
            view.setVisibility(track == null ? View.GONE : View.VISIBLE);
            cover.load(track == null ? "" : track.thumbnailUrl);
            name.setText(track == null ? "" : track.title);
            artist.setText(track == null ? "" : track.artist);
        }
    }

    private View shortcut(int drawable, String title, String subtitle, Action target) {
        LinearLayout view = row();
        view.setPadding(dp(14), 0, dp(12), 0);
        NativeUi.focusable(view, NativeUi.PANEL, NativeUi.TINT, 11, NativeUi.LINE);
        view.addView(icon(drawable), box(21, 21));
        space(view, 12, 0);
        view.addView(labels(heading(title, 14), NativeUi.line(context, subtitle, 11, 0xffb0b3be)), fill());
        view.addView(icon(R.drawable.ic_expand), box(16, 16));
        view.setOnClickListener(v -> action.accept(target));
        return view;
    }

    private int dp(int units) { return NativeUi.dp(context, units); }
    private LinearLayout.LayoutParams box(int w, int h) {
        return new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h));
    }
    private LinearLayout.LayoutParams fill() { return new LinearLayout.LayoutParams(0, -1, 1); }
    private LinearLayout column() {
        LinearLayout v = new LinearLayout(context);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    private LinearLayout row() {
        LinearLayout v = new LinearLayout(context);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setBaselineAligned(false);
        return v;
    }
    private LinearLayout labels(TextView title, TextView detail) {
        LinearLayout v = column();
        v.addView(title, box(-1, -2));
        space(v, 0, 3);
        v.addView(detail, box(-1, -2));
        return v;
    }
    private void space(LinearLayout parent, int w, int h) { parent.addView(new View(context), box(w, h)); }
    private TextView heading(String title, int size) {
        TextView label = NativeUi.line(context, title, size, NativeUi.INK);
        NativeUi.heading(label);
        return label;
    }
    private ImageView icon(int drawable) {
        ImageView image = new ImageView(context);
        image.setImageResource(drawable);
        return image;
    }
    private Button button(String text, int drawable, Action target) {
        Button button = NativeUi.button(context, text, () -> action.accept(target));
        NativeUi.icon(button, drawable, 15, 7);
        return button;
    }
}
