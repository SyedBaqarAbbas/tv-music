'use strict';

const $ = id => document.getElementById(id);
const gallery = $('gallery');
const paletteButtons = [...document.querySelectorAll('button[data-palette]')];
const colors = paletteButtons.slice(1).map(button => button.dataset.palette);
let palette = 'all', layout = 'refined', screen = 'player', songIndex = 0, before = false;

document.querySelectorAll('[data-icon]').forEach(el => el.innerHTML = icon(el.dataset.icon));

function fit() {
  for (const tv of gallery.querySelectorAll('.tv')) {
    tv.style.transform = `scale(${tv.parentElement.getBoundingClientRect().width / 960})`;
  }
}
new ResizeObserver(fit).observe(gallery);

function draw() {
  const song = tracks[songIndex];
  const grid = !before && palette === 'all';
  const mode = before ? 'current' : layout;
  const content = mockup(mode, screen, song);
  const frame = `<div class="frame"><div class="tv ${mode} ${screen}" aria-hidden="true">${content}</div></div>`;
  $('sample').src = '../covers/' + song.art + '.jpg';
  $('sample').title = song.title + ' · ' + song.artist;
  gallery.classList.toggle('grid', grid);
  gallery.dataset.palette = before ? 'original' : palette;
  if (grid) {
    gallery.innerHTML = colors.map((color, index) => `
      <button class="tile" data-palette="${color}" aria-label="Enlarge ${color}">
        ${frame}
        <span class="caption">${paletteButtons[index + 1].textContent}
          <span class="swatches"><i></i><i></i><i></i><i></i></span>${icon('open')}
        </span>
      </button>`).join('');
  } else {
    gallery.innerHTML = frame;
  }
  for (const el of document.querySelectorAll('header button[data-screen], footer button[data-layout], footer button[data-palette]')) {
    const data = el.dataset;
    const selected = data.screen === screen || (!before && (data.palette === palette || data.layout === layout));
    el.setAttribute('aria-pressed', selected);
  }
  $('before').innerHTML = (before ? 'Back to study' : 'Show original') + ' <kbd>B</kbd>';
  $('before').setAttribute('aria-pressed', before);
  $('status').textContent = [gallery.dataset.palette, mode, screen, song.title].join(', ');
  fit();
}

function choose(color) {
  before = false;
  palette = color;
  draw();
}

function step(delta) {
  songIndex = (songIndex + delta + tracks.length) % tracks.length;
  draw();
}

function fullScreen() {
  if (document.fullscreenElement) document.exitFullscreen();
  else document.documentElement.requestFullscreen();
}

function back() {
  if (before) before = false;
  else palette = 'all';
  draw();
}

document.addEventListener('click', event => {
  const button = event.target.closest('button');
  if (!button) return;
  const data = button.dataset;
  if (data.palette) {
    choose(data.palette);
    if (button.classList.contains('tile')) paletteButtons[colors.indexOf(palette) + 1].focus();
  } else if (data.layout) {
    before = false;
    layout = data.layout;
    draw();
  } else if (data.screen) {
    screen = data.screen;
    draw();
  }
});
$('next').onclick = () => step(1);
$('prev').onclick = () => step(-1);
$('full').onclick = fullScreen;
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
    const start = palette === 'all' ? (direction > 0 ? -1 : 0) : colors.indexOf(palette);
    choose(colors[(start + direction + colors.length) % colors.length]);
  } else if (colors[Number(key) - 1]) choose(colors[Number(key) - 1]);
  else if (key === 'b') $('before').click();
  else if (key === 'l') {
    layout = layout === 'current' ? 'refined' : 'current';
    choose(palette);
  } else if (key === 'a') step(1);
  else if (key === 'g') choose('all');
  else if (key === 'f') fullScreen();
  else if (key === 'escape') back();
  else if (key === '?') $('help').click();
  else return;
  event.preventDefault();
});

draw();
