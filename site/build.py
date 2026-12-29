"""Build the self-contained GitHub Pages guide with Python's standard library."""
from html import escape, unescape
from html.parser import HTMLParser
import json
import os
from pathlib import Path
import re
import shutil
from string import Template
from urllib.parse import urlsplit

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
OUT = ROOT / "_site"
REPO = "https://github.com/SyedBaqarAbbas/tv-music"

# In reading order. The installation instructions are also a standalone entry point.
PAGES = {
    "play": ("Play your first song", "Search by voice, find a live version and explore an artist’s albums.",
             "Start with one artist and line up an entire evening. You can follow along on a connected TV without signing in."),
    "player": ("Lyrics & playback", "Jump to a lyric or switch from audio to video without losing your place.",
               "Go straight to your favourite line, replay a riff and switch to the video right as the solo starts."),
    "library": ("Queue & library", "Reorder the next few songs and save the perfect mix for later.",
                "Keep the current song playing while you move the best tracks to the top. Save the whole set for another night."),
    "phone": ("Phone remote", "Give friends a turn at the controls from any phone browser.",
              "Let friends choose the next song from their own phones. Everyone shares one queue, and the sound stays on the TV."),
    "appearance": ("Themes & layouts", "Match the room to the cover art or create a palette of your own.",
                   "Let the player take its colour from each record. Compare a few looks here, then make one your own on the TV."),
    "inside": ("Inside the player", "See how the TV draws the waveform and keeps four phones in sync.",
               "Follow a song from a search result to the speakers, then see how the TV keeps everyone in sync."),
    "install": ("Install Music for TV", "", "Build the app on your computer once. After that, the TV streams music on its own."),
}
CHAPTERS = list(PAGES)[:-1]
# Each screenshot also works as a direct image link if scripting is disabled.
SCREENS = {
    "index": [
        ("player", "Now Playing", "Wildfire in the Sleek player with a waveform and vinyl sleeve"),
        ("lyrics", "Lyrics", "The current line of Afterglow with its first three words highlighted"),
        ("home", "Home", "Home with album art and a row of liked songs"),
        ("queue", "Queue", "Wildfire playing with three tracks in the queue"),
    ],
    "play": [
        ("classic", "Home", "In Classic, look for Find music above the album covers."),
        ("search", "Search", "Choose Voice or type, then try the filters under the search box."),
        ("classic-player", "Now Playing", "From the playback controls, move up to the album or artist."),
    ],
    "player": [
        ("lyrics", "Synced lyrics", "In Sleek, move right to browse the lines. Choose a timed line to seek."),
        ("afterglow", "Sleek", "Press Up from Play to reach the waveform. Press Down for Lyrics, Video and More."),
        ("classic-player", "Classic", "In Classic, the waveform is below the buttons. Lyrics and Video sit at the top."),
    ],
    "library": [
        ("queue", "Queue", "Reverse changes only the upcoming songs. Try it in the sample queue below."),
        ("playlists", "Playlists", "Open Playlists to play a saved mix or start a new one."),
        ("home", "Home", "Look below Open player for TV favourites and followed artists in Sleek."),
    ],
    "phone": [
        ("phone-join", "Connect", "Name the phone, then request access and compare the code on the TV."),
        ("phone-player", "Now playing", "Once approved, use the transport controls to pause, skip or seek."),
        ("phone-queue", "Queue", "Drag a handle to move a song. Everyone sees the new order."),
    ],
    "inside": [
        ("afterglow", "Waveform", "The TV measures the audio as you listen. Notice how the waveform stops at the playhead."),
        ("lyrics", "Timing", "The same playback clock drives the highlighted words in the lyrics panel."),
        ("queue", "Shared queue", "The TV and every connected phone edit the same queue, one change at a time."),
    ],
    "appearance": [
        ("player", "Wildfire", "Dynamic theme on Android TV. Warm cover art tints the controls red."),
        ("afterglow", "Afterglow", "Same layout, different record. The TV now picks up the blue stage lighting."),
        ("jade", "Jade", "Design preview of Jade, the default fixed theme."),
        ("iris", "Iris", "Design preview of Iris with the same cover and a lavender waveform."),
        ("ember", "Ember", "Design preview of Ember with warm orange highlights."),
        ("settings", "Appearance", "In the TV editor, preview a theme and choose Apply to keep it."),
    ],
}


