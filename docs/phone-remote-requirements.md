# TV Music phone remote

**Product requirements · Draft for review · 22 December 2026**

Someone listening on the TV can scan a QR code or type a local web address, search with their phone keyboard and add music without interrupting the current song. Several people can contribute to one queue. The TV plays the music and remains usable with its physical remote throughout.

## First release

The agreed scope includes a mobile webpage, individual TV approval for multiple phones, playback and queue controls, adding existing playlists, saving playlists on the TV, and creating and editing playlists in the user's YouTube Music account. All three playlist workflows are required for the first release.

**Proposed defaults for review** are four simultaneous phones, a two-minute pairing window per request, and approval that lasts until the TV app leaves the foreground. Each phone starts with playback and queue access. The TV owner can grant playlist permissions separately and confirms each batch of account changes.

### A typical listening session

1. On the TV, choose **Connect phone** from Home or Preferences. Music continues. The TV displays its name, a large QR code and the same address in readable text.
2. Open the address in a phone browser on the same home network. Choose **Request access**. A short matching code appears on both screens. Use the TV remote to approve that particular phone.
3. On the phone, search for a song and choose **Play next**. A second approved phone adds an entire playlist. Everyone sees the resulting order, and the current track keeps its position.
4. Save the current song and upcoming tracks as **Friday night** on the TV. With account permission, choose **Save a copy to YouTube Music**, review the destination and confirm. Each copy can then be edited independently.
5. Disconnect one phone or end the session from the TV. The queue, saved playlists and playback remain intact.

## Connecting and disconnecting

| ID | Required behavior |
| --- | --- |
| C1 | Phone control starts off. When enabled, the TV serves the webpage directly on the local network. No phone installation, laptop, browser extension, ADB, port forwarding or cloud relay is required. The phone may use Wi-Fi while the TV uses Ethernet. |
| C2 | Generate the QR code locally from the TV's current reachable address, including the port if needed. The typed link and QR code open the same pairing page. Opening the link alone grants no access. |
| C3 | Accept new pairing requests only while **Connect phone** is open. Show each request with a recognizable device label and matching code. Give the TV owner **Allow** and **Deny**. Requests expire individually. Back dismisses a request without granting access. Never interrupt playback or let a pending request take over a playback key press. |
| C4 | Show connected phones and permissions on the TV. Allow individual revocation, **Disconnect all** and **Turn off phone control**. A phone can disconnect itself. Revocation takes effect before the next command and leaves other approved phones connected. At capacity, show a clear explanation. |
| C5 | Closing the pairing panel keeps approved phones connected. Locking a phone or switching tabs may interrupt the connection. On return, reconnect while approval is valid and refresh state before enabling edits. Show **Reconnecting**, **Disconnected** or **Approval required** as appropriate. |
| C6 | On TV network change, app exit or restart, invalidate approvals and stop the listener. Recalculate the address when re-enabled. Explain how to retry if the TV is offline, a guest network isolates devices or the phone blocks local access. |

## Mobile webpage

Support Safari on iPhone and Chrome on Android. Use a responsive layout with a persistent TV name, connection status and compact playback controls. Primary actions must remain accessible at 320 CSS pixels wide, with readable labels, visible focus, screen-reader names and touch targets of at least 44 × 44 CSS pixels. Offer buttons for every drag action.

| View | Actions and feedback |
| --- | --- |
| **Now playing** | Show cover, title, artist, elapsed time, duration and playing, paused, buffering or error state. Provide Play, Pause, Previous, Next, Restart, seek, shuffle, repeat and Retry. Disable unavailable commands and explain playback failures. |
| **Search** | Search songs, artists, albums and playlists. Browse releases and track lists. Support multi-select in a visible order. Show loading, empty, partial and retry states. Searching on one phone must preserve every other device's search and TV focus. |
| **Queue** | Pin the current song above upcoming entries. Show actual playback order, including shuffle. Play a selected entry, move upcoming entries, remove, undo, clear upcoming music and save the queue. Provide drag handles and Move up/down buttons. |
| **Playlists** | Separate **On this TV** from **YouTube Music**. Show name, source, count when known, editability and any incomplete results. Let the user inspect the songs and destination before committing a change. |

Phone browsing must leave the TV's current screen, lyrics, video mode and D-pad focus alone. Playback commands may update the playing track and transport state. Closing the browser never stops the music. With the internet down, local pairing, queue editing and TV playlist management remain available. Explain when search or playback needs internet access.

