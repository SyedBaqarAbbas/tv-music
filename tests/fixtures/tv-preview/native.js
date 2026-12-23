// Offline Music for TV demo. All media, account and microphone actions are simulated.
'use strict';
const $ = selector => document.querySelector(selector);
const $$ = selector => Array.from(document.querySelectorAll(selector));
const screens = $('#tvScreens');
const historyStack = [];
let currentScreen = 'home', returnTo, toastTimer;
let playing = false, position = 64, timer, follow = true, video = false;
const duration = 222;

function resize() {
  const frame = $('.tv-frame');
  frame.style.transform = 'scale(' + Math.min(innerWidth / frame.offsetWidth, innerHeight / frame.offsetHeight) + ')';
}
window.addEventListener('resize', resize);
resize();
for (const element of $$('[data-focusable]')) {
  if (element.tabIndex < 0) element.tabIndex = 0;
  if (element.matches('.nav-item')) element.setAttribute('aria-label', element.textContent.trim());
}

function navigateTo(id, restore) {
  const target = $('#screen-' + id);
  if (!target) return;
  closeModals();
  if ($('.fullscreen')) toggleFullscreen();
  if (!restore && id !== currentScreen) {
    historyStack.push({ screen: currentScreen, focus: document.activeElement, scroll: screens.scrollTop,
      playlist: currentScreen === 'playlist' ? activePlaylist : null });
    if (historyStack.length > 32) historyStack.shift();
  }
  currentScreen = id;
  $$('.screen').forEach(s => s.classList.toggle('active', s === target));
  const rail = id === 'playlist' ? 'playlists' : id;
  $$('.nav-item').forEach(n => n.classList.toggle('active', n.dataset.screen === rail));
  if (restore?.playlist && activePlaylist !== restore.playlist) renderPlaylist(restore.playlist);
  $('#miniPlayer').classList.toggle('hidden', id === 'now-playing');
  screens.scrollTop = restore ? restore.scroll : 0;
  const preferred = restore?.focus?.offsetWidth ? restore.focus :
    restore?.focus === $('#followedCard') ? $('#followedTab') : null;
  const focus = preferred || target.querySelector('#searchInput, #npPlayBtn, #accountSignIn, #favouritesGrid .media-card') ||
    target.querySelector('[data-focusable]') || $('.nav-item.active');
  markFocus(focus);
  focus.focus({preventScroll:true});
  updateClock();
}
function toggleNav() {
  const collapsed = $('#tvNav').classList.toggle('collapsed');
  $('#collapseNavBtn').setAttribute('aria-label', collapsed ? 'Expand' : 'Collapse');
}
function showToast(message) {
  $('#toastMsg').textContent = message;
  $('#toast').classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => $('#toast').classList.remove('show'), 2400);
}
function openModal(id) {
  returnTo = document.activeElement;
  const modal = $('#' + id);
  modal.classList.add('open');
  modal.querySelector('button').focus();
}
function closeModals() {
  const modal = $('.modal-backdrop.open');
  if (!modal) return;
  modal.classList.remove('open');
  returnTo?.focus();
}
function simulateVoiceSearch() {
  closeModals();
  $('#searchInput').value = 'Open skies';
  setSearchFilter($('.pill'), 'all');
  $('#searchInput').focus();
}
function setSearchFilter(btn, type) {
  $$('.pill').forEach(el => el.classList.toggle('active', el === btn));
  $('#searchResults').dataset.filter = type;
  filterSearch();
}
function filterSearch() {
  const query = $('#searchInput').value.trim().toLowerCase();
  const filter = $('#searchResults').dataset.filter || 'all';
  for (const row of $$('#searchResults .list-row')) {
    row.hidden = (filter !== 'all' && row.dataset.type !== filter) || !row.textContent.toLowerCase().includes(query);
  }
  $('#screen-search .screen-subtitle').textContent = $('#searchResults .list-row:not([hidden])')
    ? 'Search by text or voice' : 'No matches. Try a different name or filter.';
}