def render(name, **fields):
    return Template((HERE / f"{name}.html").read_text()).substitute(fields)


def icon(name):
    return f'<svg aria-hidden="true"><use href="#i-{name}"/></svg>'


def current(selected):
    return ' aria-current="page"' if selected else ''


def gallery(slug):
    if slug not in SCREENS:
        return ""
    hero = slug == "index"
    shots = SCREENS[slug]
    first, _, caption = shots[0]
    controls = ""
    for name, label, alt in shots:
        symbol = icon(name) if hero else ""
        controls += f'''<a href="assets/screens/{name}.png" data-caption="{escape(alt)}"
          aria-current="{str(name == first).lower()}">{symbol}{label}</a>'''
    hint = "" if hero else f'<figcaption aria-live="polite">{caption}</figcaption>'
    return f'''<figure class="gallery">
      <div class="display">
        <a class="screen" href="assets/screens/{first}.png" aria-label="Enlarge screenshot">
          <img src="assets/screens/{first}.png" alt="{escape(caption)}" fetchpriority="high">{icon("zoom")}
        </a>
      </div>
      <div class="switcher" role="group" aria-label="Screenshots">{controls}</div>{hint}
    </figure>'''


def cards():
    pictures = {
        "play": '<span class="remote"><b>OK</b></span>',
        "player": '<span class="lines">Our city fades to blue<b><em>We drive into</em> the afterglow</b>The windows open wide</span>',
        "library": ''.join(f'<img src="assets/{art}.jpg" alt="" loading="lazy">' for art in [4, 1, 2]),
        "phone": '<img src="assets/screens/phone-player.png" alt="" loading="lazy">',
        "appearance": '<i></i><i></i><i></i>',
        "inside": '<span class="wave"></span>',
    }
    return "".join(f'''<a href="{slug}.html" class="tile">
      <div class="art art-{slug}" aria-hidden="true">{pictures[slug]}</div>
      <div class="blurb"><h3><small>{index:02}</small> {escape(PAGES[slug][0])} {icon("arrow")}</h3>
        <p>{PAGES[slug][1]}</p></div></a>''' for index, slug in enumerate(CHAPTERS, 1))


def pager(slug):
    order = list(PAGES)
    index = order.index(slug)
    previous = order[index - 1] if index else "index"
    target = order[index + 1] if slug != "install" else "play"
    label = "Start listening" if slug == "install" else "Up next"
    back = PAGES[previous][0] if index else "Overview"
    return f'''<a href="{previous}.html">{icon("arrow")} {escape(back)}</a>
      <a href="{target}.html"><span><small>{label}</small>{escape(PAGES[target][0])}</span>{icon("arrow")}</a>'''


def plain_text(markup):
    return " ".join(unescape(re.sub(r"<[^>]+>", " ", markup)).split())


