# How the TV app works

[NativeTvActivity](../app/src/main/java/dev/ytmusictv/nativeapp/ui/NativeTvActivity.java) is the launcher. It builds the TV screens with Android Views and RecyclerView, moves focus between controls and handles remote buttons. The player lives in a service so browsing, opening lyrics and switching screens can all leave the same song running.

## From search to playback

1. [NativeMusicProvider](../app/src/main/java/dev/ytmusictv/nativeapp/provider/NativeMusicProvider.java) requests catalogue data from YouTube Music. It loads more results on demand and keeps the browse parameters for the selected album edition. These endpoints can change. The [parser fixtures](../tests/nativeapp/provider/fixtures/) cover response formats the app has encountered.
2. [NativePlaybackService](../app/src/main/java/dev/ytmusictv/nativeapp/playback/NativePlaybackService.java) owns a single Media3 session. The TV controller and [phone remote](phone-remote-requirements.md) both change the queue managed by [NativePlaybackEngine](../app/src/main/java/dev/ytmusictv/nativeapp/playback/NativePlaybackEngine.java).
3. [YouTubeStreamResolver](../app/src/main/java/dev/ytmusictv/nativeapp/provider/YouTubeStreamResolver.java) uses NewPipeExtractor to find streams for the recording. It runs as a guest. A song can appear in search or in a signed-in library even if playback is restricted.
4. Switching between audio and video keeps the recording and position. Auto caps video at 720p. The optional 4K path checks for hardware decoding and compatible SDR VP9 streams. Leaving Now Playing suspends video decoding while audio can continue.

For a separate progressive audio stream, [AudioRangeRefresh](../app/src/main/java/dev/ytmusictv/nativeapp/playback/AudioRangeRefresh.java) requests a fresh link when the server rejects the next byte range with HTTP 403 or 410. Buffered audio can keep playing during the lookup. The loader can try twice, at least four seconds apart. It resumes at the first missing byte only if the format, revision, headers, offset and file length match. Slow or repeated rejections can still interrupt playback. Combined audio and video streams skip this step.

If the loader cannot safely resume, the player drops the cached link and prepares the current item again at the saved position. If that link becomes playable and fails again mid-song within a minute, [StreamRecovery](../app/src/main/java/dev/ytmusictv/nativeapp/playback/StreamRecovery.java) allows one final player retry after four seconds. Pausing, choosing another track or retrying manually supersedes that pending retry. Persistent failures show a retry message.

## Where state lives

| State | Storage and behaviour |
| --- | --- |
| Queue | [QueueCheckpoint](../app/src/main/java/dev/ytmusictv/nativeapp/playback/QueueCheckpoint.java) saves up to 200 entries, their order, current position and playback preferences. Each copy of a song gets a unique entry ID so moving a duplicate affects only that copy. On restore, the player resolves fresh streams. |
| Playback logs | [PlaybackDiagnostics](../app/src/main/java/dev/ytmusictv/nativeapp/playback/PlaybackDiagnostics.java) stores up to 100 events in the app-private `playback_diagnostics` preferences when enabled. [PlaybackIssue](../app/src/main/java/dev/ytmusictv/nativeapp/playback/PlaybackIssue.java) maps exceptions to safe categories. Approved phones with the log permission can [request a snapshot](phone-remote.md#check-playback-logs). |
| Saved songs and artists | [TvFavourites](../app/src/main/java/dev/ytmusictv/nativeapp/ui/TvFavourites.java) and [TvFollowedArtists](../app/src/main/java/dev/ytmusictv/nativeapp/ui/TvFollowedArtists.java) store catalogue metadata in app-private preferences, keyed by video ID and artist ID respectively. |
| TV playlists | [Library](../app/src/main/java/dev/ytmusictv/nativeapp/remote/Library.java) writes one JSON file per playlist under `files/phone-lists/`. The phone and TV editors share a lock and check the saved version before writing. A playlist copied to the queue can be edited independently. |
| Spotify on the TV | [SpotifyCredentials](../app/src/main/java/dev/ytmusictv/nativeapp/spotify/SpotifyCredentials.java) encrypts the refresh token with an Android Keystore key and stores it in `spotify.grant` in the app’s no-backup directory. **Disconnect Spotify** deletes the file and key. Imported TV playlists and the browser’s sign-in remain separate. The [phone import](phone-remote.md#import-liked-songs-or-a-playlist-from-spotify) uses its own session. |
| YouTube Music likes | [SignInActivity](../app/src/main/java/dev/ytmusictv/SignInActivity.java) opens a temporary WebView. The provider uses the app’s Music session for reading and changing likes. Signing out leaves the local library in place. |

## Lyrics, covers and buffering

[LyricsRepository](../app/src/main/java/dev/ytmusictv/LyricsRepository.java) sends track metadata to LRCLIB, including title, artist and, when available, album and duration. [NativeLyricsPanel](../app/src/main/java/dev/ytmusictv/nativeapp/ui/NativeLyricsPanel.java) follows the player clock and estimates word timing from line timestamps. Untimed text stays static.

With Follow on, the previous line shrinks and fades as the next line rises. A text span softens the surrounding lines with a centred shadow at 30% row opacity. The new line comes into focus over 450 ms while the list scrolls over 560 ms. Both timings shorten for closely spaced cues and respect the system animation scale.

Scrolling, focus and word highlights share one frame callback. Scaling each timed line from a fixed text size keeps its line breaks stable. Browsing stops automatic scrolling and clears the blur. Hiding the panel stops scheduled updates.

[NativeArtworkView](../app/src/main/java/dev/ytmusictv/nativeapp/ui/NativeArtworkView.java) shares a 4 MiB bitmap cache across the activity and caps each download at 2 MiB. [PlaybackPreloader](../app/src/main/java/dev/ytmusictv/nativeapp/playback/PlaybackPreloader.java) can save the first 64 KiB of audio and 768 KiB of video for up to 12 recordings. Media3 targets 32 MiB of encoded samples. To assess total memory use, [measure the app and decoder on the TV](native-preview-validation.md).

## Legacy website player

The older WebView player still ships for comparison. To launch it on a [connected TV](install.md#3-connect-to-your-tv), run `adb shell am start -n dev.ytmusictv/.MainActivity`. It uses the [bundled lyrics renderer](../app/src/main/assets/lyrics/README.md). See [third-party notices](../THIRD_PARTY_NOTICES.md) for software and licence details.