// Repeat the six original demo lines at five-second intervals.
const lyricLines = $$('.lyric-line');
let currentLine, wordAnimations = [], clockStart;
function updateLyrics(visible) {
  const line = visible && lyricLines[Math.floor(position / 5) % lyricLines.length];
  if (line !== currentLine) {
    for (const animation of wordAnimations) animation.cancel();
    wordAnimations = [];
    if (currentLine) currentLine.classList.remove('active');
    currentLine = line;
    if (!line) return;
    line.classList.add('active');
    if (follow) line.scrollIntoView({block:'nearest'});
    const tokens = line.textContent.split(' ');
    const weights = tokens.map(token => 2 + Math.min(8, token.length));
    const total = weights.reduce((sum, weight) => sum + weight, 0);
    const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
    let delay = 0;
    line.replaceChildren();
    tokens.forEach((token, i) => {
      const word = document.createElement('span');
      word.textContent = token;
      if (i) line.append(' ');
      line.append(word);
      const duration = 5000 * weights[i] / total;
      const frames = reduced ? [{color:'#eee'}, {color:'#eee'}] : [
        {color:'#999', transform:'translateY(0)'},
        {color:'#fff', transform:'translateY(-.14em)', textShadow:'0 0 .32em rgba(185,218,255,.6)', offset:.32},
        {color:'#eee', transform:'translateY(0)'}
      ];
      wordAnimations.push(word.animate(frames, {duration, delay, fill:'forwards'}));
      delay += duration;
    });
  }
  for (const animation of wordAnimations) {
    if (playing) animation.play(); else animation.pause();
    animation.currentTime = (position % 5) * 1000;
  }
}
function time(value) { return Math.floor(value / 60) + ':' + String(Math.floor(value % 60)).padStart(2, '0'); }
function updateClock() {
  clearTimeout(timer);
  const rail = $('.seek-track');
  rail.setAttribute('aria-valuenow', Math.floor(position));
  rail.setAttribute('aria-valuemax', duration);
  rail.previousElementSibling.textContent = time(position);
  const visible = !document.hidden && currentScreen === 'now-playing';
  previewPlayer.position(position, duration, playing && visible);
  updateLyrics(visible && !$('.fullscreen'));
  clockStart = performance.now();
  if (playing && visible) {
    timer = setTimeout(() => {
      position += (performance.now() - clockStart) / 1000;
      if (position >= duration) {
        if (previewPlayer.repeat === 1) position = 0;
        else if (queue.children.length > 1) {
          if (previewPlayer.repeat === 2) queue.append(queue.firstElementChild);
          else queue.firstElementChild.remove();
          return selectQueue(queue.firstElementChild);
        } else if (previewPlayer.repeat === 2) position = 0;
        else { togglePlay(); position = duration; }
      }
      updateClock();
    }, 1000 - (position % 1) * 1000);
  }
}
document.addEventListener('visibilitychange', updateClock);
function seek(delta) { position = Math.max(0,Math.min(duration, position + delta)); updateClock(); }
function seekTo(event) {
  const rect = event.currentTarget.getBoundingClientRect();
  if (event.detail) position = Math.round(duration * (event.clientX - rect.left) / rect.width);
  updateClock();
}
const playMark = $('#npPlayBtn').innerHTML;
const pauseMark = '<svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor"><path d="M5 4h5v16H5ZM14 4h5v16h-5Z"/></svg>';
function togglePlay() {
  if (playing && currentScreen === 'now-playing') position = (position + (performance.now() - clockStart) / 1000) % duration;
  playing = !playing;
  $('#npPlayBtn').innerHTML = playing ? pauseMark : playMark;
  $('.mini-controls .play-circle').innerHTML = playing ? pauseMark : playMark;
  $$('.play-circle').forEach(b => b.setAttribute('aria-label', playing ? 'Pause' : 'Play'));
  updateClock();
}
function toggleVideoMode() {
  if ($('.fullscreen')) toggleFullscreen();
  video = !video;
  $('#screen-now-playing').classList.toggle('video',video);
  $('#npVideoBadge').classList.toggle('active', video);
  $('#toggleVideoBtn').textContent = video ? 'Cover' : 'Video';
}
function toggleFullscreen() {
  if (!video) toggleVideoMode();
  const full = $('#screen-now-playing').classList.toggle('fullscreen');
  $('#toggleVideoBtn').nextElementSibling.textContent = full ? 'Exit full screen' : 'Fullscreen Video';
  $('#npPlayBtn').focus();
  updateClock();
}
let quality = 0;
function cycleQuality() {
  const choices = ['Auto','360p','480p','720p','1080p','4K'];
  quality = (quality + 1) % choices.length;
  $('#qualityBtn').textContent = 'Quality · ' + choices[quality];
}
function toggleFollowLyrics() {
  follow = !follow;
  $('#followLyricsBtn').textContent = follow ? 'Follow on' : 'Follow off';
  updateClock();
}
// The preview is self-contained. Reuse the Home fixtures without storing a session.
const likes = $$('#likedSongs .media-card');
for (const card of likes.slice(0, 3)) {
  const row = document.createElement('button');
  row.className = 'account-song';
  row.setAttribute('data-focusable', '');
  const cover = card.querySelector('img'), name = card.querySelector('.media-title'), artist = card.querySelector('.media-meta');
  const label = document.createElement('span');
  label.append(name.cloneNode(true), artist.cloneNode(true));
  row.append(cover.cloneNode(), label);
  row.onclick = () => {
    selection = {title:name.textContent, artist:artist.textContent, cover:cover.src};
    playSelected();
  };
  $('#accountSongs').append(row);
}
function toggleSignIn() {
  const signedIn = $('#screen-account').classList.toggle('connected');
  $('#headerAccountLabel').textContent = signedIn ? 'Northline' : 'Sign in';
  $('#accountState').textContent = signedIn ? 'Signed in' : 'Signed out';
  $('#accountStatusTitle').textContent = signedIn ? 'Northline' : 'Your music on TV';
  $('#accountStatusSub').textContent = signedIn ? '@northlinemusic · YouTube Music' : 'Sign in to see your YouTube Music library.';
  $('#accountSignIn').textContent = signedIn ? 'Sign out of demo' : 'Simulate sign-in';
  $('#accountRefresh').textContent = signedIn ? 'Refresh library' : 'Check sign-in';
  $('#accountLibraryTitle').textContent = signedIn ? 'Liked songs · ' + likes.length + ' loaded' : 'Liked songs';
  $('#accountGuest').hidden = signedIn;
  for (const el of $$('.profile-avatar img, #accountViewAll, #accountSongs')) el.hidden = !signedIn;
}
function togglePref(el) {
  const badge = el.querySelector('.chip');
  badge.textContent = badge.textContent === 'Off' ? 'On' : 'Off';
}