def build(slug, search):
    links = "".join(f'<a href="{key}.html"{current(key == slug)}><span>{i:02}</span>{escape(PAGES[key][0])}</a>'
                    for i, key in enumerate(CHAPTERS, 1))
    install = current(slug == "install")
    if slug == "index":
        title = "Music for TV — Interactive guide"
        description = "Explore an unofficial YouTube Music player for Android TV and Google TV with interactive tutorials and screenshots."
        content = render("home", gallery=gallery(slug), cards=cards())
    else:
        heading, _, description = PAGES[slug]
        title = heading + " — Music for TV"
        label = "Setup guide" if install else f"Chapter {CHAPTERS.index(slug)+1:02} of {len(CHAPTERS):02}"
        body = (HERE / "chapters" / f"{slug}.html").read_text()
        sections = ""
        for anchor, name, text in re.findall(r'<h2 id="([\w-]+)">(.*?)</h2>(.*?)(?=<h2 |\Z)', body, re.S):
            sections += f'<a href="#{anchor}">{name}</a>'
            details = re.findall(r'<details id="([\w-]+)">\s*<summary>(.*?)</summary>(.*?)</details>', text, re.S)
            intro = re.sub(r"<details .*?</details>", "", text, flags=re.S)
            search.append([f"{slug}.html#{anchor}", heading, unescape(name), plain_text(intro)])
            for target, summary, description_html in details:
                search.append([f"{slug}.html#{target}", heading, plain_text(summary), plain_text(description_html)])
        content = render("chapter", heading=escape(heading), intro=description, slug=slug,
                         label=label, gallery=gallery(slug), links=links, installation=install,
                         prose=body, pager=pager(slug), sections=sections)
    demo = {"play": "remote", "player": "lyrics", "library": "queue"}.get(slug)
    extras = (f'<link rel="stylesheet" href="assets/{demo}.css"><script src="assets/{demo}.js" defer></script>' if demo else "")
    html = render("base", title=escape(title), description=escape(description), slug=slug,
                  icons=(HERE / "icons.svg").read_text(), content=content, extras=extras, repo=REPO,
                  links=links, installation=install, inside=current(slug == "inside"),
                  overview=current(slug == "index"), guides=' class="active"' if slug in CHAPTERS[:-1] else '')
    (OUT / f"{slug}.html").write_text(html)


class Links(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()
        self.urls = []

    def handle_starttag(self, tag, attrs):
        for key, value in attrs:
            if key == "id":
                if value in self.ids:
                    raise ValueError(f"Duplicate ID {value}")
                self.ids.add(value)
            if key in ("src", "href") and not urlsplit(value).scheme:
                self.urls.append(value)


def check_links(search):
    pages = {}
    for path in OUT.glob("*.html"):
        page = Links()
        page.feed(path.read_text())
        pages[path.name] = page
    for name, page in pages.items():
        for url in page.urls:
            parts = urlsplit(url)
            target = parts.path or name
            if (not (OUT / target).is_file() or not (OUT / target).resolve().is_relative_to(OUT)
                    or (parts.fragment and parts.fragment not in pages[target].ids)):
                raise ValueError(f"{name} links to missing target {url}")
    for link, *_ in search:
        filename, anchor = link.split("#")
        if anchor not in pages[filename].ids:
            raise ValueError(f"Missing search target {link}")
    print(f"Checked {len(pages)} pages and {sum(len(p.urls) for p in pages.values())} internal links.")


if __name__ == "__main__":
    if OUT.exists():
        if not (OUT / ".guide-build").is_file():
            raise SystemExit(f"{OUT} already exists. Move it aside before building.")
        shutil.rmtree(OUT)
    OUT.mkdir()
    (OUT / ".guide-build").touch()
    shutil.copytree(HERE / "assets", OUT / "assets")
    fonts = ROOT / "dev/color-study/fonts"
    for name in ("space-grotesk.woff2", "space-grotesk-OFL.txt"):
        shutil.copyfile(fonts / name, OUT / "assets" / name)
    for n in (1, 2, 4, 5, 6):
        name = f"{n}.jpg"
        shutil.copyfile(ROOT / "tests/fixtures/tv-preview/covers" / name, OUT / "assets" / name)
    client_id = os.environ.get("SPOTIFY_CLIENT_ID", "").strip()
    if client_id and not re.fullmatch("[0-9a-fA-F]{32}", client_id):
        raise SystemExit("SPOTIFY_CLIENT_ID must be a public Spotify client ID.")
    (OUT / "spotify.html").write_text(render("spotify", client_id=client_id))
    search = []
    for slug in ["index", *PAGES]:
        build(slug, search)
    (OUT / "assets/search-index.js").write_text("const guideIndex = " + json.dumps(search, ensure_ascii=False) + ";\n")
    check_links(search)
