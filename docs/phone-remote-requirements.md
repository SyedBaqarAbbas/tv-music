# Phone remote for developers

For everyday use, follow [Connect a phone](phone-remote.md). The default build supports local playback controls, search, the shared queue and TV playlists without any credentials or Google Cloud setup.

## How commands reach the TV

[RemoteHost](../app/src/main/java/dev/ytmusictv/nativeapp/remote/RemoteHost.java) starts the listener when the pairing panel opens. [LanServer](../app/src/main/java/dev/ytmusictv/nativeapp/remote/LanServer.java) serves the [browser client](../app/src/main/assets/remote/) on port 8787. The QR code carries the address only. Each approved browser tab keeps its own session key and search results.

The server checks the host, origin and API request headers. [Phones](../app/src/main/java/dev/ytmusictv/nativeapp/remote/Phones.java) tracks permissions and command sequence numbers. [PlayerRemote](../app/src/main/java/dev/ytmusictv/nativeapp/remote/PlayerRemote.java) sends changes to the same player the TV uses. Stale queue or playlist edits require a refresh. When a hidden tab becomes visible, it refreshes the current state before re-enabling controls.

Default HTTP traffic exposes commands and session keys to anyone who can monitor the connection. Use a trusted private IPv4 network. The TV drops approvals when the app leaves the foreground or the TV changes networks.

## Optional HTTPS and account playlists

The default remote has no access to account playlists. This feature uses a separate [Google device grant](https://developers.google.com/identity/protocols/oauth2/limited-input-device) from the TV app’s liked songs sign-in.

1. Point a DNS name you control at the TV’s private IP. Obtain a certificate trusted by the phones, with that exact DNS name in the certificate’s subject alternative names.
2. Place the following two files in the TV app’s private files directory (`Context.getFilesDir()`) through your deployment process. Keep credentials out of source control, logs, screenshots and the APK.

| File | Contents |
| --- | --- |
| `phone-remote.p12` | PKCS#12 file containing one private key and the complete certificate chain |
| `phone-remote.properties` | Java properties `hostname` and `password` for that DNS name and keystore. For account access, include `client_id` and `client_secret` from a TV and limited-input device OAuth client with the YouTube Data API enabled. |

Turn phone control off and back on. Verify that the address starts with `https://`. If [RemoteConfig](../app/src/main/java/dev/ytmusictv/nativeapp/remote/RemoteConfig.java) cannot load the configured identity, the listener stays off. Resolve any certificate warning before pairing.

On the TV, choose **Link YouTube Music**, follow Google’s instructions and check the channel name. Under **Access**, grant **View account playlists** or **Edit account playlists** per phone. Editing includes viewing. Confirm each batch of changes on the TV. The access token lives in memory for the session. Disconnect the account to end access.

New account playlists are private. The editor reads back the title and track order after a write. If only the first part was saved, retry adds the missing tracks. If verification fails, reopen the destination and inspect it before trying again. The app cannot publish or delete account playlists.

## Configure Spotify once for the project

The remote opens a standalone HTTPS transfer page on GitHub Pages. The page uses [authorization code with PKCE](https://developer.spotify.com/documentation/web-api/tutorials/code-pkce-flow) with the read scopes `user-library-read` and `playlist-read-private`. It reads only song metadata from Liked Songs and playlists owned by the signed-in user. A separate tab returns the code through a same-origin browser channel. The verifier and Spotify access token stay on the secure page. The phone remote receives the selected list via a message bound to the requesting window and origin. The TV sees only the searches and playlist edits the user confirms.

1. Create a Web API app in the [Spotify Developer Dashboard](https://developer.spotify.com/dashboard). Register `https://syedbaqarabbas.github.io/tv-music/spotify.html` as a redirect URI. For forks, change the page address in [spotify-import.js](../app/src/main/assets/remote/spotify-import.js) and register that exact HTTPS URL instead.
2. In the GitHub repository, set the Actions variable `SPOTIFY_CLIENT_ID` to the public client ID. Never put a client secret here. Run the **Publish TV Music guide** workflow on main after changing the variable. Pages includes the public ID when building the sign-in page.
3. Add test users under User Management in Spotify’s dashboard. Check [Spotify access tiers](https://developer.spotify.com/personal/documentation/web-api/concepts/access-tiers) before distributing the integration. Personal access requires a Premium owner and limits who can sign in.

### TV and optional Android companion

The native [TV](../app/src/main/java/dev/ytmusictv/nativeapp/spotify/TvAuthorization.java) and [phone companion](../companion/src/main/java/dev/ytmusictv/spotify/ConnectActivity.java) use the project’s public client ID. If you use your own registration, update both client IDs and the hosted page settings together. Leave secrets out of the builds.

- For TV-only access register `http://127.0.0.1:8765/callback`. A listener bound to the TV’s loopback interface waits up to five minutes for the matching request. The TV stores the refresh token in an encrypted file with an Android Keystore key, excluded from backups. It refreshes access on demand.
- For Android sign-in register `dev.ytmusictv.spotify://auth/callback`. Run `./scripts/build.sh :companion:signingReport :companion:assembleDebug` and add the package `dev.ytmusictv.spotify` and the matching SHA-1 certificate fingerprint in the dashboard. Install `companion/build/outputs/apk/debug/companion-debug.apk` on the phone. Register the release certificate separately if publishing.
- The [Spotify Android authorization library](https://github.com/spotify/android-auth) handles app sign-in. The phone companion receives a challenge and sends a one-time code back to the fixed HTTPS page in a URL fragment. The verifier remains in the original browser tab. For a fork, also update the return page address in ConnectActivity.
- Test with `./scripts/build.sh :app:testDebugUnitTest :companion:testDebugUnitTest`. The browser suite in [development](development.md) simulates the companion return. On hardware, test sign-in and cancellation in the default browser, TV reconnection after a restart and disconnect.

## What to test on hardware

Run the [local checks](development.md) first. They simulate account changes and use a temporary HTTPS identity. Live account access still needs a dedicated test account.

- Connect two phones. Revoke one during playback and verify the other can still control the queue. Deny a playlist edit and check that nothing changed.
- Edit duplicate entries from both phones. Test a stale move during a track change, a lost response and a full queue. Check the TV copy after a restart.
- With a test account, verify a private copy in YouTube Music, including track order. Interrupt a write and check that retry avoids duplicates.
- Try four phones for 30 minutes. Compare memory and slow frames with phone control disabled. Targets are a usable page within 3 seconds, 95% of local commands acknowledged within 500 ms and visible updates within 1 second. Measure streaming startup separately.
