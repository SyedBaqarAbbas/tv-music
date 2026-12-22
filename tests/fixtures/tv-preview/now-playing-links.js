// Offline design study. Time and playback controls are simulated.
'use strict';
const $ = selector => document.querySelector(selector);
const all = selector => Array.from(document.querySelectorAll(selector));
function resize() {
  const tv = $('.tv-frame');
  tv.style.transform = 'scale(' + Math.min(innerWidth / tv.offsetWidth, innerHeight / tv.offsetHeight) + ')';
}
addEventListener('resize',resize);
resize();
const pauseIcon = '<svg viewBox="0 0 24 24"><path d="M5 4h5v16H5zM14 4h5v16h-5z"/></svg>';
const playIcon = '<svg viewBox="0 0 24 24"><path d="M6 3v18l15-9z"/></svg>';
let running = true;
function updatePlayback() {
  for (const b of all('.play-circle')) {
    b.innerHTML = running ? pauseIcon : playIcon;
    b.setAttribute('aria-label', running ? 'Pause' : 'Play');
  }
}
// Demo IDs make the destination depend on the recording, including after Next.
const artists = {
  northline: { name: 'Northline', photo: 10 },
  ellis: { name: 'Ellis Vale', photo: 4 }
};
const releases = {
  gold: { name: 'Golden Hour', image: 11, year: 2025, artist: 'northline' },
  tides: { name: 'Turning Tides', image: 1, year: 2023, artist: 'northline' },
  sparks: { name: 'Sparks', image: 2, year: 2024, artist: 'ellis' }
};
const songs = [
  { name: 'Open Skies', album: 'gold', duration: 222 },
  { name: 'Slow Light', album: 'gold', duration: 188 },
  { name: 'The Long Way Home', album: 'gold', duration: 247 },
  { name: 'First Train', album: 'gold', duration: 195 },
  { name: 'Paper Boats', album: 'tides', duration: 228 },
  { name: 'High Water', album: 'tides', duration: 186 },
  { name: 'After Dark', album: 'sparks', duration: 232 },
  { name: 'Daybreak', album: 'sparks', duration: 251 },
  { name: 'After Dark (Live)', artist: 'ellis', image: 4, duration: 272 }
];
const cover = id => 'covers/' + id + '.jpg';
const author = song => song.artist || releases[song.album].artist;
const art = song => cover(song.image ?? releases[song.album].image);
const clock = sec => Math.floor(sec / 60) + ':' + String(Math.floor(sec % 60)).padStart(2,'0');
const upcoming = [0, 1, 4, 6, 8, 2, 3, 5, 7];
const favourites = new Set();
const trail = [];
let current = songs[0], elapsed = 64, video = false, words = false;
let view = { page: 'now-playing' }, tick;
const lines = ['Above the roofs, the morning turns', 'One window holds the sun',
  'Open skies above the quiet town', 'We left before the buses ran',
  'Nothing but the wind between us', 'And the road that takes us home'];

