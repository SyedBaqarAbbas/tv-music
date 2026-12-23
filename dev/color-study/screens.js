'use strict';

// Shared fixtures keep artwork, playhead and text identical between comparisons.
const tracks = [
  { art: 10, title: 'Afterglow', artist: 'Northline', album: 'Night Drives' },
  { art: 11, title: 'Open Skies', artist: 'Northline', album: 'Golden Hour' },
  { art: 2, title: 'Wildfire', artist: 'Eden Row', album: 'Headlights' },
  { art: 7, title: 'Glass Garden', artist: 'Clover', album: 'In Bloom' },
  { art: 1, title: 'The Other Side of Morning', artist: 'Mariner', album: 'Low Tide' },
  { art: 20, title: 'Slow Motion', artist: 'Paper Planes', album: 'Still Life' },
  { art: 4, title: 'Blue Hour', artist: 'The Coast', album: 'Live at Dawn' }
];

const paths = {
  mark: 'M3 10v5m4.5-9v13M12 3v18m4.5-14v10M21 10v4',
  home: 'M3 10.5 12 3l9 7.5M5 9.5V20h14V9.5',
  search: 'M18 10.5a7.5 7.5 0 1 1-15 0 7.5 7.5 0 0 1 15 0ZM16 16l5 5',
  phone: 'M8 2h8q2 0 2 2v16q0 2-2 2H8q-2 0-2-2V4q0-2 2-2M11 18.5h2',
  user: 'M16 8a4 4 0 1 1-8 0 4 4 0 1 1 8 0ZM4 21a8 7 0 1 1 16 0',
  queue: 'M4 6h16M4 12h16M4 18h10',
  note: 'M9 17V5l12-2v12M9 17a3 3 0 1 1-6 0 3 3 0 1 1 6 0Zm12-2a3 3 0 1 1-6 0 3 3 0 1 1 6 0Z',
  disc: 'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0ZM14 12a2 2 0 1 1-4 0 2 2 0 1 1 4 0Z',
  now: 'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0ZM10 8l6 4-6 4Z',
  lists: 'M3 5h14M3 10h10M3 15h6M17 18V9l4 1M17 18a3 3 0 1 1-6 0 3 3 0 1 1 6 0Z',
  settings: 'M15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0ZM12 2v3m0 14v3M4.9 4.9 7 7m10 10 2 2M2 12h3m14 0h3M5 19l2-2M17 7l2-2',
  remote: 'M10 2h4q3 0 3 3v14q0 3-3 3h-4q-3 0-3-3V5q0-3 3-3M14 9a2 2 0 1 1-4 0 2 2 0 1 1 4 0Z',
  back: 'M3 10a9 9 0 1 1 1 6M3 4v6h6',
  heart: 'M12 21C10 19 2 14 2 8.5 2 3 9 1 12 6 15 1 22 3 22 8.5 22 14 14 19 12 21Z',
  repeat: 'M17 2l3 3-3 3M4 11V9a4 4 0 0 1 4-4h12M7 22l-3-3 3-3m13-3v2a4 4 0 0 1-4 4H4',
  lyrics: 'M5 3h14q2 0 2 2v11q0 2-2 2h-8l-5 4v-4H5q-2 0-2-2V5q0-2 2-2ZM8 8h8m-8 5h5',
  video: 'M5 5h14q3 0 3 3v8q0 3-3 3H5q-3 0-3-3V8q0-3 3-3Zm5 4 5 3-5 3Z',
  more: 'M4 12h.1M12 12h.1M20 12h.1',
  previous: 'M4 5h2v14H4zM19 5 8 12l11 7z',
  next: 'M18 5h2v14h-2zM5 5l11 7-11 7z',
  pause: 'M6.5 5h3.7v14H6.5zM13.8 5h3.7v14h-3.7z',
  left: 'm15 6-6 6 6 6', right: 'm9 6 6 6-6 6',
  expand: 'M9 4H4v5M15 4h5v5M4 15v5h5m11-5v5h-5',
  open: 'M6 18 18 6M6 6h12v12',
  grid: 'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
  help: 'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0ZM9 9a3 3 0 1 1 4 3q-1 .5-1 2M12 17h.1',
  close: 'M6 6l12 12M6 18 18 6'
};

function icon(name) {
  const solid = ['previous', 'pause', 'next'].includes(name);
  const width = solid ? 1 : name === 'mark' ? 2.7 : name === 'more' ? 3.6 : 1.8;
  return `<svg viewBox="0 0 24 24" aria-hidden="true" fill="${solid ? 'currentColor' : 'none'}"
    stroke="currentColor" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round">
    <path d="${paths[name]}"/></svg>`;
}

function cover(track) {
  return `<img src="../../tests/fixtures/tv-preview/covers/${track.art}.jpg" alt="">`;
}

// A still waveform represents the heard part of the song, as in WaveTrack.
function timeline() {
  return `<div class="timeline"><time>1:42</time><div class="track">
    <svg viewBox="0 0 172 32" preserveAspectRatio="none" aria-hidden="true">
      <path d="M0 16q5 -7 10 0t10 0q5 -16 10 0t10 0q5 -28 10 0t10 0q5 -12 10 0t10 0q5 -7 10 0t10 0q5 -27 10 0t10 0q5 -19 10 0t10 0q5 -10 10 0t10 0l12 0"/>
    </svg><i></i></div><time>3:58</time></div>`;
}

function transport() {
  return `<div class="transport">${icon('heart')}<span>−10</span>${icon('previous')}
    <div class="pause focus">${icon('pause')}</div>${icon('next')}<span>+10</span>${icon('repeat')}</div>`;
}

