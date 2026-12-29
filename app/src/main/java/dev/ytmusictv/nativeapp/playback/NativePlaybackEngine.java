package dev.ytmusictv.nativeapp.playback;

import static dev.ytmusictv.nativeapp.playback.PlaybackDiagnostics.Event.*;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy;
import dev.ytmusictv.nativeapp.InstallDefaults;
import dev.ytmusictv.nativeapp.model.NativeStreamResolver;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.model.PlaybackSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Single application-thread queue writer; Media3's live playlist is authoritative. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
public final class NativePlaybackEngine implements AutoCloseable {
    private static final ExoPlayer.PreloadConfiguration NEXT_AUDIO = new ExoPlayer.PreloadConfiguration(3_000_000L);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context context;
    private static final String VIDEO_UNAVAILABLE = "Video unavailable for this recording. Staying in audio mode.";
    private final ThreadPoolExecutor resolutions = new ThreadPoolExecutor(1, 1, 15,
            TimeUnit.SECONDS, new ArrayBlockingQueue<>(2), new ThreadPoolExecutor.AbortPolicy());
    private final QueueCheckpoint storage;
    private final PlaybackDiagnostics diagnostics;
    private final PlaybackPreloader preloader;
    private final PlaybackWaveform waveform = new PlaybackWaveform();
    private boolean waveformVisible;
    private boolean browsing;
    private List<NativeTrack> searchResults = Collections.emptyList();
    private NativeTrack focusedResult, phoneFocus;
    private List<NativeTrack> phoneResults = Collections.emptyList();
    private final Map<String, NativeTrack> tracks = new HashMap<>();
    private final Random random = new Random();
    public final ExoPlayer player;
    private List<String> traversal = new ArrayList<>();
    private boolean shuffle, background, foreground, closed;
    private boolean videoVisible, startingItem;
    private boolean video;
    private volatile int videoQuality;
    private volatile long sourceEpoch;
    private String error = "";
    private final StreamRecovery recovery = new StreamRecovery();
    private Runnable changed = () -> { };
    private ArrayList<Bundle> undoEntries;
    private long undoExpires;
    private long undoNumber;
    private long remoteGeneration;
    public long remoteGeneration() { checkThread(); return remoteGeneration; }
    private boolean notificationPending;
    private boolean checkpointPending;
    private final Runnable checkpointFlush = () -> { checkpointPending = false; checkpoint(); };

    private final Runnable checkpointTick = new Runnable() {
        @Override public void run() {
            if (closed || !player.isPlaying()) return;
            checkpoint(); main.postDelayed(this, 30_000);
        }
    };