function updateTime() {
  $('#elapsed').textContent = clock(elapsed);
  $('#seek').value = elapsed;
  previewPlayer.position(elapsed, current.duration, running && !$('#player').hidden);
  $('footer time').textContent = clock(elapsed) + ' / ' + clock(current.duration);
  if (words && !$('#player').hidden) {
    const cue = Math.floor(elapsed / 5) % lines.length;
    $('#words').innerHTML = '<b>Synced Lyrics</b>' + lines.map((line, i) =>
      '<p>' + (cue === i ? '<b>' + line + '</b>' : line) + '</p>').join('');
  }
}
function schedule() {
  clearInterval(tick);
  updateTime();
  if (!document.hidden && running) tick = setInterval(() => {
    if (++elapsed >= current.duration) {
      const next = upcoming.indexOf(songs.indexOf(current)) + 1;
      if (previewPlayer.repeat === 1) elapsed = 0;
      else if (next < upcoming.length || previewPlayer.repeat === 2) return select(songs[upcoming[next % upcoming.length]]);
      else { running = false; updatePlayback(); clearInterval(tick); }
    }
    updateTime();
  },1000);
}
document.addEventListener('visibilitychange',schedule);
function showSong() {
  previewPlayer.favourite(favourites.has(current));
  $('#words').classList.toggle('audio', !video);
  const artist = artists[author(current)], album = releases[current.album];
  $('#song').textContent = current.name;
  $('#to-artist img').src = cover(artist.photo);
  $('#to-artist strong').textContent = artist.name;
  $('#to-album').hidden = !album;
  $('.nav-item[data-to="album"]').hidden = !album;
  if (album) {
    $('#to-album img').src = cover(album.image);
    $('#to-album strong').textContent = album.name;
  }
  $('#kind span').textContent = album ? 'Song' : 'Live performance';
  $('#end').textContent = clock(current.duration);
  $('#seek').max = current.duration;
  $('.mini-left img').src = art(current);
  $('.mini-left span').innerHTML = current.name + '<small>' + artist.name + '</small>';
  $('#lyrics').textContent = words ? 'Hide lyrics' : 'Lyrics';
  $('#words').hidden = !words;
  $('#mode').textContent = video ? 'Audio' : 'Video';
  $('#art').classList.toggle('video',video && !words);
  $('#cover').src = video && !words ? cover(4) : art(current);
  updatePlayback();
  updateTime();
}
function tracks(list, numbered = false) {
  return list.map((song,i) => {
    const selected = song === current;
    const thumb = numbered ? '<span class="number">' + (i+1) + '</span>' : '<img alt="" src="' + art(song) + '">';
    return '<button class="track' + (selected ? ' current' : '') + '" data-song="' + songs.indexOf(song) + '">' +
      thumb + song.name + (selected ? '<i class="meter" aria-label="Now playing"></i>' : '') +
      '<time>' + clock(song.duration) + '</time></button>';
  }).join('');
}
function details() {
  const { page, id } = view;
  if (page === 'queue') {
    $('#page').textContent = 'Queue';
    const at = upcoming.indexOf(songs.indexOf(current));
    const order = upcoming.slice(at).concat(upcoming.slice(0,at));
    return '<h3>Now playing</h3>' + tracks([current]) + '<h3>Up next</h3>' + tracks(order.slice(1).map(i => songs[i]));
  }
  if (page === 'options') {
    $('#page').textContent = 'Playback';
    return '<h3>' + current.name + '</h3><button class="track" id="restart">Restart song</button>';
  }
  const artist = page === 'artist';
  const record = artist ? artists[id] : releases[id];
  $('#page').textContent = artist ? 'Artist' : 'Album';
  const list = songs.filter(song => artist ? author(song) === id : song.album === id);
  const count = list.length + ' songs';
  const meta = artist ? count : artists[record.artist].name + ' · ' + record.year + ' · ' + count;
  const heading = '<div class="summary ' + page + '"><img alt="" src="' + cover(artist ? record.photo : record.image) +
    '"><div><h2>' + record.name + '</h2><p>' + meta + '</p></div>' +
    (artist ? '<button class="chip" id="releases">' + (view.releases ? 'Songs' : 'Releases') + '</button>' : '') + '</div>';
  if (artist && view.releases) {
    return heading + '<h3>Releases</h3>' + Object.entries(releases).filter(([,r]) => r.artist === id)
      .map(([key,r]) => '<button class="track" data-album="' + key + '"><img alt="" src="' +
        cover(r.image) + '">' + r.name + '<time>' + r.year + ' &nbsp; ›</time></button>').join('');
  }
  return heading + '<h3>' + (artist ? 'Top songs' : 'Track list') + '</h3>' + tracks(list,!artist);
}
function render(focus) {
  const now = view.page === 'now-playing';
  $('#player').hidden = !now;
  $('#browse').hidden = $('footer').hidden = now;
  for (const link of all('.nav-item')) link.classList.toggle('active', link.dataset.to === view.page);
  showSong();
  if (!now) {
    $('#detail').innerHTML = details();
    $('#detail').scrollTop = view.scroll || 0;
  }
  const next = focus && $(focus);
  (next?.offsetWidth ? next : $(now ? '#play' : '#back')).focus({preventScroll:true});
}
function openPage(page, from, id) {
  if (page === 'now-playing') { trail.length = 0; view = {page}; render('#play'); return; }
  if (!['album','artist','queue','options'].includes(page)) {
    location.href = 'index.html#' + page;
    return;
  }
  const focus = from.id ? '#' + from.id : from.dataset.album ? '[data-album="' + from.dataset.album + '"]'
    : '.nav-item[data-to="' + page + '"]';
  trail.push({...view, focus, scroll:$('#detail').scrollTop});
  view = { page, id:id || (page === 'artist' ? author(current) : current.album) };
  render('#back');
}
function back() {
  if (trail.length) {
    view = trail.pop();
    render(view.focus);
  } else if (words) {
    words = false;
    showSong();
    $('#lyrics').focus();
  } else $('#play').focus();
}
function select(song) {
  current = song;
  running = true;
  elapsed = 0;
  openPage('now-playing');
  schedule();
}
function moveTime(seconds) {
  elapsed = Math.max(0, Math.min(current.duration,elapsed + seconds));
  updateTime();
}
$('#seek').oninput = e => { elapsed = +e.target.value; updateTime(); };
document.addEventListener('click', event => {
  const button = event.target.closest('button');
  if (!button) return;
  if (button.dataset.to) return openPage(button.dataset.to,button);
  if (button.dataset.album) return openPage('album',button,button.dataset.album);
  if (button.dataset.song) return select(songs[+button.dataset.song]);
  if (button.dataset.step) {
    const at = upcoming.indexOf(songs.indexOf(current));
    select(songs[upcoming[(at + +button.dataset.step + upcoming.length) % upcoming.length]]);
    button.focus();
    return;
  }
  if (button.dataset.skip) return moveTime(+button.dataset.skip);
  if (button.matches('.play-circle')) { running = !running; updatePlayback(); schedule(); return; }
  switch (button.id) {
    case 'heart':
      if (favourites.has(current)) favourites.delete(current); else favourites.add(current);
      previewPlayer.favourite(favourites.has(current));
      break;
    case 'repeat': previewPlayer.cycle(); break;
    case 'back': back(); break;
    case 'mode': video = !video; showSong(); break;
    case 'lyrics': words = !words; showSong(); break;
    case 'more': openPage('options',button); break;
    case 'restart': select(current); break;
    case 'collapseNavBtn':
      button.setAttribute('aria-label', $('.tv-nav').classList.toggle('collapsed') ? 'Expand' : 'Collapse');
      break;
    case 'releases': view.releases = !view.releases; render('#releases'); break;
  }
});

