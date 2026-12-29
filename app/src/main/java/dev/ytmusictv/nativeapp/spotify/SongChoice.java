package dev.ytmusictv.nativeapp.spotify;

import dev.ytmusictv.nativeapp.model.NativeTrack;
import java.text.Normalizer;
import java.util.*;

/** Only preselect an unambiguous recording. Preserve repeated songs in source order. */
public final class SongChoice {
    public final SpotifyApi.Song song;
    public final List<NativeTrack> matches;
    public NativeTrack selected;

    public SongChoice(SpotifyApi.Song song, List<NativeTrack> matches) {
        this.song = song;
        this.matches = new ArrayList<>(matches.subList(0, Math.min(3, matches.size())));
        String title = key(song.title), artist = key(song.artist), album = key(song.album);
        if (title.isEmpty() || artist.isEmpty()) return;
        NativeTrack single = null, release = null;
        int candidates = 0, releases = 0;
        for (NativeTrack track : this.matches) {
            if (!title.equals(key(track.title)) || !artist.equals(key(track.artist))) continue;
            single = track;
            candidates++;
            if (!album.isEmpty() && album.equals(key(track.album))) {
                release = track;
                releases++;
            }
        }
        selected = releases == 1 ? release : candidates == 1 ? single : null;
    }

    private static String key(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Z}\\s\\p{P}]+", " ").trim();
    }
}