    public NativePlaybackEngine(Context context, NativeStreamResolver resolver) {
        this.context = context.getApplicationContext();
        boolean debug = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        storage = new QueueCheckpoint(context);
        diagnostics = new PlaybackDiagnostics(this.context);
        preloader = new PlaybackPreloader(resolver, debug);
        resolutions.allowCoreThreadTimeOut(true);
        MediaSource.Factory sources = new MediaSource.Factory() {
            @Override public MediaSource.Factory setDrmSessionManagerProvider(DrmSessionManagerProvider ignored) { return this; }
            @Override public MediaSource.Factory setLoadErrorHandlingPolicy(LoadErrorHandlingPolicy ignored) { return this; }
            @Override public int[] getSupportedTypes() { return new int[] {C.CONTENT_TYPE_OTHER, C.CONTENT_TYPE_DASH, C.CONTENT_TYPE_HLS}; }
            @Override public MediaSource createMediaSource(MediaItem item) {
                NativeTrack track = NativeTrack.fromBundle(item.mediaMetadata.extras);
                if (track == null) throw new IllegalArgumentException("Queue entry has no track metadata");
                long epoch = sourceEpoch;
                MediaSource picture = new OptionalVideoSource(item,
                        () -> new ResolvingMediaSource(NativePlaybackEngine.this.context, item, resolutions,
                                () -> preloader.resolvePicture(track, videoQuality), null, preloader, diagnostics, null),
                        reason -> main.post(() -> {
                            if (closed || epoch != sourceEpoch || !video || !item.mediaId.equals(currentId())) return;
                            if (debug) Log.d("NativePlayback", "video-fallback reason=" + reason);
                            video = false;
                            diagnostics.record(VIDEO_FALLBACK);
                            error = VIDEO_UNAVAILABLE;
                            applyVideoSelection();
                            signal();
                        }));
                return new ResolvingMediaSource(NativePlaybackEngine.this.context, item, resolutions,
                        () -> {
                            long start = SystemClock.elapsedRealtime();
                            PlaybackSource source = preloader.resolve(track, videoQuality);
                            if (debug) Log.d("NativePlayback", "audio-resolved ms=" + (SystemClock.elapsedRealtime() - start));
                            return source;
                        }, picture, preloader, diagnostics, () -> {
                            // Bypass even a concurrently warmed entry for the rejected recording.
                            preloader.invalidate(track);
                            return resolver.resolve(track, false, videoQuality);
                        });
            }
        };
        DefaultRenderersFactory renderers = new DefaultRenderersFactory(this.context) {
            @Override protected AudioSink buildAudioSink(Context context, boolean floatOutput, boolean playbackParams) {
                AudioSink sink = super.buildAudioSink(context, floatOutput, playbackParams);
                return sink == null ? null : waveform.wrap(sink);
            }
        }
                .setAllowedVideoJoiningTimeMs(OptionalVideoSource.JOIN_TIMEOUT_MS + 2000)
                .setEnableDecoderFallback(false)
                .setMediaCodecSelector((mime, secure, tunneling) -> {
                    List<MediaCodecInfo> codecs = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling);
                    if (!MimeTypes.VIDEO_VP9.equals(mime)) return codecs;
                    // Optional high-resolution VP9 must never fall through to a software decoder.
                    ArrayList<MediaCodecInfo> hardware = new ArrayList<>();
                    for (MediaCodecInfo codec : codecs) {
                        if (codec.hardwareAccelerated && !codec.softwareOnly) hardware.add(codec);
                    }
                    return hardware;
                });
        // Encoded sample-buffer target: 32 MiB, 10-20 s; start after 0.5 s, rebuffer after 3 s.
        // This excludes codec surfaces/native decoder buffers and is not a total app memory cap.
        DefaultLoadControl buffering = new DefaultLoadControl.Builder()
                .setTargetBufferBytes(32 * 1024 * 1024).setBufferDurationsMs(10_000, 20_000, 500, 3000)
                .setPrioritizeTimeOverSizeThresholds(false).build();
        player = new ExoPlayer.Builder(this.context, renderers).setMediaSourceFactory(sources).setLoadControl(buffering)
                .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build();
        if (debug) {
            player.addAnalyticsListener(new AnalyticsListener() {
                private int decoderStarts, firstFrames, decoderStops;
                private long bufferingStart = C.TIME_UNSET;
                @Override public void onPlaybackStateChanged(AnalyticsListener.EventTime time, int state) {
                    if (state == Player.STATE_READY && bufferingStart != C.TIME_UNSET) {
                        Log.d("NativePlayback", "buffering ms=" + (time.realtimeMs - bufferingStart));
                    }
                    bufferingStart = state == Player.STATE_BUFFERING ? time.realtimeMs : C.TIME_UNSET;
                }
                @Override public void onVideoDecoderInitialized(AnalyticsListener.EventTime time,
                        String name, long initializedAtMs, long initializationDurationMs) {
                    // Only a codec identifier and numeric diagnostics; no source or track data.
                    String codec = name == null ? "unknown" : name.replaceAll("[^A-Za-z0-9_.-]", "_");
                    if (codec.length() > 100) codec = codec.substring(0, 100);
                    Log.d("NativePlayback", "video-decoder started=" + (++decoderStarts)
                            + " codec=" + codec + " initMs=" + initializationDurationMs);
                }
                @Override public void onRenderedFirstFrame(AnalyticsListener.EventTime time,
                        Object output, long renderTimeMs) {
                    Log.d("NativePlayback", "video-first-frame count=" + (++firstFrames));
                }
                @Override public void onVideoDisabled(AnalyticsListener.EventTime time, DecoderCounters counters) {
                    Log.d("NativePlayback", "video-disabled count=" + (++decoderStops)
                            + " rendered=" + counters.renderedOutputBufferCount
                            + " dropped=" + counters.droppedBufferCount
                            + " skipped=" + counters.skippedOutputBufferCount);
                }
            });
        }
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true);
        player.setHandleAudioBecomingNoisy(true);
        player.addListener(new Player.Listener() {
            @Override public void onEvents(Player player, Player.Events events) {
                if (waveformVisible) waveform.listen(player.isPlaying(), player.getDuration());
                if (startingItem || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    if (player.getPlaybackState() == Player.STATE_READY) startingItem = false;
                    applyVideoSelection();
                } else updatePreload();
            }
            @Override public void onTimelineChanged(Timeline timeline, int reason) { signal(); }
            @Override public void onMediaItemTransition(MediaItem item, int reason) {
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) waveform.reset();
                startingItem = item != null && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT;
                error = "";
                signal();
            }
            @Override public void onPositionDiscontinuity(Player.PositionInfo oldPosition, Player.PositionInfo newPosition, int reason) { requestCheckpoint(); }
            @Override public void onIsPlayingChanged(boolean playing) {
                main.removeCallbacks(checkpointTick);
                if (playing) main.postDelayed(checkpointTick, 30_000);
                else requestCheckpoint();
                signal();
            }
            @Override public void onPlaybackStateChanged(int state) {
                // A Play key can retry the current item without a media item transition.
                if (state == Player.STATE_READY) {
                    recovery.ready(currentId());
                    diagnostics.record(READY);
                    if (!VIDEO_UNAVAILABLE.equals(error)) error = "";
                }
                signal();
            }
            @Override public void onPlayerError(PlaybackException failure) { handleError(failure); }
        });
        restore();
        applyVideoSelection();
    }

    public void setOnChanged(Runnable listener) { changed = listener == null ? () -> { } : listener; }
    private void checkThread() {
        if (Looper.myLooper() != player.getApplicationLooper()) throw new IllegalStateException("Use the player application thread");
    }
    private String currentId() { MediaItem item = player.getCurrentMediaItem(); return item == null ? "" : item.mediaId; }
    private List<String> baseOrder() {
        ArrayList<String> ids = new ArrayList<>();
        for (int i = 0; i < player.getMediaItemCount(); i++) ids.add(player.getMediaItemAt(i).mediaId);
        return ids;
    }
    private int indexOf(String id) { return baseOrder().indexOf(id); }
    private List<String> order() {
        List<String> base = baseOrder();
        return shuffle ? QueueOrder.retainExisting(traversal, base) : base;
    }
    private void applyTraversal(List<String> desired) {
        List<String> base = baseOrder(); traversal = QueueOrder.retainExisting(desired, base);
        int[] indices = new int[traversal.size()];
        for (int i = 0; i < indices.length; i++) indices[i] = base.indexOf(traversal.get(i));
        player.setShuffleOrder(new androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(indices, random.nextLong()));
        player.setShuffleModeEnabled(shuffle);
    }
    private MediaItem item(String id, NativeTrack track) {
        MediaMetadata.Builder metadata = new MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
                .setAlbumTitle(track.album).setExtras(track.toBundle());
        if (track.thumbnailUrl.startsWith("https://")) metadata.setArtworkUri(Uri.parse(track.thumbnailUrl));
        return new MediaItem.Builder().setMediaId(id).setUri("native-queue://" + id)
                .setMediaMetadata(metadata.build()).build();
    }

    public Bundle handle(String action, Bundle args) {
        checkThread();
        if (closed) throw new IllegalStateException("Playback is closed");
        switch (action) {
            case NativePlaybackCommands.PLAY_NOW:
            case NativePlaybackCommands.PLAY_NEXT:
            case NativePlaybackCommands.ADD_END: add(action, NativeTrack.fromBundle(args.getBundle("track"))); break;
            case NativePlaybackCommands.PLAY_COLLECTION:
            case NativePlaybackCommands.PLAY_NEXT_COLLECTION:
            case NativePlaybackCommands.ADD_COLLECTION: addCollection(action, args); break;
            case NativePlaybackCommands.REFRESH_ARTWORK:
                // Keep every Media3 item/source and its playback position intact.
                // The snapshot/checkpoint read this metadata map independently.
                if (ArtworkRepair.fillMissing(tracks, CollectionBatch.read(args, 0, true)) == 0) return snapshot();
                break;
            case NativePlaybackCommands.MOVE: move(args.getString("entryId", ""), args.getString("beforeEntryId", "")); break;
            case NativePlaybackCommands.REMOVE: remove(args.getString("entryId", "")); break;
            case NativePlaybackCommands.REVERSE_UPCOMING:
                if (!reverseUpcoming()) return snapshot();
                break;
            case NativePlaybackCommands.CLEAR_UPCOMING: clearUpcoming(); break;
            case NativePlaybackCommands.UNDO: undo(); break;
            case NativePlaybackCommands.SET_VIDEO: setVideo(args.getBoolean("value")); break;
            case NativePlaybackCommands.SET_VIDEO_QUALITY:
                int quality = VideoQualityPolicy.require(args.getInt("quality", -1));
                if (quality == videoQuality) return snapshot();
                videoQuality = quality;
                // Audio mode keeps its current source. The preference applies when video is enabled.
                if (video) rebuildCurrent();
                break;
            case NativePlaybackCommands.SET_SHUFFLE:
                List<String> before = order(); shuffle = args.getBoolean("value");
                applyTraversal(shuffle ? QueueOrder.shuffleUpcoming(before, currentId(), random) : baseOrder()); break;
            case NativePlaybackCommands.SET_REPEAT: player.setRepeatMode(Math.max(0, Math.min(2, args.getInt("value")))); break;
            case NativePlaybackCommands.SET_BACKGROUND:
                background = args.getBoolean("value"); if (!background && !foreground) player.pause(); break;
            case NativePlaybackCommands.APP_FOREGROUND:
                foreground = args.getBoolean("value");
                if (!foreground) {
                    setWaveformVisible(false);
                    if (!background) player.pause();
                    videoVisible = false;
                }
                applyVideoSelection();
                break;
            case NativePlaybackCommands.VIDEO_VISIBLE:
                boolean visible = args.getBoolean("value");
                if (videoVisible == visible) return snapshot();
                videoVisible = visible;
                applyVideoSelection();
                return snapshot(); // Presentation visibility is transient, never checkpointed.
            case NativePlaybackCommands.RESTORE: if (player.getMediaItemCount() == 0) restore(); break;
            case NativePlaybackCommands.RETRY:
                diagnostics.record(MANUAL_RETRY);
                recovery.reset();
                preloader.invalidate(tracks.get(currentId()));
                error = ""; rebuildCurrent(); break;
            case NativePlaybackCommands.SNAPSHOT: return snapshot();
            default: throw new IllegalArgumentException("Unsupported playback action");
        }
        checkpoint(); signal(); return snapshot();
    }

    private void add(String action, NativeTrack track) {
        if (track == null) throw new IllegalArgumentException("Choose a track first");
        if (player.getMediaItemCount() >= QueueCheckpoint.MAX_ENTRIES) throw new IllegalArgumentException("Queue limit reached (200 entries)");
        String id = UUID.randomUUID().toString(); String current = currentId(); List<String> before = order();
        tracks.put(id, track);
        boolean append = action.equals(NativePlaybackCommands.ADD_END);
        int at = append || player.getMediaItemCount() == 0 ? player.getMediaItemCount() : player.getCurrentMediaItemIndex() + 1;
        player.addMediaItem(at, item(id, track));
        applyTraversal(append ? QueueOrder.append(before, id) : QueueOrder.insertNext(before, current, id));
        error = "";
        if (action.equals(NativePlaybackCommands.PLAY_NOW)) {
            player.seekTo(indexOf(id), 0); player.prepare(); player.play();
        }
    }

    private void addCollection(String action, Bundle args) {
        boolean replacing = NativePlaybackCommands.PLAY_COLLECTION.equals(action);
        boolean append = NativePlaybackCommands.ADD_COLLECTION.equals(action);
        List<NativeTrack> batch = CollectionBatch.read(args, player.getMediaItemCount(), replacing);
        ArrayList<String> ids = new ArrayList<>(batch.size());
        ArrayList<MediaItem> items = new ArrayList<>(batch.size());
        Map<String, NativeTrack> staged = new HashMap<>();
        for (NativeTrack track : batch) {
            String id;
            do { id = UUID.randomUUID().toString(); } while (tracks.containsKey(id) || staged.containsKey(id));
            ids.add(id); items.add(item(id, track)); staged.put(id, track);
        }
        List<String> desired = replacing ? ids : append ? QueueOrder.appendCollection(order(), ids)
                : QueueOrder.insertNextCollection(order(), currentId(), ids);
        // Every track, capacity and order decision above has passed before any
        // live queue change. Media3 receives one playlist mutation for the batch.
        if (replacing) {
            tracks.clear(); tracks.putAll(staged);
            player.setMediaItems(items, 0, 0);
            applyTraversal(desired);
            undoEntries = null; error = ""; recovery.reset();
            player.prepare(); player.play();
        } else {
            int at = append || player.getMediaItemCount() == 0 ? player.getMediaItemCount()
                    : player.getCurrentMediaItemIndex() + 1;
            tracks.putAll(staged);
            player.addMediaItems(at, items);
            applyTraversal(desired);
        }
    }

    private void move(String id, String beforeId) {
        List<String> desired = QueueOrder.moveUpcoming(order(), currentId(), id, beforeId);
        if (!shuffle) {
            int from = indexOf(id);
            int destination = beforeId.isEmpty() ? player.getMediaItemCount() : indexOf(beforeId);
            if (from < destination) destination--;
            player.moveMediaItem(from, destination);
        }
        applyTraversal(desired);
    }
    private void remove(String id) {
        int index = indexOf(id); List<String> before = order();
        if (index < 0 || before.indexOf(id) <= before.indexOf(currentId())) throw new IllegalArgumentException("Only upcoming entries can be removed");
        NativeTrack track = tracks.get(id);
        if (track == null) return;
        undoEntries = new ArrayList<>();
        int place = before.indexOf(id);
        undoEntries.add(undoEntry(id, track, place + 1 < before.size() ? before.get(place + 1) : ""));
        undoNumber++;
        undoExpires = SystemClock.elapsedRealtime() + 15_000;
        player.removeMediaItem(index); tracks.remove(id); before.remove(id); applyTraversal(before);
    }
    private Bundle undoEntry(String id, NativeTrack track, String before) {
        Bundle row = new Bundle(); row.putString("entryId", id); row.putBundle("track", track.toBundle());
        row.putString("before", before); return row;
    }
    private boolean reverseUpcoming() {
        List<String> before = order(), desired = QueueOrder.reverseUpcoming(before, currentId());
        if (desired.equals(before)) return false;
        if (!shuffle) {
            // Replace the upcoming range in one edit, leaving the live source and history intact.
            int first = player.getCurrentMediaItemIndex() + 1;
            ArrayList<MediaItem> upcoming = new ArrayList<>(desired.size() - first);
            for (String id : desired.subList(first, desired.size())) upcoming.add(item(id, tracks.get(id)));
            player.replaceMediaItems(first, desired.size(), upcoming);
        }
        applyTraversal(desired);
        return true;
    }
    private void clearUpcoming() {
        List<String> before = order(), keep = QueueOrder.clearUpcoming(before, currentId());
        if (keep.size() == before.size()) return;
        HashSet<String> retained = new HashSet<>(keep);
        undoEntries = new ArrayList<>();
        for (int i = keep.size(); i < before.size(); i++) {
            String id = before.get(i); NativeTrack track = tracks.get(id);
            if (track != null) undoEntries.add(undoEntry(id, track, i + 1 < before.size() ? before.get(i + 1) : ""));
        }
        undoNumber++;
        undoExpires = SystemClock.elapsedRealtime() + 15_000;
        // Remove contiguous base-order ranges backwards; current/history never move.
        for (int end = player.getMediaItemCount(); end > 0;) {
            if (retained.contains(player.getMediaItemAt(end - 1).mediaId)) { end--; continue; }
            int start = end - 1;
            while (start > 0 && !retained.contains(player.getMediaItemAt(start - 1).mediaId)) start--;
            player.removeMediaItems(start, end); end = start;
        }
        tracks.keySet().retainAll(retained); applyTraversal(keep);
    }
    private void undo() {
        if (undoEntries == null || SystemClock.elapsedRealtime() > undoExpires) {
            undoEntries = null;
            throw new IllegalArgumentException("Undo has expired. The queue is unchanged.");
        }
        if (player.getMediaItemCount() + undoEntries.size() > QueueCheckpoint.MAX_ENTRIES) {
            throw new IllegalArgumentException("The queue is full. Undo cannot restore these entries yet.");
        }
        List<String> before = order();
        for (int i = undoEntries.size() - 1; i >= 0; i--) {
            Bundle row = undoEntries.get(i); String id = row.getString("entryId", "");
            NativeTrack track = NativeTrack.fromBundle(row.getBundle("track"));
            if (track == null || indexOf(id) >= 0 || player.getMediaItemCount() >= QueueCheckpoint.MAX_ENTRIES) continue;
            String anchorId = row.getString("before", ""); int anchor = before.indexOf(anchorId);
            int current = before.indexOf(currentId()); if (anchor <= current) anchor = before.size();
            before.add(anchor < 0 ? before.size() : anchor, id); tracks.put(id, track);
            int at = anchorId.isEmpty() ? player.getMediaItemCount() : indexOf(anchorId);
            if (at < 0 || at <= player.getCurrentMediaItemIndex()) at = player.getMediaItemCount();
            player.addMediaItem(at, item(id, track));
        }
        applyTraversal(before); undoEntries = null;
    }

    private void setVideo(boolean wanted) {
        if (video == wanted) return;
        video = wanted;
        if (wanted && VIDEO_UNAVAILABLE.equals(error)) error = "";
        // Media3 retains the selected audio stream and joins video at the running clock.
        applyVideoSelection();
    }
    /** Activity-only hints, never persisted or exposed to remote MediaSession clients. */
    public PlaybackWaveform setWaveformVisible(boolean visible) {
        checkThread();
        waveformVisible = visible;
        waveform.listen(visible && player.isPlaying(), visible ? player.getDuration() : 0);
        return waveform;
    }

    public void setBrowsePreloads(boolean resumed, List<NativeTrack> results, NativeTrack focused) {
        checkThread();
        browsing = resumed;
        searchResults = resumed ? new ArrayList<>(results.subList(0, Math.min(results.size(), 3))) : Collections.emptyList();
        focusedResult = resumed ? focused : null;
        updatePreload();
    }

    public void setPhonePreloads(List<NativeTrack> results, NativeTrack focused) {
        checkThread();
        if (closed) return;
        phoneResults = results;
        phoneFocus = focused;
        updatePreload();
    }

    private void updatePreload() {
        // Let Media3 own the buffered period and follow its shuffle order. Video shares
        // the resolver worker, so a requested picture takes priority over speculation.
        if (closed) return;
        boolean enabled = foreground && !video && player.isPlaying()
                && player.getRepeatMode() != Player.REPEAT_MODE_ONE && player.hasNextMediaItem()
                && player.getNextMediaItemIndex() != player.getCurrentMediaItemIndex();
        ExoPlayer.PreloadConfiguration desired = enabled ? NEXT_AUDIO : ExoPlayer.PreloadConfiguration.DEFAULT;
        if (player.getPreloadConfiguration() != desired) player.setPreloadConfiguration(desired);

        if (!foreground || !browsing) {
            preloader.pause();
        } else if (player.getPlaybackState() == Player.STATE_BUFFERING) {
            // Keep a resolution in flight for the selected song, but start no further downloads.
            preloader.update(Collections.emptyMap(), videoQuality, video);
        } else {
            preloader.update(PlaybackPreloader.targets(order(), currentId(), tracks,
                    player.getRepeatMode() == Player.REPEAT_MODE_ALL, searchResults, focusedResult, phoneResults, phoneFocus), videoQuality, video);
        }
    }
    private void applyVideoSelection() {
        if (closed) return;
        updatePreload();
        // A late picture would otherwise hold the merged period in BUFFERING even with
        // audio in RAM. Join at the running clock as for the Audio -> Video button.
        boolean waitForAudio = startingItem && player.getPlayWhenReady();
        boolean disable = !video || !foreground || !videoVisible || waitForAudio;
        var parameters = player.getTrackSelectionParameters();
        if (parameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO) != disable) {
            player.setTrackSelectionParameters(parameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disable).build());
        }
    }
    private void rebuildCurrent() {
        if (player.getMediaItemCount() == 0) return;
        // Reject a released source's fallback callback even when a quality change keeps the same entry ID.
        sourceEpoch++;
        ArrayList<MediaItem> items = new ArrayList<>();
        for (int i = 0; i < player.getMediaItemCount(); i++) items.add(player.getMediaItemAt(i));
        int index = player.getCurrentMediaItemIndex(); long position = player.getCurrentPosition();
        boolean playing = player.getPlayWhenReady(); List<String> before = order();
        player.setMediaItems(items, index, Math.max(0, position)); applyTraversal(before);
        player.prepare(); player.setPlayWhenReady(playing);
    }
    private void handleError(PlaybackException failure) {
        String id = currentId();
        if (ResolvingMediaSource.rejectedUrl(failure) && !id.isEmpty()) {
            // A later Play press must not inherit the rejected source, even after retries run out.
            preloader.invalidate(tracks.get(id));
            long delay = recovery.rejected(id, SystemClock.elapsedRealtime(),
                    player.getCurrentPosition(), player.getPlayWhenReady());
            if (delay >= 0) {
                long epoch = sourceEpoch;
                if (delay > 0) {
                    error = "Stream interrupted. Retrying shortly…";
                    signal();
                }
                main.postDelayed(() -> {
                    // A skip, manual retry, new source or cleared error supersedes this attempt.
                    if (closed || epoch != sourceEpoch || !id.equals(currentId())
                            || player.getPlayerError() != failure) return;
                    if (delay > 0 && !player.getPlayWhenReady()) {
                        showFailure(failure);
                        return;
                    }
                    diagnostics.record(AUTO_RETRY, failure);
                    preloader.invalidate(tracks.get(id));
                    error = "";
                    rebuildCurrent();
                }, delay);
                return;
            }
        }
        showFailure(failure);
    }

    private void showFailure(PlaybackException failure) {
        diagnostics.record(PLAYBACK_FAILED, failure);
        error = PlaybackIssue.forTv(failure);
        signal();
    }

    public Bundle snapshot() {
        checkThread(); Bundle result = new Bundle(); ArrayList<Bundle> entries = new ArrayList<>();
        String current = currentId(); List<String> order = order(); int currentIndex = order.indexOf(current);
        for (int i = 0; i < order.size(); i++) {
            String id = order.get(i); NativeTrack track = tracks.get(id); if (track == null) continue;
            Bundle row = new Bundle(); row.putString("entryId", id); row.putBundle("track", track.toBundle());
            row.putBoolean("current", id.equals(current)); row.putBoolean("past", currentIndex >= 0 && i < currentIndex); entries.add(row);
        }
        result.putParcelableArrayList("entries", entries); result.putString("currentId", current);
        result.putStringArrayList("baseOrder", new ArrayList<>(baseOrder()));
        result.putBoolean("video", video); result.putBoolean("shuffle", shuffle); result.putBoolean("background", background);
        result.putInt("videoQuality", videoQuality);
        result.putInt("repeat", player.getRepeatMode()); result.putString("error", error);
        if (undoEntries != null && !undoEntries.isEmpty()) {
            result.putLong("undoNumber", undoNumber);
            result.putLong("undoExpires", undoExpires);
            result.putInt("undoCount", undoEntries.size());
        }
        result.putBoolean("canUndo", undoEntries != null && !undoEntries.isEmpty() && SystemClock.elapsedRealtime() <= undoExpires);
        return result;
    }
    private void requestCheckpoint() {
        if (closed || checkpointPending) return;
        checkpointPending = true;
        main.postDelayed(checkpointFlush, 500);
    }
    public void checkpoint() {
        if (closed) return;
        main.removeCallbacks(checkpointFlush); checkpointPending = false;
        storage.save(snapshot(), player.getCurrentPosition());
    }
    private void restore() {
        Bundle saved = storage.load(); videoQuality = VideoQualityPolicy.restored(saved.getInt("videoQuality", 0));
        // Preferences still apply before the first song and after clearing the queue.
        background = saved.getBoolean("background", InstallDefaults.useSleekDefaults(context));
        ArrayList<Bundle> entries = saved.getParcelableArrayList("entries");
        if (entries == null || entries.isEmpty()) return;
        ArrayList<MediaItem> items = new ArrayList<>(); HashSet<String> seen = new HashSet<>();
        ArrayList<String> savedTraversal = new ArrayList<>();
        for (Bundle row : entries) {
            String id = row.getString("entryId", ""); NativeTrack track = NativeTrack.fromBundle(row.getBundle("track"));
            if (track == null || !seen.add(id)) continue;
            tracks.put(id, track); savedTraversal.add(id);
        }
        if (savedTraversal.isEmpty()) return;
        ArrayList<String> savedBase = saved.getStringArrayList("baseOrder");
        List<String> base = QueueOrder.retainExisting(savedBase == null ? savedTraversal : savedBase, savedTraversal);
        for (String id : base) items.add(item(id, tracks.get(id)));
        video = saved.getBoolean("video"); shuffle = saved.getBoolean("shuffle");
        int current = 0; for (int i = 0; i < items.size(); i++) if (items.get(i).mediaId.equals(saved.getString("currentId"))) current = i;
        player.setMediaItems(items, current, saved.getLong("position", 0));
        traversal = savedTraversal; applyTraversal(traversal); player.setRepeatMode(saved.getInt("repeat", 0));
        player.setPlayWhenReady(false); // Restore intent without a network request or unexpected autoplay.
    }
    private void signal() {
        remoteGeneration++;
        if (notificationPending || closed) return;
        notificationPending = true;
        main.post(() -> {
            notificationPending = false; if (closed) return;
            HashSet<String> live = new HashSet<>(baseOrder()); tracks.keySet().retainAll(live);
            traversal = QueueOrder.retainExisting(traversal, baseOrder());
            changed.run(); requestCheckpoint();
        });
    }
    @Override public void close() {
        if (closed) return; checkpoint(); closed = true; main.removeCallbacksAndMessages(null);
        preloader.close(); player.release(); resolutions.shutdownNow(); tracks.clear();
    }
}