## Queue rules

| Action | Expected result |
| --- | --- |
| **Play now** for a song | Insert and start the song. Preserve the remaining queue. |
| **Play next** | Insert the selection immediately after the current song in the displayed selection order. A later Play next request goes ahead of earlier requests. |
| **Add to queue** | Append the selection in order. Preserve the current position and paused state. With an empty queue, prepare the selection and wait for Play. |
| **Replace queue and play** | Show the selection size and what will be replaced. Require confirmation, replace the entire queue and start the first song. Cancel leaves everything unchanged. |
| **Move, Remove, Clear upcoming** | Only upcoming entries are editable. Confirm Clear. Offer the existing 15-second Undo for the latest removal or clear, including the affected song or count. An expired or superseded Undo must never restore a different edit. |

The TV is the authority for all changes. Use queue entry identities so two copies of one song can be moved independently. Keep the existing **200-entry limit**, including retained history. Validate a batch before applying it. If 12 songs are selected with 8 spaces left, report both numbers and offer a smaller selection or explicit replacement. Never silently truncate a playlist.

Every approved phone and the TV must converge on the same result. Apply simultaneous requests in TV acceptance order. Retrying an unacknowledged command must not insert a second copy. If a song advances, a move conflicts or a replacement preview becomes stale, refresh the affected view and ask the user to review it again. Never replay queued changes blindly after reconnecting.

## Playlist requirements

| ID | Workflow | Required behavior |
| --- | --- | --- |
| P1 | Use an existing playlist | Find public playlists by search or paste a supported YouTube or YouTube Music playlist link. Browse saved account playlists with permission. Preview ordered tracks, fetch additional pages as needed and offer Play next, Add to queue, Replace queue and play, or a selected subset. |
| P2 | Save on this TV | Create a named playlist from selected songs, an album, an existing playlist or the current song plus upcoming queue. Allow rename, add, reorder, remove and confirmed deletion of a TV copy. Keep duplicates and order across restarts and app updates. This works without an account. |
| P3 | Create or edit in YouTube Music | After owner authorization, create a private playlist, save a copy of a TV playlist or queue, rename an owned playlist, and add, remove or reorder songs where permitted. Show read-only lists clearly. Preserve unrelated metadata and privacy settings. Whole-account-playlist deletion and publishing are outside this release. |
| P4 | Keep destinations independent | Adding a playlist copies its current track order into the queue. Editing a saved playlist leaves the active queue and other copies unchanged. Saving to a different destination is explicit. Show which copy changed. If another editor changed the list, refresh and request review before overwriting their work. |
| P5 | Handle partial results | Identify unavailable tracks and incomplete pages before adding. Offer retry or explicit selection of available tracks. If an account write partly succeeds, read back the destination, show what changed and allow retry of only the missing changes. Never claim success until verified. |

### Account access

The owner can grant a phone **Manage TV playlists**, **View account playlists** or **Edit account playlists**. Editing requires view access. Pairing by itself exposes only public discovery, playback and the shared queue. Explain that everyone with queue access can see tracks added to it. Make clear that playlists saved on the TV are shared with other phones granted TV playlist access.

For account changes, show the target account, playlist and proposed changes to the owner on the TV for confirmation before each batch. The local phone page must never ask for Google credentials. Account changes or sign-out revoke account permissions and clear private results on connected phones. Denied or expired authorization must leave public search, playback and TV playlists available.

