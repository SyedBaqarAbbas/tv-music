package dev.ytmusictv.nativeapp.ui;

import dev.ytmusictv.nativeapp.model.NativeArtistPage;
import dev.ytmusictv.nativeapp.model.NativeCollection;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider.ArtistOverview;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider.Callback;

/** One public artist page per player. All state and callbacks run on the activity thread. */
final class PlayingArtist implements AutoCloseable {
    private final NativeMusicProvider catalogue;
    private final Runnable changed;
    private String recording = "", artistId = "";
    private NativeTrack linked;
    private NativeArtistPage page;
    private ArtistOverview releases;
    private enum Request { NONE, LINKS, OVERVIEW, RELEASES }
    private Request pending = Request.NONE;
    private boolean playing;
    private Callback<NativeTrack> linkOpened;
    private Callback<NativeArtistPage> opened;

    PlayingArtist(NativeMusicProvider catalogue, Runnable changed) {
        this.catalogue = catalogue;
        this.changed = changed;
    }

    NativeTrack linksFor(NativeTrack song) {
        return linked != null && song.videoId.equals(linked.videoId) ? linked : null;
    }

    boolean joinLinks(NativeTrack song, Callback<NativeTrack> callback) {
        if (pending != Request.LINKS || !recording.equals(song.videoId)) return false;
        linkOpened = callback;
        return true;
    }

    void leaveLink() { linkOpened = null; }

    NativeCollection portraitFor(NativeCollection credit) {
        if (credit == null || page == null || !credit.id.equals(page.artist.id)
                || page.artist.thumbnailUrl.isEmpty()) return credit;
        return page.artist;
    }

    void prepare(NativeTrack song, boolean running) {
        // An explicit open takes priority over speculation for a new queue entry.
        if (opened != null) return;
        // Retry a failed first look on playback start, never on every player update.
        if (running && !playing && pending == Request.NONE) clearFailedLookups();
        playing = running;
        if (song == null || song.artist.isEmpty()) {
            stop();
            return;
        }
        if (song.artistId.isEmpty()) {
            // Imports and old queues may have only a recording ID. Never guess from the name.
            if (song.videoId.equals(recording)) {
                if (linked != null && !linked.artistId.isEmpty()) preparePage(linked);
                return;
            }
            stop();
            recording = song.videoId;
            linked = null;
            pending = Request.LINKS;
            catalogue.recordingLinks(song, new Callback<NativeTrack>() {
                @Override public void onSuccess(NativeTrack result) {
                    pending = Request.NONE;
                    linked = result;
                    if (!result.artistId.isEmpty()) preparePage(result);
                    changed.run();
                    if (linkOpened != null) linkOpened.onSuccess(result);
                    linkOpened = null;
                }
                @Override public void onError(String message) {
                    pending = Request.NONE;
                    if (linkOpened != null) linkOpened.onError(message);
                    linkOpened = null;
                }
            });
            return;
        }
        if (pending == Request.LINKS) stop();
        recording = "";
        linked = null;
        preparePage(song);
    }

    private void preparePage(NativeTrack song) {
        if (song.artistId.equals(artistId)) {
            if (playing) expand();
            return;
        }
        artistId = song.artistId;
        page = null;
        releases = null;
        pending = Request.OVERVIEW;
        NativeCollection artist = NowPlayingLink.target(song, NativeCollection.Kind.ARTIST, null);
        catalogue.artistOverview(artist, new Callback<ArtistOverview>() {
            @Override public void onSuccess(ArtistOverview result) {
                pending = Request.NONE;
                page = result.page;
                releases = result.hasMore() ? result : null;
                changed.run();
                if (releases == null) finish();
                else if (playing || opened != null) expand();
            }
            @Override public void onError(String message) {
                pending = Request.NONE;
                Callback<NativeArtistPage> callback = opened;
                opened = null;
                if (callback != null) callback.onError(message);
            }
        });
    }

    private void expand() {
        if (pending != Request.NONE || releases == null) return;
        pending = Request.RELEASES;
        catalogue.artistReleases(releases, new Callback<NativeArtistPage>() {
            @Override public void onSuccess(NativeArtistPage result) { page = result; finish(); }
            // The first response already contains the songs, portrait and initial releases.
            @Override public void onError(String message) { finish(); }
        });
    }

    private void finish() {
        pending = Request.NONE;
        releases = null;
        Callback<NativeArtistPage> callback = opened;
        opened = null;
        if (callback != null) callback.onSuccess(page);
    }

    /** Join a matching request or return the completed page. A failed preload can be retried normally. */
    boolean open(String id, Callback<NativeArtistPage> callback) {
        if (!id.equals(artistId) || pending == Request.LINKS || (pending == Request.NONE && page == null)) return false;
        if (pending != Request.NONE || releases != null) {
            opened = callback;
            expand();
        } else callback.onSuccess(page);
        return true;
    }

    void remember(NativeArtistPage loaded) {
        if (loaded.artist == null || pending == Request.LINKS
                || (!artistId.isEmpty() && !artistId.equals(loaded.artist.id))) return;
        if (pending != Request.NONE) catalogue.cancelPending();
        artistId = loaded.artist.id;
        page = loaded;
        pending = Request.NONE;
        releases = null;
        opened = null;
    }

    void leavePage() { opened = null; }

    void stop() {
        if (opened != null) return;
        if (pending != Request.NONE) catalogue.cancelPending();
        pending = Request.NONE;
        linkOpened = null;
        clearFailedLookups();
    }

    private void clearFailedLookups() {
        if (linked == null) recording = "";
        if (page == null) artistId = "";
    }

    @Override public void close() { catalogue.close(); }
}
