# Control the TV from a phone

The phone is a remote. Music and video play on the TV. You only need a browser and a trusted home network. The default connection is unencrypted, so avoid public Wi-Fi and never forward port 8787 to the internet.

## Connect

1. Join your home Wi-Fi on the phone. The TV can use Wi-Fi or Ethernet on the same network.
2. Open **Connect phone** on the TV’s top bar or in **Preferences**. Leave that panel open.
3. Scan the QR code or type the full address under it into your phone’s browser, including the port. Enter a **Phone name** and tap **Request access**.
4. Compare the six digits on both screens. On the TV, move up from **Done** and choose **Allow** beside the matching code. Deny unexpected requests.
5. Choose **Done**. Approved phones stay connected. Pending requests are cancelled.

## Play music together

Each phone can **Search** independently. You can also paste a public YouTube or YouTube Music playlist link into Search. Tap a song for actions, or tap the circles beside several songs in the order you want and choose **Review**.

- **Play next** puts your selection after the current song. **Add to queue** puts it at the end.
- **Replace queue and play** asks for confirmation before starting a new queue.
- Under **Queue**, drag a handle to reorder songs or tap a song and choose **Move up** or **Move down**.

Everyone connected can see and change the shared queue. If another person edits it while you’re making a change, check the new order before trying again.

## Save a playlist on the TV

1. On the TV, open **Phones → Access** beside your phone and turn on **Manage TV playlists**.
2. On the phone, choose **Queue → Save queue**, or select songs and tap **Review → Save or add to playlist**.
3. Choose **Create · On this TV** or **Add to existing · On this TV**.

Open **Playlists → On this TV** to edit a list. These are the same [playlists you see on the TV](usage.md#save-music-on-this-tv). YouTube Music account playlists require [separate developer setup](phone-remote-requirements.md).

## Check playback logs

1. On the TV, turn on **Preferences → Playback logs** before retrying a song. Logging starts off. The TV keeps the latest 100 events even if the app restarts.
2. [Connect your phone](#connect) on the same trusted network. On the TV, open **Phones → Access** beside that phone and turn on **View playback logs**.
3. With the app open on the TV, choose **Playing → Playback logs** on the phone. The newest event is at the bottom. Tap **Refresh** to check again.

Look near the time of the interruption. Times are in UTC. A `PLAYBACK_FAILED` event can include a player error code and a cause such as `DNS`, `TIMEOUT` or `HTTP_403`. An `AUTO_RETRY` followed by `READY` means the player was able to prepare again.

The TV saves event types, timestamps and error codes locally. The log excludes song details, addresses, account information and raw error messages. There’s no automatic upload. Only phones with the separate log permission can request it. If you reconnect, grant access again.

Turn off **View playback logs** to revoke one phone’s access. Turn off **Preferences → Playback logs** on the TV to stop recording, clear the saved log and revoke log access for all phones.

## Disconnect or reconnect

Choose **Disconnect** on the phone. On the TV, use **Phones** to remove a phone, disconnect everyone or turn off phone control.

- **Page won’t open?** Keep the app visible, check the address and allow local network access in the browser. Guest Wi-Fi may block connections between devices.
- **Request expired?** Try again within two minutes. Up to four phones can be connected or waiting for approval at once.
- **Asked to reconnect?** Approvals expire after 12 hours, when the TV changes networks or when you leave the TV app.