// Follow the same paths with keyboard arrows as with a TV remote.
document.addEventListener('keydown', event => {
  const key = event.key, active = document.activeElement;
  if (key === 'Enter' && active.matches('button')) {
    event.preventDefault();
    if (!event.repeat) active.click();
    return;
  }
  if (key === 'Escape' || key === 'Backspace') { event.preventDefault(); back(); return; }
  if (key === 'l' && !$('#player').hidden) { $('#lyrics').click(); return; }
  if (!key.startsWith('Arrow')) return;
  event.preventDefault();
  const horizontal = key === 'ArrowLeft' || key === 'ArrowRight';
  const delta = key === 'ArrowRight' || key === 'ArrowDown' ? 1 : -1;
  const rail = all('.nav-item').filter(b => b.offsetWidth);
  const onPlayer = !$('#player').hidden;
  const rows = (onPlayer
    ? [all('#player .chip'),[$('#to-artist')],[$('#to-album')],all('.controls button'),[$('#seek')]]
    : [[$('#back'),$('#releases')],...all('.track').map(b => [b]),all('footer button')])
    .map(row => row.filter(b => b?.offsetWidth)).filter(row => row.length);
  let target;
  if (rail.includes(active)) {
    if (!horizontal) target = rail[rail.indexOf(active) + delta];
    else if (delta > 0) target = $(onPlayer ? '#to-artist' : '#back');
  } else {
    const row = rows.findIndex(group => group.includes(active));
    if (row < 0) target = rows[0][0];
    else if (horizontal) {
      if (active.id === 'seek') return moveTime(delta * 10);
      target = rows[row][rows[row].indexOf(active)+delta];
      if (!target && delta < 0) target = $('.nav-item.active') || rail[0];
    } else {
      const next = rows[row+delta];
      if (next) target = next.includes($('#play')) ? $('#play') : next[0];
    }
  }
  if (target) {
    target.focus({preventScroll:true});
    if (target.closest('#detail')) target.scrollIntoView({block:'nearest'});
  }
});
for (const button of all('.nav-item')) button.setAttribute('aria-label', button.textContent.trim());
showSong();
schedule();
$('#to-artist').focus({preventScroll:true});
