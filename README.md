# TV Music

An experimental Android TV music app for a five-way remote. Version `0.8.0-native-preview` includes native artist/album browsing, voice search, whole-album queue actions, account-liked tracks, Media3 audio/video playback, queue editing, and native synchronized lyrics. Its normal music interface loads no YouTube Music webpage. The previously tested website player remains available during the migration. Initial hardware target: your TCL Android TV 11, firmware `V8-R51AT01-LF1V126.020732`.

## Phone remote

Choose **Connect phone** on the TV, scan the QR code or type the displayed address on the same home network, then approve the matching code on the TV. Up to four phones can search and control playback and the queue. Give individual phones TV playlist access through **Phones → Access**. The default connection uses unencrypted HTTP on trusted home networks. YouTube Music playlist changes require trusted HTTPS and a separate owner grant. See the [phone remote guide](docs/phone-remote.md) for setup, limits and tests.

## Native preview

The redesigned TV interface uses a collapsible navigation rail. Press **Menu** to expand or collapse it. A blue outline shows remote focus. Home features the current track or a liked song and provides search, library refresh and saved-queue actions. The **Artist** and **Album** entries in the navigation rail reopen the last selection or take you to the corresponding search filter. **Preferences** contains background playback, queue restore, retry, artwork cache and the remote guide.

Open **Account** in the top bar to sign in or switch accounts. The page shows the active YouTube Music channel name, handle and picture when available. The TV requests the profile when you open Account. **Refresh library** checks the channel and liked songs again. The number shown counts songs loaded on this TV, up to 60. Select a song to play it, hold OK for track actions, or select **View all** for more likes on Home. **Phone remote** opens pairing and device permissions. The phone remote’s optional playlist account is managed separately.

Select a song to play it. Press Right to reach **•••** or hold OK on a song for its actions. In Now Playing, use **•••** for Restart and Retry. The white play button toggles playback.

Choose **Favourites** below **Search** in the sidebar to browse songs saved on this TV. The heart icon stays visible when the sidebar is collapsed. **Home → TV Favourites** shows the same songs. You can open either list without signing in.

In **Now Playing**, move left from Play to the **heart**. Press **OK** to save the recording to TV Favourites and like it on YouTube Music if signed in. Press again to remove it from both. TV Favourites stay on this TV across account changes. Hold **OK** on the heart to change either list separately or retry a failed account update. Changes made while signed out stay local until you explicitly like the song on your account.

The heart fills for a TV favourite or a song in the loaded **Liked Songs** list. For a song already liked only on YouTube Music, **OK** offers to save it on the TV or remove the account like. The TV loads up to 60 account likes, so older likes may appear with an empty heart.

Move right from Play to **Repeat**. Each press of **OK** cycles through **Off → One → All → Off**. The icon turns blue when enabled and shows a **1** for Repeat one. Now Playing, Queue and the phone remote share the setting.

Press **Down** from the playback buttons to reach the seek bar. **Left** and **Right** skip ten seconds. The blue marker moves immediately, even while paused. The white wave to its left ripples during playback and freezes on pause. The straight grey line shows how much of the song remains.

The player samples the decoded 16-bit audio while the controls are visible and keeps 160 level readings for the current queue entry. Louder passages stay taller at their original timestamps as the ripples move left. Sections skipped or played with the controls hidden show a small ripple until the player measures them. This needs no microphone or second download.

From the playback controls in **Now Playing**, press **Up** to reach **Album** and **Up** again for **Artist**. Press **OK** to browse while the track keeps playing. **Back** returns to the same shortcut. Videos without an album skip that row. For a song without a saved album title, select **Find album** to look up the exact recording. If the recording has no matching link, you can choose to search by name.

**Now Playing** loads the artist’s photo when available, even if the song is paused. When playback starts, the TV preloads the artist’s songs and releases. It keeps one artist page in memory for consecutive tracks by the same artist. Choose **Refresh** on the artist page to reload it. For collaborations, the TV uses the primary artist linked by the catalogue. For older queues, it checks the exact recording for that link.

Use **Lyrics** to show the synchronized panel, select a timed line to seek and turn Follow back on to resume scrolling. Audio mode uses larger text. Switching to video keeps the smaller text below the picture.

