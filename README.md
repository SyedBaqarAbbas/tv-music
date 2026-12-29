# TV Music

TV Music is an unofficial YouTube Music player for Android TV and Google TV devices running Android 8.0 or later. Use your TV remote to play music, browse artists and albums, and follow synced lyrics. Search and playback need an internet connection. Signing in is optional.

[**Take the interactive tour →**](https://syedbaqarabbas.github.io/tv-music/) Try the remote, jump between synced lyrics and rearrange a sample queue in your browser. The demos are silent and work without a TV.

## Get started

- [Build and install the app on your TV](docs/install.md) using a computer. Once installed, the TV streams music on its own.
- [Try the offline browser preview](docs/development.md) with a keyboard if you don’t have a TV handy. The preview uses sample data and plays no audio.

## Play your first song

1. Open **Music for TV** and select **Search** in the top bar. In Classic, choose **Home → Find music**.
2. Type a song title and select **Search**, or choose **Voice** if your TV supports it.
3. Use the arrows to highlight a result and press **OK**. Press **Back** to keep browsing while it plays.

Hold **OK** on another song to queue it or add it to a playlist. Find **Favourites** and **Playlists** in the sidebar. If it’s collapsed, press **Menu**. Choose **Follow** on an artist’s page to save it under **Home → Followed artists**.

These lists stay on the TV across account changes. If you sign in, you can also browse up to 60 YouTube Music likes. Some restricted tracks won’t play even when you’re signed in.

The [listening guide](docs/usage.md) covers playback, lyrics and managing your library. To let someone else choose the next song, [connect a phone](docs/phone-remote.md) on your home network. Copy Spotify Liked Songs and playlists [directly on the TV](docs/usage.md#connect-spotify-on-the-tv) or through the [phone remote](docs/phone-remote.md#import-liked-songs-or-a-playlist-from-spotify).

## For developers

The Android app uses Java, Android Views and Media3. To update the interactive tour, see the [site guide](site/README.md). Start with [development and testing](docs/development.md) or read [how the player works](docs/architecture.md). See [TV test results](docs/native-preview-validation.md) for hardware coverage and [third-party notices](THIRD_PARTY_NOTICES.md) for dependencies and licences.