const queue = $('#queueList');
const album = $$('#screen-album .list-row').map(row => ({
  title:row.querySelector('.row-title').textContent.replace(/^\d+\. /, ''),
  artist:row.querySelector('.row-sub').textContent.split(' · ')[0],
  cover:row.querySelector('img').src
}));
const artistSongs = album.filter(track => track.artist === $('#screen-artist h1').textContent);
const demo = {...album[0],cover:$('.np-art-wrap img').src};
const favourites = new Map();
const keyOf = track => track.title + '\n' + track.artist;
let currentTrack = demo;
previewPlayer.favourite(false);
function toggleFavourite() {
  const key = keyOf(currentTrack);
  if (favourites.has(key)) favourites.delete(key);
  else favourites.set(key, currentTrack);
  previewPlayer.favourite(favourites.has(key));
  renderFavourites();
  showToast(favourites.has(key) ? 'Saved to TV Favourites' : 'Removed from TV Favourites');
}
// The offline catalogue has one artist. Follow state lasts for this preview session.
function toggleArtistFollow() {
  const saved = $('#followedCard').hidden;
  $('#followedCard').hidden = !saved;
  $('#followedEmpty').hidden = saved;
  $('#followArtist').textContent = saved ? 'Unfollow' : 'Follow';
  showToast(saved ? 'Saved to Home → Followed artists on this TV' : 'Removed from Followed artists');
}
function findArtists() {
  $('#searchInput').value = '';
  setSearchFilter($('#artistsFilter'), 'artists');
  navigateTo('search');
}
function showFollowedArtists() {
  $('#likedTab').setAttribute('aria-pressed', false);
  $('#favouritesTab').setAttribute('aria-pressed', false);
  $('#followedTab').setAttribute('aria-pressed', true);
  $('#likedSongs').hidden = $('#favourites').hidden = true;
  $('#followedArtists').hidden = $('#findArtists').hidden = false;
}
function showFavourites(local) {
  $('#followedTab').setAttribute('aria-pressed', false);
  $('#followedArtists').hidden = $('#findArtists').hidden = true;
  $('#likedTab').setAttribute('aria-pressed', !local);
  $('#favouritesTab').setAttribute('aria-pressed', local);
  $('#likedSongs').hidden = local;
  $('#favourites').hidden = !local;
}
function renderFavourites() {
  const count = favourites.size;
  const empty = 'No favourites yet. Select the heart in Now Playing to save songs on this TV.';
  $('#favouritesEmpty').hidden = count > 0;
  $('#favouritesHint').textContent = count ? count + (count === 1 ? ' song' : ' songs') + ' saved on this TV' : 'Songs saved on this TV';
  const home = $('#favourites'), grid = $('#favouritesGrid');
  home.className = count ? 'card-grid' : 'screen-subtitle';
  home.textContent = count ? '' : empty;
  grid.replaceChildren();
  const tracks = [...favourites.values()].sort((a, b) => keyOf(a).localeCompare(keyOf(b)));
  for (const track of tracks) {
    const card = $('#likedSongs .media-card').cloneNode(true);
    card.querySelector('img').src = track.cover;
    card.querySelector('img').alt = card.querySelector('.media-title').textContent = track.title;
    card.querySelector('.media-meta').textContent = track.artist;
    card.onclick = () => { selection = track; playSelected(); };
    grid.append(card);
    const copy = card.cloneNode(true);
    copy.onclick = card.onclick;
    home.append(copy);
  }
}
renderFavourites();
let selection = demo, removed;
function openTrackActions(title, artist) {
  $('#playlistEdits').replaceChildren();
  selection = album.find(t => t.title === title) || {title,artist,cover:demo.cover};
  $('#trackModalTitle').textContent = title + ' — ' + artist;
  openModal('trackActionsModal');
}
function refreshQueue() {
  [...queue.children].forEach((row,i) => {
    const controls = row.querySelectorAll('button');
    controls[0].hidden = i < 2;
    controls[1].hidden = i === 0 || !row.nextElementSibling;
    controls[2].hidden = i === 0;
    const title = row.querySelector('.row-title');
    title.textContent = title.textContent.replace(' (Now Playing)','') + (i === 0 ? ' (Now Playing)' : '');
  });
  $('#reverseBtn').disabled = queue.children.length < 3;
  $('#undoBtn').hidden = !removed;
}
function makeRow(track) {
  const row = queue.firstElementChild.cloneNode(true);
  row.querySelector('.row-title').textContent = track.title;
  row.querySelector('.row-sub').textContent = track.artist;
  const cover = row.querySelector('img');
  cover.src = track.cover;
  cover.alt = track.title;
  return row;
}
function addToQueue(tracks, next) {
  const before = next ? queue.children[1] : null;
  tracks.forEach(track => queue.insertBefore(makeRow(track),before || null));
  refreshQueue();
}
function queueSelection(next) {
  closeModals();
  addToQueue([selection],next);
  showToast(next ? 'Playing next' : 'Added to queue');
}
function queueAlbum(next) {
  addToQueue(album,next);
  showToast(next ? 'Album will play next' : 'Album added to queue');
}
function playCollection(tracks) {
  queue.replaceChildren(...tracks.map(makeRow));
  removed = null;
  selectQueue(queue.firstElementChild);
}
function playSelected() {
  closeModals();
  queue.prepend(makeRow(selection));
  selectQueue(queue.firstElementChild);
}
function playAlbumTrack(index) {
  selection = album[index];
  playSelected();
}
function playDemoTrack() {
  selection = demo;
  playSelected();
}
function selectQueue(row) {
  queue.prepend(row);
  refreshQueue();
  const title = row.querySelector('.row-title').textContent.replace(' (Now Playing)','');
  const artist = row.querySelector('.row-sub').textContent;
  currentTrack = {title, artist, cover:row.querySelector('img').src};
  previewPlayer.favourite(favourites.has(keyOf(currentTrack)));
  $('.mini-left .row-title').textContent = title;
  $('.mini-left .row-sub').textContent = artist;
  $('#screen-now-playing .screen-subtitle').textContent = title + ' · ' + artist;
  for (const img of $$('.mini-left img,.np-art-wrap img')) {
    img.src = row.querySelector('img').src;
    img.alt = title;
  }
  position = 0;
  if (!playing) togglePlay();
  navigateTo('now-playing');
}
function stepTrack(delta) {
  if (queue.children.length < 2) { seek(-duration); return; }
  selectQueue(delta > 0 ? queue.children[1] : queue.lastElementChild);
}
function moveQueueItem(btn, dir) {
  const row = btn.closest('.queue-row');
  const sibling = dir < 0 ? row.previousElementSibling : row.nextElementSibling;
  if (!sibling || row === queue.firstElementChild || sibling === queue.firstElementChild) return;
  if (dir < 0) sibling.before(row); else sibling.after(row);
  refreshQueue();
  row.focus();
}
function removeQueueItem(btn) {
  const row = btn.closest('.queue-row');
  removed = {rows:[row], before:row.nextElementSibling};
  row.remove();
  refreshQueue();
  $('#undoBtn').focus();
  showToast('Removed from queue');
}
function clearQueue() {
  if (queue.children.length < 2) return showToast('Nothing upcoming to clear');
  removed = {rows:[...queue.children].slice(1)};
  removed.rows.forEach(row => row.remove());
  refreshQueue();
  $('#undoBtn').focus();
}
function undoLast() {
  if (!removed) return;
  const anchor = removed.before;
  for (const row of removed.rows) queue.insertBefore(row,anchor && anchor.parentElement === queue && anchor !== queue.firstElementChild ? anchor : null);
  const restored = removed.rows[0];
  removed = null;
  refreshQueue();
  restored.focus();
}
function shuffleQueue() {
  for (let i = queue.children.length-1; i > 1; i--) {
    queue.append(queue.children[1+Math.floor(Math.random()*i)]);
  }
  refreshQueue();
  showToast('Upcoming tracks shuffled');
}
function reverseQueue() {
  queue.append(...[...queue.children].slice(1).reverse());
  refreshQueue();
  showToast('Upcoming songs reversed');
}
function repeatQueue() {
  $('#queueRepeat').textContent = previewPlayer.cycle();
  showToast($('#queueRepeat').textContent);
}