In **Queue**, select **⇅ Reverse** to flip the upcoming songs without interrupting playback. It works with at least two upcoming songs and follows the displayed order when shuffle is on. Press it again to flip them back. Select **↑** or **↓** beside a song to move that copy one place, or select **Remove** to take it out of the queue. Use **••• → Move** to move it several places, then press **OK** to save or **Back** to cancel.

Choose **Playlists** in the sidebar to browse or create playlists on this TV. To add a song, hold **OK** on it or open **•••** in Now Playing, then choose **Add to playlist**. **Queue → Save queue** saves the current song and everything upcoming in the displayed order. Choose an existing playlist to append the songs or give a new one a name.

Open a playlist to **Rename** or **Delete** it. Hold **OK** on a song to move that copy up or down, remove it, or add it to another playlist. **Play all** replaces the queue, **Play next** inserts the playlist after the current song, and **Add all to queue** appends it. Repeated songs keep their places.

The TV stores up to 100 playlists of 200 songs each across restarts and account changes. No phone, sign-in or Google Cloud setup is required. Phones with **Manage TV playlists** access share these same lists. Choose **Refresh** to see edits made on a phone. If another device changed a playlist, refresh and review it before retrying your edit. Clearing app data or uninstalling removes the playlists.

The native preview uses Java Android Views, recycled lists, one Media3 player/session, and a native lyrics panel. D-pad moves focus; OK activates. Search results have an Actions control for Play next and Add to queue. Queue actions support Move with Up/Down and OK, removal/Undo, shuffle, repeat, and saved-queue restoration. The current item stays separate from upcoming entries. Back/Forward navigate screen history; channel and media Next/Previous invoke track changes when the TV delivers those keys. Playback continues while browsing inside the app; leaving the app pauses by default, with an optional background-audio setting.

TV and phone searches start in **Songs**. The dedicated Songs and Videos filters use separate YouTube Music results and pagination from the first request. **Videos** finds video edits, performances and uploads. Switching filters keeps the query. The TV shares up to eight recent public result pages for two minutes. Each browser keeps its own position. The app uses provider metadata to identify recordings. It favors a release over an adjacent alternate take of the same song when the query leaves the version open. A Song label alone cannot guarantee a studio master. Playing, queuing and saving keep the selected recording ID.

In search results for **Songs** or **Videos**, move down to **Show more** to extend the list. On an artist’s **Songs** tab, keep scrolling to load up to 20 more songs at a time. Loading starts when five or fewer songs remain below the visible rows. If loading stalls, select **Show more** to retry. **Back** restores the loaded results. The catalogue determines which recordings are available.

Choose **Follow** on an artist page to save it under **Home → Followed artists**. Open a saved artist with **OK**, or choose **Find artists** to search for more. To remove an artist, open their page and choose **Unfollow**. The TV keeps up to 200 artists across restarts and account changes. You can follow artists while signed out. Following on the TV leaves YouTube subscriptions unchanged.

On an artist page, choose **Play all** beside **Songs** and **Releases** to replace the queue and start the artist’s songs in catalogue order. It loads beyond the preview automatically and skips repeated recordings. The queue holds up to 200 songs.

To queue a whole album, open **Search → Artists**, find the artist, choose **Releases**, open an album, and choose **Add all to queue**. **Play next** puts the complete album immediately after the current track; **Play all** replaces the queue and starts the album. Album track order and duplicate occurrences are preserved. The selected catalogue edition determines the tracklist: the current EASY release includes additional sped-up and slowed/reverb versions. Albums can also be found directly through Search → Albums. Back restores the artist/album, query, filter and scroll position.

For voice input, open Search and select **Voice** with D-pad/OK. Allow microphone access when Android asks. The in-app Listening dialog uses the TV's recognition service and searches in the current Songs/Videos/Artists/Albums filter. Cancel keeps the previous query. Recording stops when the dialog closes or the app loses visibility, with no audio stored by this app. This native path has been confirmed working with the TCL remote; the earlier external Google speech window opened without hearing it. The dedicated Assistant key remains system-controlled. See [Android speech recognition](https://developer.android.com/reference/android/speech/SpeechRecognizer).

