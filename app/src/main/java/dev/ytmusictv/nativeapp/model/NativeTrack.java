package dev.ytmusictv.nativeapp.model;

import android.os.Bundle;

/** Catalogue identity; queue entries receive their own independent IDs. */
public final class NativeTrack {
    /** Catalogue identity is independent of whether the player renders a picture. */
    public enum Type {
        SONG(false, "Song"), MUSIC_VIDEO(true, "Music video"), UPLOAD(true, "Upload"),
        VIDEO(true, "Video"), UNKNOWN(false, "");

        public final boolean video;
        public final String label;
        Type(boolean video, String label) { this.video = video; this.label = label; }

        public static Type restore(String value, boolean legacyVideo) {
            for (Type type : values()) if (type.name().equals(value)) return type;
            return legacyVideo ? VIDEO : UNKNOWN;
        }
    }

    public final Type type;
    public final String videoId, title, artist, album, thumbnailUrl;
    /** Public catalogue links, optional on older queue entries and imports. */
    public final String artistId, albumId;
    public final int durationSeconds;
    public final boolean isVideoSource;

    public NativeTrack(String videoId, String title, String artist, String album,
            int durationSeconds, String thumbnailUrl, boolean isVideoSource) {
        this(videoId, title, artist, album, durationSeconds, thumbnailUrl, isVideoSource ? Type.VIDEO : Type.UNKNOWN);
    }

    public NativeTrack(String videoId, String title, String artist, String album,
            int durationSeconds, String thumbnailUrl, Type type) {
        this(videoId, title, artist, album, durationSeconds, thumbnailUrl, type, "", "");
    }

    public NativeTrack(String videoId, String title, String artist, String album,
            int durationSeconds, String thumbnailUrl, Type type, String artistId, String albumId) {
        this.videoId = clean(videoId, 128);
        this.artistId = browseId(artistId, "UC");
        this.albumId = browseId(albumId, "MPRE");
        this.title = clean(title, 512);
        this.artist = clean(artist, 512);
        this.album = clean(album, 512);
        this.durationSeconds = Math.max(0, durationSeconds);
        this.thumbnailUrl = clean(thumbnailUrl, 2048);
        this.type = type;
        this.isVideoSource = type.video;
    }

    public Bundle toBundle() {
        Bundle b = new Bundle();
        b.putString("videoId", videoId); b.putString("title", title);
        b.putString("artist", artist); b.putString("album", album);
        b.putInt("durationSeconds", durationSeconds); b.putString("thumbnailUrl", thumbnailUrl);
        b.putBoolean("isVideoSource", isVideoSource); b.putString("recordingType", type.name());
        if (!artistId.isEmpty()) b.putString("artistId", artistId);
        if (!albumId.isEmpty()) b.putString("albumId", albumId);
        return b;
    }

    public static NativeTrack fromBundle(Bundle b) {
        if (b == null) return null;
        NativeTrack t = new NativeTrack(b.getString("videoId", ""), b.getString("title", ""),
                b.getString("artist", ""), b.getString("album", ""),
                b.getInt("durationSeconds", 0), b.getString("thumbnailUrl", ""),
                Type.restore(b.getString("recordingType"), b.getBoolean("isVideoSource", false)),
                b.getString("artistId"), b.getString("albumId"));
        return t.videoId.isEmpty() ? null : t;
    }

    private static String browseId(String id, String prefix) {
        if (id == null || !id.startsWith(prefix) || id.length() <= prefix.length() || id.length() > 256) return "";
        for (int i = prefix.length(); i < id.length(); i++) {
            char c = id.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_' || c == '-')) return "";
        }
        return id;
    }

    private static String clean(String s, int max) {
        if (s == null) return "";
        s = s.trim(); return s.length() <= max ? s : s.substring(0, max);
    }
}