function masthead(screen) {
  return `<div class="mast"><div class="brand">${icon('mark')}Music for TV</div>
    <div class="nav"><span class="${screen === 'home' ? 'active' : ''}">Home</span>
      <span>Search</span><span>Library</span><span>Queue</span></div>
    <div class="account">${icon('phone')}<span>${icon('user')}</span></div></div>`;
}

function identity(song) {
  return `<div class="song ${song.title.length > 14 ? 'long' : ''}">${song.title}</div>
    <div class="credit">${song.artist}<i></i><span>${song.album}</span></div>`;
}

function player(song) {
  return `<div class="deck">
    <div class="record"><div class="vinyl"></div>${cover(song)}</div>
    <div class="details">
      <div class="kicker">${icon('mark')}Now playing</div>
      ${identity(song)}${timeline()}${transport()}
      <div class="utilities"><span>${icon('lyrics')}Lyrics</span>
        <span>${icon('video')}Video</span><span>${icon('more')}More</span></div>
    </div></div>`;
}

// Reference mockup based on the expanded 960 x 540 NativeTvActivity layout.
const rail = [
  ['home', 'Home'], ['search', 'Search'], ['heart', 'Favourites'], ['now', 'Now Playing'],
  ['queue', 'Queue'], ['note', 'Artist'], ['disc', 'Album'], ['lists', 'Playlists'],
  ['settings', 'Preferences'], ['remote', 'Remote Guide'], ['left', 'Collapse']
];

function nativeFrame(screen, content) {
  const active = screen === 'home' ? 'home' : 'now';
  const links = rail.map(([glyph, label]) =>
    `<div class="${glyph === active ? 'active' : ''}">${icon(glyph)}${label}</div>`).join('');
  return `<div class="native-bar"><div class="brand">${icon('mark')}Music for TV</div>
    ${screen === 'home' ? '<small>Hold OK on a song for actions</small>' : ''}
    <span>Connect phone</span><span>${icon('user')}Account</span></div>
    <div class="native-rail">${links}</div><div class="native-main">${content}</div>`;
}

function nativePlayer(song, lyrics) {
  return `<div class="native-heading">Now Playing
    <span>${lyrics ? 'Hide lyrics' : 'Lyrics'}</span><span>Video</span><span>Queue</span><span>${icon('more')}</span></div>
    <div class="room"><div class="sleeve">${cover(song)}${lyrics ? nativeLyrics() : ''}</div>
      <div class="info">
        <div class="state">${icon('mark')}Song</div>
        <div class="song">${song.title}</div>
        <div class="shortcut">${song.artist === 'Northline' ? cover(tracks[0]) : icon('user')}
          <div><small>Artist</small>${song.artist}</div>${icon('right')}</div>
        <div class="shortcut">${cover(song)}
          <div><small>Album</small>${song.album}</div>${icon('right')}</div>
        ${transport()}${timeline()}
      </div></div>`;
}

function cards(song, count, showMenu = false) {
  const menu = showMenu ? `<span>${icon('more')}</span>` : '';
  return tracks.filter(item => item !== song).slice(0, count).map(item => `
    <div class="album">
      ${cover(item)}${menu}
      <div>${item.title}</div><small>${item.artist}</small>
    </div>`).join('');
}

const tabs = '<span>Liked songs</span><span>TV favourites</span><span>Followed artists</span>';

function home(song) {
  return `<div class="backdrop">${cover(song)}</div>
    <div class="feature">
      <div class="kicker">${icon('mark')}Now playing</div>
      ${identity(song)}
      <div class="actions"><span class="focus">${icon('now')}Open player</span>${icon('more')}</div>
    </div>
    <div class="library">
      <div class="tabs">${tabs}${icon('back')}</div>
      <div class="shelf">${cards(song, 6)}</div>
    </div>`;
}

function nativeHome(song) {
  return `<div class="native-heading"><div>Home<small>Your music on this TV</small></div>
      <span>${icon('search')}Find music</span><span>${icon('back')}Refresh</span><span>Resume saved queue</span>
    </div>
    <div class="banner">${cover(song)}
      <div><b>${song.title}</b><small>${song.artist} · ${song.album}</small>
        <div class="actions"><span class="focus">Now playing</span><span>Track actions</span></div>
      </div>
    </div>
    <div class="tabs">${tabs}</div>
    <div class="shelf">${cards(song, 4, true)}</div>
    <div class="mini">${cover(song)}<div>${song.title}<small>${song.artist}</small></div>
      ${icon('previous')}<span class="pause">${icon('pause')}</span>${icon('next')}<span>Lyrics</span><span>Queue</span>
    </div>`;
}

// Original sample lines, frozen mid-phrase to show the sung and upcoming words.
const verse = `<div class="verse">
  <div>Streetlights on the water</div>
  <div>Our city fades to blue</div>
  <div class="sung"><b>We drive into</b> the afterglow</div>
  <div>The windows open wide</div>
  <div>With nowhere left to be</div>
</div>`;

function lyrics(song) {
  return `<div class="lyric-view">
    <div class="companion">
      ${cover(song)}${identity(song)}${timeline()}${transport()}
    </div>
    <div class="words"><div class="kicker">${icon('lyrics')}Synced lyrics</div>${verse}</div>
  </div>`;
}

function nativeLyrics() {
  return `<div class="native-lyrics">
    <div class="toggles">Synced Lyrics<span>Follow on</span><span>Retry</span></div>
    ${verse}<small>Sample lyrics · Synchronized</small>
  </div>`;
}

function mockup(mode, screen, song) {
  if (mode === 'current') {
    const content = screen === 'home' ? nativeHome(song) : nativePlayer(song, screen === 'lyrics');
    return nativeFrame(screen, content);
  }
  const render = { home, player, lyrics };
  return masthead(screen) + render[screen](song);
}
