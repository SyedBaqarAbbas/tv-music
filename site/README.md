# TV Music guide

## Preview locally

Run these commands from the repository root with Python 3.

```sh
python3 site/build.py
python3 -m http.server 8000 --bind 127.0.0.1 --directory _site
```

Open [the local guide](http://127.0.0.1:8000/). After editing the source in `site/`, rerun the build in a second terminal and refresh. The build checks internal links and writes the static site to `_site/`.

## Publish on GitHub Pages

1. In the repository’s **Settings → Pages**, under **Build and deployment**, [set **Source** to **GitHub Actions**](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site#publishing-with-a-custom-github-actions-workflow). The [publishing workflow](../.github/workflows/pages.yml) is already included.
2. Once the workflow is on `main`, changes there to `site/`, `dev/color-study/fonts/` or the workflow itself trigger a deployment. To publish manually, choose **Actions → Publish TV Music guide → Run workflow** and select `main`.
3. Follow the deployment link in the completed run. The default address is [syedbaqarabbas.github.io/tv-music/](https://syedbaqarabbas.github.io/tv-music/).
