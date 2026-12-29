# TV Music guide

## Preview locally

Run these commands from the repository root with Python 3.

```sh
python3 site/build.py
python3 -m http.server 8000 --bind 127.0.0.1 --directory _site
```

Open [the local guide](http://127.0.0.1:8000/). After editing the source in `site/`, rerun the build in a second terminal and refresh. The build checks internal links and writes the static site to `_site/`.

The guide builds and works offline without Spotify credentials. The separate sign-in page opens from **Connect Spotify** on a paired phone. To enable it on a deployment, follow [Configure Spotify once for the project](../docs/phone-remote-requirements.md#configure-spotify-once-for-the-project). The workflow reads the public `SPOTIFY_CLIENT_ID` repository variable at build time.

## Publish on GitHub Pages

1. In the repository’s **Settings → Pages**, under **Build and deployment**, [set **Source** to **GitHub Actions**](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site#publishing-with-a-custom-github-actions-workflow). The [publishing workflow](../.github/workflows/pages.yml) is already included.
2. Once the workflow is on `main`, changes there to `site/`, `dev/color-study/fonts/`, `tests/fixtures/tv-preview/covers/` or the workflow itself trigger a deployment. To publish manually, choose **Actions → Publish TV Music guide → Run workflow** and select `main`.
3. Follow the deployment link in the completed run. The default address is [syedbaqarabbas.github.io/tv-music/](https://syedbaqarabbas.github.io/tv-music/).

## Screenshots

The TV screenshots in `site/assets/screens/` come from the Android views rendered with Robolectric and sample catalogue data. The Jade, Iris and Ember comparisons use `dev/color-study/` with the same cover, font and playback position. The phone screenshots show the packaged browser remote with a simulated TV, using the approach in `scripts/check-phone-browser.py`. Use sample artwork from `tests/fixtures/tv-preview/covers/` and keep personal library data, pairing codes and addresses out of captures.