Visible covers and list thumbnails share one loader. Large cover art uses available 640-pixel renditions rather than enlarged 120-pixel search thumbnails. The loader has one worker, a 4 MiB bitmap cache and a 2 MiB encoded-response cap. It crops before sampling, preserves 512-pixel sources instead of reducing them to 256, and falls back to the supplied thumbnail if a larger rendition is unavailable. Temporary decode buffers add to the cache budget; it is not a total image-memory limit. Album songs without row artwork now inherit the selected album cover. Empty artwork clears the previous image, and a bounded metadata-only repair can fill missing covers in an existing queue while preserving its IDs, order, source and playback position. The repair was verified on the TCL: all six existing IVE EMPATHY entries gained their covers while queue IDs/order and the current entry stayed intact; playback advanced without resetting.

The player streams songs in chunks and can start with half a second of buffered audio. When you change tracks in video mode, audio starts first and the picture joins at the current position. While Music is on screen, it prepares the next three songs and the last three upcoming songs in playback order, even with video or **Repeat one** enabled. Search prepares the first three results. Leave a TV result highlighted for 400 ms to prioritize it. Approved phones share the TV cache. Multiple visible searches split the remaining slots after reserving space for upcoming queue entries and focused results. Opening a phone result’s actions for 400 ms sends a selection hint with the next state poll. Hints expire after five seconds without a visible poll. A song can still take a few seconds to start if you select it before the download finishes.

One background worker fetches up to 64 KiB of audio per recording. Video mode adds up to 768 KiB of video. A combined audio/video stream uses up to 768 KiB total. The app caches up to 12 recordings in memory for up to ten minutes, avoiding duplicates and expiring links. This keeps cached media below 10 MiB. During foreground audio playback with **Repeat one** off, Media3 also buffers the next song for automatic transitions.

Switching between **Audio** and **Video** keeps the same audio stream, position and play/pause state. The picture loads at the current position using the **same video ID**. Switching back to audio or leaving Now Playing releases the separate video stream. When a recording has audio and video only in a single file, the player keeps that file open and disables the picture. **Quality** selects Auto (up to 720p), 360p, 480p, 720p, 1080p or optional **4K (2160p)** as a maximum resolution. The player uses MP4/H.264 through 1080p and compatible hardware-decoded VP9 for higher resolutions, capped at 30 fps, with a lower-resolution fallback; the status shows the actual decoded dimensions. Quality changes retain the current queue entry, position and play/pause state, and the preference is saved. Separate audio and video representations are merged by Media3. An album recording and a differently edited music video are not silently substituted for one another. If the server rejects the video URL before the first frame, the player requests a fresh URL once while audio continues. If video remains unavailable, the player returns to audio mode.

Optional 4K requires a compatible hardware VP9 decoder and verified profile-0, 8-bit SDR video. For older YouTube `vp9` metadata, at most two 256 KiB HTTP range probes validate the WebM track and first keyframe; unsupported, encrypted, malformed or explicitly HDR inputs fall back to an eligible H.264 stream. Verification runs on the existing playback worker and does not decode a frame or change the UI resolution. On this TCL, a short 3840×2160 VP9 hardware sample rendered 4,394 frames with zero decoder-reported drops; sustained 4K playback remains unqualified.

For fullscreen video, select **Video → Full screen** in Now playing. The video fills the available screen while preserving its proportions. Playback controls hide after five seconds while playing; **OK**, **Up**, or **Down** brings them back. Visible **−10**, **+10** and a seek rail allow seeking; Left/Right on the rail or with controls hidden skips ten seconds. **Back** closes visible controls; another Back exits fullscreen. **Exit full screen** returns directly to the normal player. Menu shows or hides fullscreen controls. Pausing or a playback error reveals controls. Search and Info shortcuts return to the normal layout. Fullscreen uses the same player and surface, with hidden lyrics and transport updates stopped. Encoded buffering targets 32 MiB with a 10–20-second window; decoder, surface and other native allocations are additional, so this is not a total memory cap.

