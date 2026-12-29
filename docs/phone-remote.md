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

## Import Liked Songs or a playlist from Spotify

1. [Get a Spotify snapshot](spotify-export.md) or unzip your Spotify Account data. Use **YourLibrary.json** for Liked Songs and **Playlist1.json** or other numbered playlist files for playlists you own.
2. On the TV, open **Phones → Access** and enable **Manage TV playlists** for your browser. On the phone or computer, choose **Playlists → On this TV → Import from Spotify → Choose JSON files**.
3. Select a list. For more than 200 songs, choose a part. Check the preview and tap **Match**. Leave the remote visible. The browser reads the files locally and sends the selected song titles and artists through the TV to YouTube Music for matching.
4. Check the results. You can select a different recording or skip a song. Select **Review and save**, check the count and confirm **Create playlist**. Every saved part becomes a separate [TV playlist](usage.md#save-music-on-this-tv).

To update a TV copy, import a fresh file, select the matching **Replace** option and confirm **Replace playlist**. This overwrites the entire TV copy. If the list has skipped or unmatched entries, you can only create a new playlist. Changes to TV playlists never change your Spotify library.

## Save a playlist on the TV

1. On the TV, open **Phones → Access** beside your phone and turn on **Manage TV playlists**.
2. On the phone, choose **Queue → Save queue**, or select songs and tap **Review → Save or add to playlist**.
3. Choose **Create · On this TV** or **Add to existing · On this TV**.

Open **Playlists → On this TV** to edit a list. These are the same [playlists you see on the TV](usage.md#save-music-on-this-tv). YouTube Music account playlists require [separate developer setup](phone-remote-requirements.md).

## Disconnect or reconnect

Choose **Disconnect** on the phone. On the TV, use **Phones** to remove a phone, disconnect everyone or turn off phone control.

- **Page won’t open?** Keep the app visible, check the address and allow local network access in the browser. Guest Wi-Fi may block connections between devices.
- **Request expired?** Try again within two minutes. Up to four phones can be connected or waiting for approval at once.
- **Asked to reconnect?** Approvals expire after 12 hours, when the TV changes networks or when you leave the TV app.
