# TV test record

Use the [development guide](development.md) to reproduce the local checks. The last physical TV session was on 22 December 2026. The newer Favourites, Followed artists and TV playlist screens still need a run with a real remote.

## Local checks on 23 December 2026

At commit `915c4a2`, 72 Android unit tests and 303 Firefox checks passed. The phone remote passed the Chromium and WebKit checks at 320 and 390 pixels wide. The debug APK built successfully. These tests use simulated playback, browser fixtures and local network services. They don’t establish live streaming, device pairing or account access on a TV.

## Earlier hardware results

Tests used a TCL TV running Android 11 with 2 GiB RAM and a 1920 × 1080 interface. The November build reported firmware `V8-R51AT01-LF1V126.020732`.

| Session | What worked | Measurements and limits |
| --- | --- | --- |
| 22 December 2026 | D-pad navigation, live search, album playback, audio and video switching, timed lyrics, queue edits and Undo. An in-place update kept the order and paused position. | Cold launch took 3.65 seconds. App memory was about 95 MiB PSS. The session stayed signed out. |
| 14 November 2026 | Voice search, resuming a saved queue, moving duplicates, clearing and restoring upcoming tracks, and pausing on Home. Sign-in returned an empty library. | App memory was about 110 MiB during playback with lyrics and 120 MiB after mode changes. |
| Artwork and remote checks | Repairing six missing covers preserved the queue and playback position. The keyboard key opened Search and Info opened Lyrics. | The TV intercepted the Web key. Remote shortcuts depend on the model. |
| Preview 0.7.6 | Full-screen controls and seeking worked. Changing from 1080p to 360p while paused preserved the queue and position. | The player stayed at 26,450 ms. |
| Preview 0.8.0 | The hardware decoder rendered 3840 × 2160 VP9 video. Leaving Now Playing stopped video decoding. | The decoder reported 4,394 frames with no drops over about 147 seconds. App memory was about 141 MiB PSS, excluding decoder services. |

Android flagged 53 of 221 UI frames as slow across startup, browsing and playback in December. In a separate 14-second sample with audio and lyrics running, it flagged 4 of 60. The UI drew no new frames during 3.8 seconds paused with lyrics hidden.

These are short samples. The 4K result describes decoded frames. Physical panel resolution and sustained performance remain unverified. On this TV, screenshots can omit the video layer, so the test used PixelCopy to inspect the video surface.

## Next hardware run

1. [Install the APK](install.md) over a build signed with the same key. Check saved songs, artists and playlists after an update and a restart.
2. Navigate with the physical remote, including long presses and Back. Check voice input, a populated account, losing the network and resuming playback.
3. Pair two phones and try [concurrent edits and permission changes](phone-remote-requirements.md#what-to-test-on-hardware).
4. Play music for 30–60 minutes while browsing, changing video quality and opening and closing lyrics. Compare memory, slow frames and decoder drops. The target is for 95% of D-pad presses to move focus in under 100 ms.