function markFocus(element) {
  $('.is-focused')?.classList.remove('is-focused');
  if (element.matches('[data-focusable]')) element.classList.add('is-focused');
}
document.addEventListener('focusin', event => markFocus(event.target));
document.addEventListener('keydown', event => {
  const key = event.key, active = document.activeElement, modal = $('.modal-backdrop.open');
  if (active.matches('input') && (key === 'Backspace' ||
      (key === 'ArrowLeft' && active.selectionStart > 0) ||
      (key === 'ArrowRight' && active.selectionEnd < active.value.length))) return;
  if (key === 'Escape' || key === 'Backspace') {
    event.preventDefault();
    if (modal) closeModals();
    else if ($('.fullscreen')) toggleFullscreen();
    else if (historyStack.length) { const previous = historyStack.pop(); navigateTo(previous.screen,previous); }
    return;
  }
  if (key === 'Enter' && !active.matches('button')) {
    if (active.matches('#playlistName')) $('#playlistOptions button').click();
    else if (active.matches('input')) $('#searchResults .list-row:not([hidden])')?.focus();
    else active.click();
    event.preventDefault();
    return;
  }
  if (key === 'Tab' && modal) {
    const items = [...modal.querySelectorAll('input, button')];
    items[(items.indexOf(active)+(event.shiftKey?-1:1)+items.length)%items.length].focus();
    event.preventDefault();
    return;
  }
  if (!key.startsWith('Arrow')) return;
  event.preventDefault();
  const horizontal = key === 'ArrowRight' || key === 'ArrowLeft';
  const sign = key === 'ArrowLeft' || key === 'ArrowUp' ? -1 : 1;
  if (horizontal && active.matches('.seek-track')) { seek(sign * 10); return; }
  const origin = active.getBoundingClientRect();
  let best = Infinity, target;
  const scope = modal || $('.fullscreen') || document;
  for (const candidate of scope.querySelectorAll('[data-focusable]')) {
    if (candidate.disabled || !candidate.offsetWidth || candidate === active || candidate.contains(active)) continue;
    const rect = candidate.getBoundingClientRect();
    const gap = horizontal ? (sign > 0 ? rect.left-origin.right : origin.left-rect.right)
                           : (sign > 0 ? rect.top-origin.bottom : origin.top-rect.bottom);
    if (active.contains(candidate)) {
      if (!horizontal || sign < 0) continue;
    } else if (gap < -2) continue;
    const side = horizontal ? Math.max(0,rect.top-origin.bottom,origin.top-rect.bottom)
                            : Math.max(0,rect.left-origin.right,origin.left-rect.right);
    const distance = Math.hypot(rect.x+rect.width/2-origin.x-origin.width/2,rect.y+rect.height/2-origin.y-origin.height/2);
    const score = Math.max(0,gap) + side * 3 + distance * .2;
    if (score < best) { target = candidate; best = score; }
  }
  target?.focus();
});
refreshQueue();
const initialScreen = location.hash.slice(1) || 'home';
navigateTo(initialScreen === 'playlist' ? 'playlists' : initialScreen);
