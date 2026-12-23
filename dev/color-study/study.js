'use strict';

const $ = id => document.getElementById(id);
const gallery = $('gallery');
const paletteButtons = [...$('palettes').querySelectorAll('[data-palette]:not(#custom)')];
const colors = paletteButtons.map(button => button.dataset.palette);
const faces = [...$('faces').querySelectorAll('button')];
const storageKey = 'music-for-tv.design.v1';
function readPreferences() {
  try { return JSON.parse(localStorage.getItem(storageKey)) || {}; }
  catch { return {}; }
}
const preferences = readPreferences();
// Import the earlier single-slot preview on the first visit after upgrading.
const saved = (Array.isArray(preferences.themes) ? preferences.themes : [{ name: 'Custom 1', colors: preferences.custom }])
  .map(entry => ({ name: entry?.name, colors: themeBuilder.restore(entry?.colors) }))
  .filter(entry => typeof entry.name === 'string' && entry.name.trim() && entry.colors);
let selected = saved.find(entry => entry.name === preferences.selected) || saved[0];
let custom = selected?.colors;
if (custom) showCustom();
let face = faces.find(el => el.dataset.face === preferences.face) || faces[0];
let scale = preferences.scale === 'current' ? 'current' : 'large';
let palette = colors.includes(preferences.palette) ? preferences.palette : 'jade';
let layout = 'refined', screen = 'player', songIndex = 0;
let before = false, comparing = false;

function savePreferences() {
  try {
    localStorage.setItem(storageKey, JSON.stringify({ palette, face: face.dataset.face, scale, themes: saved, selected: selected?.name }));
  } catch {
    $('storage-note').hidden = false;
  }
}

document.querySelectorAll('[data-icon]').forEach(el => el.innerHTML = icon(el.dataset.icon));

function fit() {
  for (const tv of gallery.querySelectorAll('.tv')) {
    tv.style.transform = `scale(${tv.parentElement.getBoundingClientRect().width / 960})`;
  }
}
new ResizeObserver(fit).observe(gallery);

function frame(mode, view = screen) {
  const type = mode === 'refined' ? `data-face="${face.dataset.face}" data-scale="${scale}"` : '';
  return `<div class="frame"><div class="tv ${mode} ${view}" ${type} aria-hidden="true">
    ${mockup(mode, view, tracks[songIndex])}
  </div></div>`;
}

function showCustom() {
  $('custom').title = selected.name;
  themeBuilder.apply(document.documentElement, custom);
  if ($('custom').hidden) {
    $('custom').hidden = false;
    paletteButtons.push($('custom'));
    colors.push('custom');
  }
}

function savedThemes() {
  const list = $('saved-list');
  list.replaceChildren();
  for (const entry of saved) {
    const button = document.createElement('button');
    button.textContent = entry.name;
    button.style.setProperty('--swatch', entry.colors.accent);
    button.setAttribute('aria-pressed', entry === selected);
    button.onclick = () => {
      selected = entry;
      custom = entry.colors;
      showCustom();
      $('saved').close();
      choose('custom');
    };
    list.append(button);
  }
  $('saved').showModal();
  list.querySelector('[aria-pressed=true]').focus();
}

function draw() {
  const song = tracks[songIndex];
  const grid = !before && comparing;
  const mode = before ? 'current' : layout;
  $('sample').src = '../../tests/fixtures/tv-preview/covers/' + song.art + '.jpg';
  $('sample').title = song.title + ' · ' + song.artist;
  const family = mode === 'current' ? 'Inter' : face.ariaLabel;
  $('family').textContent = family;
  $('type').setAttribute('aria-label', 'Typography, ' + family);
  $('typography').dataset.palette = palette;
  for (const option of faces) {
    option.setAttribute('aria-pressed', option === face);
    option.innerHTML = `<span>${option.ariaLabel}</span>
      <strong class="${song.title.length > 14 ? 'long' : ''}">${song.title}</strong>
      <small>${song.artist} · ${song.album}</small>
      <span class="phrase"><b>We drive into</b> the afterglow</span>`;
  }
  for (const option of document.querySelectorAll('button[data-scale]')) {
    option.setAttribute('aria-pressed', option.dataset.scale === scale);
  }
  gallery.classList.toggle('grid', grid);
  gallery.dataset.palette = before ? 'original' : palette;
  if (grid) {
    const preview = frame(layout);
    const options = custom ? colors : [...colors, 'original'];
    gallery.innerHTML = options.map((color, index) => `
      <button class="tile" data-palette="${color}" aria-label="Enlarge ${color}">
        ${color === 'original' ? frame('current') : preview}
        <span class="caption">${paletteButtons[index]?.textContent ?? 'Original'}
          <span class="swatches"><i></i><i></i><i></i><i></i></span>${icon('open')}
        </span>
      </button>`).join('');
  } else {
    gallery.innerHTML = frame(mode);
  }
  for (const el of document.querySelectorAll('header button[data-screen], footer button[data-layout], footer button[data-palette]')) {
    const data = el.dataset;
    const selected = data.screen === screen || (!before && ((!grid && data.palette === palette) || data.layout === layout));
    el.setAttribute('aria-pressed', selected);
  }
  $('compare').setAttribute('aria-pressed', grid);
  $('before').innerHTML = (before ? 'Back to preview' : 'Show original') + ' <kbd>B</kbd>';
  $('before').setAttribute('aria-pressed', before);
  $('status').textContent = [grid ? 'Comparing themes' : gallery.dataset.palette, mode, screen, family, song.title].join(', ');
  fit();
}