The current native app reads a limited liked-songs list. Account playlist support needs a separate authorization and integration check. Google documents [TV authorization](https://developers.google.com/identity/protocols/oauth2/limited-input-device), [playlist creation](https://developers.google.com/youtube/v3/docs/playlists/insert), [playlist updates](https://developers.google.com/youtube/v3/docs/playlists/update) and [item ordering](https://developers.google.com/youtube/v3/docs/playlistItems/update). Verify the result in [YouTube Music itself](https://support.google.com/youtubemusic/answer/7205933?hl=en), including visibility, ownership and ordering. A successful API response alone is insufficient.

## Privacy, network and lifecycle

- Serve the page and its assets locally. Keep the control path on the home network. Catalogue, streaming and account requests still use the TV's internet connection. No public endpoint, analytics or external QR service.
- Require separate, expiring sessions for each approved browser. Validate permissions on every action. Keep credentials, Google cookies, signed stream URLs and reusable control tokens out of links, logs and screenshots. Follow [OWASP session guidance](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html).
- Reject unapproved origins and hosts, cross-site actions, invalid inputs and excessive pairing attempts. Accept playlist identifiers or recognized playlist links only. Never fetch arbitrary addresses supplied by a phone. Apply [OWASP request protections](https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html).
- Validate the local connection design on both target browsers before handling private data. Require authenticated, encrypted transport for private results and account changes. Do not ask users to bypass certificate warnings or install certificates. Document the protection available to local controls and any remaining exposure using [OWASP transport guidance](https://cheatsheetseries.owasp.org/cheatsheets/Transport_Layer_Security_Cheat_Sheet.html).
- Stop accepting requests and release network resources when disabled or when the TV app leaves the foreground. Existing background audio behavior stays unchanged. Avoid continuous work while paused, while lyrics are hidden or when no phone is connected. A paired phone must never gain ADB, system settings, microphone, power or unrelated app control.

## Integration and performance

Reuse the [playback service](../app/src/main/java/dev/ytmusictv/nativeapp/playback/NativePlaybackService.java) and [queue commands](../app/src/main/java/dev/ytmusictv/nativeapp/playback/NativePlaybackCommands.java). Keep one player and one live queue. Preserve the app-only MediaSession permissions. Expose a limited set of validated phone actions. Extend the [catalogue provider](../app/src/main/java/dev/ytmusictv/nativeapp/provider/NativeMusicProvider.java) for playlists and isolate concurrent searches so its existing cancellation behavior cannot discard another user's work.

Keep the Android package small, use platform APIs where practical and bound request sizes, workers, memory and artwork caching. Keep the existing 8 GB laptop build budget, one Gradle worker, 1 GB JVM heap and no persistent daemon.

**Proposed targets** on the TCL Android 11 TV with four phones connected are a usable pairing page within 3 seconds, 95% of local command acknowledgments within 500 ms and visible state updates within 1 second. Measure streaming startup and provider latency separately. Compare app memory, slow frames and idle work with phone control off and on. These are targets pending hardware tests.

## Acceptance tests

| Test | Pass condition |
| --- | --- |
| Pair and revoke | Join one iPhone by QR and one Android phone by typed link. Deny a third request. Verify an expired request, a copied URL and a revoked session cannot control playback. The remaining phone still works. |
| Permission boundaries | Give one phone account editing access and leave the other at its defaults. Verify the second phone cannot read private playlists or write to either destination. Deny an account change on the TV and verify that nothing changed. |
| Shared playback | Pause on one phone, seek on the other and resume with the TV remote. Both phones show the TV's track and position. A concurrent search leaves the TV's video or lyrics screen intact. |
| Concurrent edits | Start with A playing and B, C upcoming. Add D next and append E, F. Verify A → D → B → C → E → F. Retry the append after a lost response. Edit one duplicate independently and test a stale move during track advance. |
| Queue safety | Exercise shuffle, Undo, clear, cancelled replacement, a full queue and a playlist too large to fit. Check order and playback position through restart with no unexpected autoplay. |
| Playlist round trip | Import a playlist, save a TV copy, edit and reopen after restart. With a designated test account, create and edit a private copy, verify it in YouTube Music and confirm the TV copy and live queue remain unchanged. Test read-only and interrupted writes. |
| Disconnect and recover | Lock a phone, change networks, return to the page, leave the app and turn off control. Verify session expiry, fresh state on reconnect and no delayed commands. Test with internet unavailable but the home network working. |
| Regression and load | Use the physical TCL, both phone browsers and the offline preview. Test four controllers for 30 minutes, including simultaneous browsing. Compare with control disabled. Recheck physical remote navigation, voice search, account sign-in, video, lyrics, queue restoration and background playback. Save redacted evidence under `.tools/`. |

## Decisions to validate before implementation

1. Prove that the QR and manually typed address work on both browsers with the required transport protections and no certificate setup.
2. Prove that a TV-authorized test account can create, edit and read back a playlist visible in YouTube Music. Record provider limits, consent requirements and handling of partial writes.
3. Confirm the proposed phone limit, pairing timeout and permission defaults through a household trial. Record any unresolved first-release requirement explicitly.
