# Optional Spotify file import

For direct sign-in, follow [Connect Spotify](phone-remote.md#import-liked-songs-or-a-playlist-from-spotify). The steps below are an alternative if your account cannot use the connection page.

The [playlist importer](phone-remote.md) accepts files from Spotify’s [Account data download](https://support.spotify.com/us/article/understanding-your-data/). Unzip the download and select only the library and playlist JSON files. Keep the rest of the archive private.

For a fresh copy without waiting for that download, the optional Python helper reads your Liked Songs and playlists you own. Each run creates a new file. It makes no changes to Spotify and does not run in the background.

## Set up the optional helper

Use Python 3.9 or newer on a computer with a browser. The helper uses the standard library.

1. Create a personal Web API app in the [Spotify Developer Dashboard](https://developer.spotify.com/dashboard). Spotify requires Premium for the [personal app owner](https://developer.spotify.com/personal/documentation/web-api/concepts/access-tiers).
2. Register `http://127.0.0.1:8765/callback` as a [redirect URI](https://developer.spotify.com/documentation/web-api/concepts/redirect_uri). Copy the public **Client ID**. Keep the client secret out of the command.
3. From this checkout, replace `YOUR_CLIENT_ID` in the command below and run it. Sign in with Spotify in the browser on that computer.

```sh
python3 scripts/spotify_export.py --client-id YOUR_CLIENT_ID
```

Use `--liked-only` for Liked Songs, `--playlists-only` for playlists, or `--playlist-id ID` for one playlist. The ID follows `/playlist/` in the playlist link and ends before any question mark. All three options work independently. Choose one or omit them to export both collections.

## Transfer and refresh

The terminal prints the path to a new `spotify-library-*.json` file in your home folder. Add `--directory PATH` to choose an existing folder. The file contains playlist names, song titles, primary artists and albums. The helper skips local files, unavailable entries and episodes. It preserves order and repeated songs.

Open the paired remote in a browser on the same computer or transfer the file privately to your phone. On the TV, grant **Manage TV playlists** to that browser. Choose **Playlists → On this TV → Import Spotify file**, select the file, and review the matches. Matching sends song titles and artists via the TV to YouTube Music. The TV saves selected matches as local playlists. You can delete the file afterwards.

To refresh a playlist, make a new export and repeat the import. Check the target name and song count before confirming a replacement. A partial match can create a separate list. The remote accepts up to 16 MiB per selection and splits long lists into groups of 200 songs.

## What stays private

The helper uses [Spotify’s authorization code flow with PKCE](https://developer.spotify.com/documentation/web-api/tutorials/code-pkce-flow). It requests `user-library-read` for saved songs and `playlist-read-private` for playlists, and checks the owner before reading playlist items. It listens only on this computer during sign-in. Tokens stay in memory until the helper exits. To revoke the grant, remove your app from [Spotify account access](https://www.spotify.com/account/apps/).

If Spotify reports a request limit, wait for the suggested interval and try again. A failed request leaves your previous files alone. For an offline check using sample data, run `python3 tests/test_spotify_export.py`.