function choose(color) {
  before = false;
  comparing = false;
  palette = color;
  savePreferences();
  draw();
}

function step(delta) {
  songIndex = (songIndex + delta + tracks.length) % tracks.length;
  draw();
}

function setType(nextFace, nextScale) {
  face = nextFace;
  scale = nextScale;
  before = false;
  layout = 'refined';
  $('typography').close();
  savePreferences();
  draw();
}

function fullScreen() {
  if (document.fullscreenElement) document.exitFullscreen();
  else document.documentElement.requestFullscreen();
}

function back() {
  if (before) before = false;
  else comparing = !comparing;
  draw();
}

document.addEventListener('click', event => {
  const button = event.target.closest('button');
  if (!button) return;
  const data = button.dataset;
  if (data.palette) {
    if (button.id === 'custom') return savedThemes();
    if (data.palette === 'original') {
      $('before').click();
      $('before').focus();
      return;
    }
    choose(data.palette);
    if (button.classList.contains('tile')) paletteButtons[colors.indexOf(palette)].focus();
  } else if (data.layout) {
    before = false;
    layout = data.layout;
    draw();
  } else if (data.screen) {
    screen = data.screen;
    draw();
  } else if (data.face || data.scale) {
    setType(data.face ? button : face, data.scale || scale);
  }
});
$('next').onclick = () => step(1);
$('prev').onclick = () => step(-1);
$('full').onclick = fullScreen;
$('type').onclick = () => { $('typography').showModal(); face.focus(); };
$('customize').onclick = () => {
  const base = paletteButtons[colors.indexOf(palette)];
  themeBuilder.open(base, screen, view => frame('refined', view), saved.map(entry => entry.name),
    palette === 'custom' ? selected.name : null, (theme, view, name, update) => {
    if (update) selected.colors = theme;
    else {
      selected = { name, colors: theme };
      saved.push(selected);
    }
    custom = theme;
    showCustom();
    screen = view;
    layout = 'refined';
    choose('custom');
  });
};
$('compare').onclick = () => { comparing = before || !comparing; before = false; draw(); };
$('before').onclick = () => { before = !before; draw(); };
$('help').onclick = () => $('guide').showModal();

document.addEventListener('keydown', event => {
  if (event.metaKey || event.ctrlKey || event.altKey || document.querySelector('dialog[open]')) return;
  const key = event.key.toLowerCase();
  if (key === 'arrowup' || key === 'arrowdown') {
    const screens = [...document.querySelectorAll('[data-screen]')];
    const index = screens.findIndex(el => el.dataset.screen === screen);
    const delta = key === 'arrowup' ? -1 : 1;
    screens[(index + delta + screens.length) % screens.length].click();
    event.preventDefault();
    return;
  }
  if (key === 'arrowleft' || key === 'arrowright') {
    const direction = key === 'arrowleft' ? -1 : 1;
    const start = colors.indexOf(palette);
    choose(colors[(start + direction + colors.length) % colors.length]);
  } else if (colors[Number(key) - 1]) choose(colors[Number(key) - 1]);
  else if (key === 'b') $('before').click();
  else if (key === 'l') {
    layout = layout === 'current' ? 'refined' : 'current';
    before = false;
    draw();
  } else if (key === 'a') step(1);
  else if (key === 'c') $('customize').click();
  else if (key === 't') setType(faces[(faces.indexOf(face) + 1) % faces.length], scale);
  else if (key === 's') setType(face, scale === 'large' ? 'current' : 'large');
  else if (key === 'g') $('compare').click();
  else if (key === 'f') fullScreen();
  else if (key === 'escape') back();
  else if (key === '?') $('help').click();
  else return;
  event.preventDefault();
});

draw();
