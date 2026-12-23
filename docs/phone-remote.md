# Control TV Music from a phone

Open **Connect phone** on the TV’s top bar or in **Preferences**. Playback stays on the TV.

1. Join the home Wi-Fi on the phone. The TV can use Wi-Fi or Ethernet.
2. Scan the QR code or type the whole address under it into the browser. Include the port.
3. Enter a recognizable name and choose **Request access**. Match the six digits on both screens. On the TV, move up from **Done**, select **Allow** beside the matching code and press OK. Deny unexpected requests.
4. Choose **Done** to keep listening. Reopen **Phones** to grant playlist access, remove a phone, disconnect everyone or turn off the listener.

Each request expires after two minutes. Up to four approved or pending phones can share a session. Closing the panel cancels pending requests. Approvals end on revocation, after twelve hours, when the TV network changes or when the native TV activity leaves the foreground. The app starts with phone control off. Leaving the webpage never stops playback. Choose Disconnect on the phone before closing a tab to free its slot immediately.

## Listen together

**Playing** shows the TV position, playback controls, repeat and shuffle. Choose **Use audio** or **Use video** to change how the TV plays the same recording. The picture appears in Now Playing if available. To play a different edit, select it in Videos. Restart returns to the beginning. If a recording fails, choose Retry. Search and streaming need the TV’s internet connection. Pairing, local list management and queue edits can use the home network alone.

**Search** opens in Songs. Switch to Videos, Artists, Albums or Playlists to reuse your query. Each phone browses independently. The TV prepares the first few song or video results when cache space allows. Leave a track’s actions open to prioritize it. All streaming and preloading stay on the TV. Paste a public YouTube or YouTube Music playlist link to open its tracks. Review the list and load further pages if offered. Tap the circles in the order you want, then choose **Review**. If a page is incomplete or songs are unavailable, retry or select individual songs. Tap a song title to see its actions.

**Queue** keeps the current song above upcoming entries. Tap **⇅** between Save queue and Clear upcoming to reverse the upcoming songs. Tap again to flip them back. Drag a handle or choose Move up or Move down in the song menu. The most recent removal or clear can be undone for 15 seconds. History counts toward the 200-entry limit. Play next inserts a selection before previous upcoming requests. Add to queue preserves playback and pause state. Replace queue and play requires confirmation. Check the refreshed order if another phone changed the queue.

**Playlists** separates TV copies from YouTube Music. Open **Phones → Access** on the TV and enable **Manage TV playlists** to save, rename, reorder or delete TV copies. Use **Queue → Save queue** for the current song and everything upcoming, or **Save or add to playlist** for a selection. Phones with TV playlist access share the lists shown under **Playlists** in the TV sidebar. Reopen a list after another device changes it, or choose **Refresh** on the TV. The app stores up to 100 TV playlists of 200 songs each. Duplicates and order survive restarts and in-place upgrades. Clearing app data or uninstalling removes them.

Each copy has its own order and revision. Editing a saved copy leaves playback untouched. All approved phones can see music added to the shared queue, including selections from private lists.

## Connection and privacy

- Use the default HTTP remote only on a trusted home network. Someone able to monitor or alter traffic on that network could see session keys, local lists and commands or impersonate a controller. Never expose port 8787 to the internet. See [OWASP transport guidance](https://cheatsheetseries.owasp.org/cheatsheets/Transport_Layer_Security_Cheat_Sheet.html).
- The QR code contains only the listener address. The tab keeps a random session key in session storage and sends it in a request header. The app keeps Google cookies, stream URLs and session keys out of pairing links. The listener checks Host, Origin, content type and a custom header for API requests. The TV checks permissions and sequence numbers before commands. See [OWASP session management](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html).
- HTML, CSS, JavaScript and cover images come from the TV. The TV retrieves covers only from recognized catalogue hosts and limits their size, concurrency and cache. The page has no analytics, external QR service or cloud relay.
- If the page fails to open, keep the TV app visible, check the exact address, allow local network access in the browser and avoid isolated guest Wi-Fi. Use a private IPv4 network. Reopen Connect phone after a network change. Never bypass a browser certificate warning.
- Locking the phone or switching tabs suspends polling. When the page returns it refreshes before enabling commands. Review the TV state before retrying an interrupted action. The page never automatically resubmits pending edits.

## Optional YouTube Music setup for developers

The default HTTP configuration disables account playlists. The app’s existing liked-songs sign-in and the TV’s system account are separate from the [Google limited-input device grant](https://developers.google.com/identity/protocols/oauth2/limited-input-device). The remote never asks for a Google password.

Provision these files in the TV app's private files directory through a trusted deployment process. Keep real values outside version control, screenshots, logs and the APK.

| File | Contents |
| --- | --- |
| `phone-remote.p12` | One private key and complete certificate chain for an owner-controlled DNS name. Use a certificate already trusted by the target phones. The DNS name must appear explicitly in the certificate and resolve to the TV’s private address on the home network. |
| `phone-remote.properties` | Java properties `hostname` and `password` for the DNS name and PKCS#12 password. For account features also set `client_id` and `client_secret` from a Google TV and limited-input device OAuth client with the YouTube Data API enabled. |

Invalid configured identity settings prevent startup. With valid settings, the QR code uses HTTPS. The TV keeps the Google access token in memory for the session. On the TV, choose **Link YouTube Music**, follow Google's device instructions and confirm the intended channel. Enable **View account playlists** or **Edit account playlists** separately per phone. Editing includes viewing. Every write needs confirmation on the TV for that particular batch. Disconnecting the account ends the local grant. Reauthorize on the TV after expiry.

Use **Save a copy to YouTube Music** on a TV playlist or choose YouTube Music in the save menu. New lists are private. The editor reads back the playlist and compares titles and track order. If a batch stops partway, review the refreshed destination. Retry is offered only when the saved tracks match the beginning of the intended list, and adds only the missing tracks. After a verification failure reopen the destination before trying again.

The [YouTube playlist listing API](https://developers.google.com/youtube/v3/docs/playlists/list) returns owned playlists for the authenticated channel. Lists saved from other creators may need to be opened by public link. Account browsing currently shows up to 200 lists and previews up to 200 items per list. Incomplete or unavailable lists are read-only. Provider permissions, ordering rules and quota can limit changes. The app does not publish or delete account playlists. See [creation](https://developers.google.com/youtube/v3/docs/playlists/insert), [metadata updates](https://developers.google.com/youtube/v3/docs/playlists/update) and [item ordering](https://developers.google.com/youtube/v3/docs/playlistItems/update).

## Verification

Run these checks sequentially on a development laptop.

- `./scripts/check-phone-remote.sh` tests approval, expiry, permissions, selection isolation, replay handling, HTTP request boundaries, an isolated TLS listener and simulated Google playlist edits. The temporary loopback identity never enters a device or browser trust store.
- `python3 scripts/check-phone-browser.py` uses the Python Playwright package with local Chromium and WebKit engines. The tests use offline fixtures at 320 and 390 CSS pixels and save screenshots in `.tools/phone-remote/`. Pass `chromium` or `webkit` to run one engine.
- `./scripts/build.sh assembleDebug lintDebug` builds the APK and checks Android integration.

See the [acceptance plan](phone-remote-requirements.md). Browser-engine and simulated API tests cannot establish end-to-end behavior on physical phones or the visibility and order of changes in YouTube Music. Validate those on a designated test account before enabling the integration for household use.
