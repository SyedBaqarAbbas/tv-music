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

## What to test on hardware

Run the [local checks](development.md) first. They simulate account changes and use a temporary HTTPS identity. Live account access still needs a dedicated test account.

- Connect two phones. Revoke one during playback and verify the other can still control the queue. Deny a playlist edit and check that nothing changed.
- Edit duplicate entries from both phones. Test a stale move during a track change, a lost response and a full queue. Check the TV copy after a restart.
- With a test account, verify a private copy in YouTube Music, including track order. Interrupt a write and check that retry avoids duplicates.
- Try four phones for 30 minutes. Compare memory and slow frames with phone control disabled. Targets are a usable page within 3 seconds, 95% of local commands acknowledged within 500 ms and visible updates within 1 second. Measure streaming startup separately.