Catalogue requests use native HTTPS/JSON and YouTube Music's private interfaces. Artist and album search filters still show one page of matches. **Library currently means the first page, up to 60 liked tracks**, not the complete account library, uploaded music, or every saved playlist. Account → Sign in opens the existing private account window; Refresh library then checks native account access separately. The catalogue adapter uses only the app's own Music-session cookies for requests to `music.youtube.com`; it does not import another app's browser profile or log session material.

Actual playable sources come from **NewPipeExtractor `v0.27.1`**, not the official YouTube Data API. The resolver currently makes guest requests and does not attach the account session to media extraction. A signed-in catalogue therefore does not promise playback of private, age-restricted, uploaded, region-blocked, or subscription-only tracks. Playback works without a Google Cloud client, laptop relay, Python runtime, yt-dlp or ffmpeg process on the TV. Private service interfaces and expiring sources can change or fail; Retry/Skip and an audio fallback remain available. See [implementation proposal](docs/native-tv-proposal.md) and [licenses/provenance](THIRD_PARTY_NOTICES.md).

In both players, each word of a synced lyric lifts and lights up, then settles as the next word starts. LRCLIB supplies line timestamps. The app estimates word timing from the line duration and word lengths, with a cap for long gaps. Selecting a line still seeks to its original timestamp. Untimed lyrics stay static.

The native player checks the current queue entry and uses the player duration when available. The lyrics cache distinguishes recording IDs and types. Video results need matching release metadata and a runtime within one second for synchronized lyrics. Without that evidence, matching words are shown untimed. Changing display mode keeps the same recording and lyrics.

