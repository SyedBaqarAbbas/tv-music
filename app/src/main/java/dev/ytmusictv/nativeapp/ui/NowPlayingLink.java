package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import dev.ytmusictv.R;
import dev.ytmusictv.nativeapp.model.NativeCollection;
import dev.ytmusictv.nativeapp.model.NativeTrack;

/** A single D-pad stop, including the cover, credit and disclosure arrow. */
final class NowPlayingLink extends LinearLayout {
    private final String label;
    private final TextView name;
    private final NativeArtworkView image;
    private final ImageView profile;
    private final boolean inline;
    private boolean placeholder;

    NowPlayingLink(Context context, NativeArtworkView.Loader covers, boolean artist, Runnable open) {
        super(context);
        setId(View.generateViewId());
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(12), 0, dp(12), 0);
        TvTheme theme = NativeUi.theme(context);
        inline = context instanceof NativeTvActivity && ((NativeTvActivity) context).sleek;
        NativeUi.focusable(this, theme.panel, theme.tint, 11, theme.line);
        setOnClickListener(v -> open.run());
        label = artist ? "Artist" : "Album";
        profile = artist ? new ImageView(context) : null;
        if (profile != null) {
            profile.setImageResource(R.drawable.ic_account);
            profile.setColorFilter(theme.ink);
            profile.setBackground(NativeUi.shape(context, theme.card, 24, 0));
            int inset = dp(9);
            profile.setPadding(inset, inset, inset, inset);
            addView(profile, new LayoutParams(dp(40), dp(40)));
        }
        image = new NativeArtworkView(context, covers, 96, artist ? 24 : 5);
        addView(image, new LayoutParams(dp(40), dp(40)));
        if (inline) {
            setPadding(dp(6), 0, dp(6), 0);
            NativeUi.focusable(this, 0, theme.tint, 8, 0);
            name = NativeUi.line(context, "", 20, artist ? theme.ink : theme.muted);
            NativeUi.weight(name, artist ? 500 : 430);
            name.setLetterSpacing(-.025f);
            addView(name, new LayoutParams(-2, -1));
            setVisibility(GONE);
            return;
        }

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(VERTICAL);
        text.setPadding(dp(12), 0, dp(8), 0);
        TextView caption = NativeUi.line(context, label, 11, theme.muted);
        name = NativeUi.line(context, "", 16, theme.ink);
        NativeUi.heading(name);
        name.setPadding(0, dp(2), 0, 0);
        text.addView(caption);
        text.addView(name);
        addView(text, new LayoutParams(0, -2, 1));
        ImageView arrow = new ImageView(context);
        arrow.setImageResource(R.drawable.ic_expand);
        arrow.setColorFilter(theme.muted);
        addView(arrow, new LayoutParams(dp(18), dp(18)));
        setVisibility(GONE);
    }

    private int dp(int units) { return NativeUi.dp(getContext(), units); }

    void compact(boolean companion, boolean paired) {
        int size = companion ? 15 : NativeUi.large(getContext()) ? 20 : 16;
        NativeUi.size(name, size);
        name.setMaxWidth(dp(companion ? (paired ? 122 : 264) : (paired ? 170 : 364)));
        int edge = dp(companion ? 19 : 24);
        image.getLayoutParams().width = image.getLayoutParams().height = edge;
        if (profile != null) {
            profile.getLayoutParams().width = profile.getLayoutParams().height = edge;
            profile.setPadding(dp(3), dp(3), dp(3), dp(3));
        }
    }

    @Override protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect from) {
        super.onFocusChanged(focused, direction, from);
        if (inline) portrait();
    }

    private void portrait() {
        boolean show = !inline || hasFocus();
        if (profile != null) profile.setVisibility(show && placeholder ? VISIBLE : GONE);
        image.setVisibility(show && !placeholder ? VISIBLE : GONE);
        if (inline) name.setPadding(show ? dp(6) : 0, 0, 0, 0);
    }

    void bind(String value, String artwork) {
        if (value.isEmpty()) {
            setVisibility(GONE);
            image.load("");
            return;
        }
        if (!value.contentEquals(name.getText())) {
            name.setText(value);
            setContentDescription(label + ", " + value);
        }
        placeholder = artwork.isEmpty() && profile != null;
        portrait();
        image.load(artwork);
        setVisibility(VISIBLE);
    }

    static String albumLabel(NativeTrack track, NativeTrack resolved) {
        if (track == null) return "";
        if (!track.album.isEmpty()) return track.album;
        if (track.isVideoSource) return "";
        if (resolved != null && track.videoId.equals(resolved.videoId) && !resolved.albumId.isEmpty())
            return resolved.album;
        return track.artist.isEmpty() ? "" : "Find album";
    }

    static NativeCollection target(NativeTrack track, NativeCollection.Kind kind, NativeCollection previous) {
        if (track == null || kind == NativeCollection.Kind.PLAYLIST) return null;
        boolean artist = kind == NativeCollection.Kind.ARTIST;
        String id = artist ? track.artistId : track.albumId;
        String title = artist ? track.artist : track.album;
        if (id.isEmpty() || title.isEmpty()) return null;
        if (previous != null && previous.kind == kind && previous.id.equals(id)) return previous;
        return new NativeCollection(id, title, artist ? "" : track.artist, artist ? "" : track.thumbnailUrl, kind);
    }
}
