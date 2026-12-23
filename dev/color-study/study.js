'use strict';

const $ = id => document.getElementById(id);
const gallery = $('gallery');
const paletteButtons = [...$('palettes').querySelectorAll('[data-palette]')];
const colors = paletteButtons.map(button => button.dataset.palette);
let palette = 'jade', layout = 'refined', screen = 'player', songIndex = 0;
let before = false, comparing = false;

document.querySelectorAll('[data-icon]').forEach(el => el.innerHTML = icon(el.dataset.icon));

function fit() {
  for (const tv of gallery.querySelectorAll('.tv')) {
    tv.style.transform = `scale(${tv.parentElement.getBoundingClientRect().width / 960})`;
  }
}
new ResizeObserver(fit).observe(gallery);

function frame(mode) {
  return `<div class="frame"><div class="tv ${mode} ${screen}" aria-hidden="true">
    ${mockup(mode, screen, tracks[songIndex])}
  </div></div>`;
}

function draw() {
  const song = tracks[songIndex];
  const grid = !before && comparing;
  const mode = before ? 'current' : layout;
  $('sample').src = '../../tests/fixtures/tv-preview/covers/' + song.art + '.jpg';
  $('sample').title = song.title + ' · ' + song.artist;
  gallery.classList.toggle('grid', grid);
  gallery.dataset.palette = before ? 'original' : palette;
  if (grid) {
    const preview = frame(layout);
    gallery.innerHTML = [...colors, 'original'].map((color, index) => `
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
  $('status').textContent = [grid ? 'Comparing themes' : gallery.dataset.palette, mode, screen, song.title].join(', ');
  fit();
}

function choose(color) {
  before = false;
  comparing = false;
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
  else comparing = !comparing;
  draw();
}

document.addEventListener('click', event => {
  const button = event.target.closest('button');
  if (!button) return;
  const data = button.dataset;
  if (data.palette) {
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
  }
});
$('next').onclick = () => step(1);
$('prev').onclick = () => step(-1);
$('full').onclick = fullScreen;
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
  else if (key === 'g') $('compare').click();
  else if (key === 'f') fullScreen();
  else if (key === 'escape') back();
  else if (key === '?') $('help').click();
  else return;
  event.preventDefault();
});

draw();