The native player draws the active line with Android text spans driven by the Media3 clock. The website player passes estimated word cues to the bundled [Braccato renderer](https://braccato.betterlyrics.org/).

TCL Android 11 tests covered the nine native screens, search, album playback, synchronized lyrics, queue edits and restoration. The TV omits hardware video from ordinary screenshots. The app's diagnostic PixelCopy capture confirmed a rendered video frame. The latest test opened and closed sign-in without entering credentials. A populated account library and sustained playback performance still need verification. See [hardware validation](docs/native-preview-validation.md) for results by build.

The TV launcher now opens the native preview. It can also be opened explicitly:

```sh
.tools/android-sdk/platform-tools/adb shell am start -n dev.ytmusictv/.nativeapp.ui.NativeTvActivity
```

The original activity remains available explicitly as `dev.ytmusictv/.MainActivity` for rollback.

The physical TCL shortcuts are confirmed: the virtual-keyboard button opens Search and its keyboard; Info/subtitles opens Lyrics. Web opens the TV's browser and is left as-is at the user's request. These shortcuts do not change remote behavior in other apps.

## Previously tested website player

Version 0.5 adds an in-app Google account window using the player's normal WebView profile. Sign-in was completed on this TCL with the unchanged system user agent, then verified in the actual player alongside synchronized lyrics. The website interface includes a collapsible command strip, artwork-and-lyrics listening room, native lyric glides, and compact playback controls. Cursor movement and paused work are kept small, and incomplete timed lyric fragments fall back to full text. This remains an experimental website-based player; extended performance and compatibility testing is still needed. There is no standalone YouTube Music playback API integrated here.

## Lightweight development

The native preview uses Java, Android Views/RecyclerView, and Media3. Its account window is temporary; its playback does not run through WebView. The legacy mode uses one playback WebView and the temporary account window. No Compose, React, Electron, bundled browser, or emulator is required. Gradle runs one worker with a 1 GB heap and stops after the build. That is a JVM heap limit, not a limit on total system RAM. Android 8.0+ is the initial minimum; your TV runs Android 11. The legacy page and account flow need an updated Android System WebView; the bundled JavaScript targets Chrome 80 syntax, which is not a guarantee that the current YouTube Music site supports that engine.

Native runtime versions are pinned to Media3 `1.5.1`, RecyclerView `1.3.2`, NewPipeExtractor `v0.27.1`, and `desugar_jdk_libs_nio:2.1.5` for Java library APIs on Android 11. NewPipeExtractor is obtained from a narrowly scoped JitPack repository. There is no Kotlin compiler or whole multiplatform application build in this project. One catalogue worker has one queued request; stale catalogue requests are cancelled. Catalogue JSON is capped at 2 MB, extraction responses at 8 MB to allow current player scripts, and media bytes are streamed by Media3 rather than loaded into memory as a complete track.

Try the offline UI without Android tools:

```sh
python3 -m http.server 8000 --bind 127.0.0.1
```

Open the [TV screen preview](http://127.0.0.1:8000/tests/fixtures/tv-preview/index.html) to browse the screens with the arrows, Enter and Escape. Use [Now Playing](http://127.0.0.1:8000/tests/fixtures/tv-preview/index.html#now-playing) to go straight to the split player. Press Play to preview the word animation. The browser preview uses local fixtures. Voice input, sign-in, favourites, the queue, the waveform and playback are simulated. It sends no account details and plays no media.

In the [Artist preview](http://127.0.0.1:8000/tests/fixtures/tv-preview/index.html#artist), choose **Follow**, then open **Home → Followed artists**. Reloading the browser resets the demo list.

In the [Account preview](http://127.0.0.1:8000/tests/fixtures/tv-preview/index.html#account), select **Simulate sign-in** to try the signed-in layout with an offline demo profile.

In the [Playlists preview](http://127.0.0.1:8000/tests/fixtures/tv-preview/index.html#playlists), try **New playlist** or open **Queue → Save queue**. The demo resets when you reload the page.

Try the [Now Playing shortcuts prototype](http://127.0.0.1:8000/tests/fixtures/tv-preview/now-playing-links.html) to explore artist and album navigation using simulated tracks.

The [website player preview](http://127.0.0.1:8000/dev/preview.html) still exercises the bundled lyrics renderer. Open Controls, choose Lyrics and use the arrows, Enter and Escape.

## Build an APK

Portable JDK 17 and Android command-line tools are downloaded under ignored `.tools/`; no system packages, Android Studio, or emulator are needed. Downloads are checksum verified. The first setup requires reviewing Google's SDK licenses in your terminal:

```sh
./scripts/bootstrap-android.sh
./scripts/build.sh assembleDebug lintDebug
```

The bootstrap supports Linux x86-64. On other systems, install JDK 17 and Android SDK, set `JAVA_HOME` and `ANDROID_HOME`, then use `scripts/build.sh`. Tool versions are pinned: Gradle 8.9, Android Gradle Plugin 8.7.3, SDK platform 35, build tools 34.0.0. Target API 35 is for this local prototype, not a claim about future Play Store submission requirements.

The debug APK will be `app/build/outputs/apk/debug/app-debug.apk`. If licenses have not been reviewed, packaging remains unverified; the source checks do not substitute for an Android build.

## Install on your TCL

After enabling developer options and network debugging on the TV, use the address and port displayed by its settings. If the TV requires wireless pairing, pair first; if it exposes legacy network ADB, connect directly. Keep the laptop and TV on the same network.

```sh
.tools/android-sdk/platform-tools/adb connect TV_IP:PORT
.tools/android-sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
.tools/android-sdk/platform-tools/adb shell am start -n dev.ytmusictv/.nativeapp.ui.NativeTvActivity
```

The command above and the TV launcher open the native player. Arrows move focus, OK activates, and Back returns through screens. Menu expands or collapses the navigation rail. Search uses the TV keyboard. A result's Actions menu offers Play next and Add to queue. Queue → Actions → Move uses Up/Down and OK; Back cancels the draft. Channel +/− select next/previous entries when those key events reach the app. Left/Right on the seek rail changes position by ten seconds.

The following account-window and cursor instructions describe the retained legacy player, opened explicitly with `.MainActivity`. Its directional pad moves a cursor; hold an arrow to move faster, and use OK to click. Its Music webpage is not loaded by the native player.

Lyrics, or the lyrics icon in the playback strip, opens the listening room; Back returns to browsing. Previous, Play/Pause, Next, the seek rail, and elapsed/total times remain visible. Clicking a timed lyric seeks to that line; Follow song restores automatic scrolling after browsing lyrics manually. Missing or failed lyrics have a Try again action. Artwork has a local fallback and uses modest thumbnail sizes.

Account → Sign in here opens Google's HTTPS pages in an account window with the current origin and path visible. Use the remote cursor and TV keyboard; Cancel returns to the player. When the account window returns to Music, it closes and refreshes the player's Home page using the same normal WebView cookie profile. The music website determines the signed-in state; a completed navigation alone is not treated as proof of login.

The account window uses the unmodified system user agent, no injected script or JavaScript bridge, and no credential reading or cookie export/import. Its navigation permits HTTPS Google/YouTube pages and the exact regional host `accounts.google.com.pk`, which this TV's sign-in flow uses. Query strings and fragments are omitted from address labels and diagnostic logs. The external browser option keeps its own separate session. More → Open YouTube launches the official TV app separately.

## Legacy lyrics and resource limits

- Braccato 1.21.5 is bundled locally, approximately 104 KB JavaScript and 19 KB CSS before APK compression. Its MIT license and reproducible build are included; the GPL Chrome extension itself is not copied.
- The TV theme disables letter wave, glow, wobble, full-line opacity fades, and per-line scroll animations. Supported WebViews use native smooth scrolling and a small blue marker; reduced-motion preferences and unsupported browsers use instant following. Seeks and explicit cursor scrolling stay immediate. Manual scrolling pauses following until Follow song or the renderer's 25-second timeout.
- The display samples the actual media clock four times per second only while lyrics are visible and the player is running. Paused seeks update from events. Closing lyrics disconnects the renderer; pausing or backgrounding stops its clock and pending scroll. Already-delivered lyrics survive activity pause/resume. The playback strip uses video events and no idle timer; a cached 25dp cursor moves through native view transforms.
- The opaque lyrics screen skips rendering the covered YouTube Music page while retaining its media/session state. Browsing restores the site. Connected player/metadata nodes are cached, and unchanged lyric times avoid renderer writes.
- A native network worker fetches lyrics from [LRCLIB](https://lrclib.net/docs). It tries an exact match, a cleaned title/artist lookup, and a filtered search when needed: at most three sequential requests. It sends the song title, artist, album if known, and duration. There is one worker, one queued request, eight cached tracks, and a 256 KB response limit. Errors and missing lyrics have explicit states; rate-limit cooldowns are honored. A recording whose duration differs by more than three seconds is shown as untimed lyrics, rather than guessing its timing.
- This first provider uses line-synced LRC, or plain lyrics when timing is absent. Contradictory partial timing is checked against the same record's fuller vocal text; remaining bounded lookups can find complete compatible timing, otherwise the full text is clearly marked as untimed. Sparse songs are not rejected from cue count or duration alone. The app estimates word timing locally. Translations and a native library API are not implemented in this player. The music website handles signed-in library browsing. A matching recording is not always available.
- YouTube Music controls the media it serves. Using its site can still load video and consume substantial memory; a small APK alone does not establish low runtime memory use. Website markup changes may require adapting the remote/metadata selectors.

## Validation

```sh
node --test tests/*.test.cjs
node --check app/src/main/assets/tv.js
./scripts/check-java.sh
./scripts/check-matcher.sh
./scripts/check-provider.sh
./scripts/check-sign-in.sh
./scripts/check-native-provider.sh
./scripts/check-native-queue.sh
./scripts/check-artwork.sh
./scripts/build.sh testDebugUnitTest assembleDebug lintDebug
python3 scripts/check-browser.py
```

Parser checks cover repeated timestamps, offsets, instrumental gaps, malformed tags, missing duration, and a maximum of 1,000 rendered lines. The lightweight Java check compiles the retained legacy sources against an Apache-licensed Android 11 framework jar with a 512 MB compiler heap. Gradle compiles and lints the complete native integration. The Media3 tests use Robolectric on the laptop with one test JVM and a 384 MB heap limit. The browser check exercises the legacy renderer and both offline previews in Firefox. It checks navigation, filtering, dialogs, seeking, queue changes and undo. Android Views and WebView behavior need separate verification. The renderer has a pinned provenance manifest and a standalone rebuild under `app/src/main/assets/lyrics/rebuild.mjs`. See [third-party notices](THIRD_PARTY_NOTICES.md).

The native-provider check uses sanitized public search, artist, album and playlist-style JSON fixtures, runs offline after the shared framework jar is prepared, and limits the compiler to 256 MB and test JVM to 128 MB. Its 122 catalogue checks cover row metadata, duration and video identity, malformed/private rows, duplicates, nested containers, selected album editions, recommendation exclusion, continuations and album-cover fallback. The 55 artwork URL checks, 144 queue/checkpoint checks, 93 stream-selection/budget checks and 112 WebM/VP9-header checks also pass, for 526 native checks total. `./scripts/check-native-streams.sh` verifies resolution caps, muxed/adaptive selection, lower-quality fallback and codec/frame-rate limits. Search is bounded at 60 results and albums at 200 tracks with three continuation requests. The library-shaped fixture uses public album metadata; it does not certify account authentication or capture private library contents.

Hardware checks on this TCL use Android TV 11 and Android System WebView 157. The visible cursor and complete playback strip have been observed on-device; aespa's LEMONADE lyrics were fetched and rendered. YouTube's ES5 custom-element adapter requires constructing Braccato's registered class directly, rather than using `document.createElement` for that tag.

The 0.3 review includes 134 Firefox checks, four parser tests, 25 matching checks, Android compilation, and Android lint. Physical TV checks cover collapsed/expanded controls, Search and cancellation, playback-preserving Search/Home, Play/Pause, Next/Previous, seeking and lyric-line seeks, artwork, lyrics open/close, Home/resume, the Account/More/Remote guide dialogs, and network error/retry recovery. Untimed and error lyric presentations were also injected as controlled fixtures, visually reviewed, and restored through the real native lyric lookup. That earlier review did not cover Google account sign-in or every upstream website variation.

The TV review caught a host-page CSS sizing mismatch, an unwanted before-unload prompt during Search, and the initial dialog focus indicator; these were corrected. Local screenshots and JSON check reports are under ignored `.tools/design-qa/`.

The 0.4 browser review passes 173 Firefox checks, including native motion, reduced-motion and capability fallbacks, immediate manual scrolling after engine scrolling, Follow recovery, paused clock cleanup, and preserved renderer DOM. A fixture reproducing YouTube Music's missing animation timing method also verifies Follow, paused seeks, and zero caught renderer exceptions. Matching checks cover incomplete timing corroboration, and provider policy checks cover full-text fallback, recording duration, and conflicting instrumental flags. A live LRCLIB record for Hearts2Hearts' Pretty Please contained one timed opening cue and 86 lines of plain text; this is now treated as incomplete timing rather than a complete synchronized song.

The 0.5 account flow has 31 focused navigation/redaction checks. Hardware testing completed direct Google sign-in with the system identity, verified `LOGGED_IN` in the actual player after a page reload and a cold restart following the 0.5 upgrade, opened the signed-in Library, and rendered all 93 LEMONADE lyric lines during playback. The normal Account flow returned automatically to Music; Cancel preserved the existing player page. The original diagnostic hang was our navigation filter blocking Google's regional `/accounts/SetSID` redirect, not a captured crash or ANR. External TCL-browser sign-in was also verified, but did not transfer to the player. The production activity accepts the exact regional host and logs no redirect query values.

Short TCL playback samples of LEMONADE around 32–43 seconds measured 0.53 seconds of JavaScript execution before these changes and 0.39 seconds in the final compatible build, over ten seconds each. Overall main-thread task time was 4.04 versus 4.45 seconds and frame pacing remained variable, so these samples do not establish an overall frame-rate improvement. They include profiling overhead and are not sustained results. Per-line motion, full-line fades, and even the decorative marker transition cost more on this TV, so the final design uses native scrolling and a static marker. Raw local samples are in `.tools/performance/`.

For sustained performance validation, run 15–30 minutes of playback and inspect memory and frame statistics:

```sh
.tools/android-sdk/platform-tools/adb shell dumpsys meminfo dev.ytmusictv
.tools/android-sdk/platform-tools/adb shell dumpsys gfxinfo dev.ytmusictv framestats
```

WebView rendering also runs in a separate process, so include its memory when profiling. Sustained TV RAM and frame-rate results have not been recorded yet.

Google documents its [sign-in browser requirements](https://developers.google.com/identity/siwg/best-practices). Android documents [TV remote and launcher requirements](https://developer.android.com/training/tv/get-started/create) and the [pinned build-tool compatibility](https://developer.android.com/build/releases/agp-8-7-0-release-notes).
