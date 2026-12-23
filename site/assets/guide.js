'use strict';

const one = selector => document.querySelector(selector);
const menu = one('.menu');
const nav = one('#primary');
const guides = one('.dropdown');
const search = one('#find');
const input = one('#find input');
const results = one('#find nav');
const viewer = one('#zoom');

function closeMenu() {
  guides.open = false;
  menu.setAttribute('aria-expanded', 'false');
  nav.classList.remove('visible');
}
menu.onclick = () => {
  const open = nav.classList.toggle('visible');
  menu.setAttribute('aria-expanded', String(open));
};
document.addEventListener('click', event => {
  if (!nav.contains(event.target) && !menu.contains(event.target)) closeMenu();
});
nav.addEventListener('focusout', event => {
  if (event.relatedTarget && !nav.contains(event.relatedTarget) && !menu.contains(event.relatedTarget)) closeMenu();
});

function showResults() {
  const query = input.value.trim().toLowerCase();
  const terms = query.split(/\s+/);
  const matches = [];
  for (const [link, page, section, text] of guideIndex) {
    const title = (page + ' ' + section).toLowerCase();
    const content = title + ' ' + text.toLowerCase();
    if (!terms.every(term => content.includes(term))) continue;
    const rank = terms.filter(term => title.includes(term)).length;
    matches.push({link, page, section, rank});
  }
  results.replaceChildren();
  for (const {link, page, section} of matches.sort((a, b) => b.rank - a.rank)) {
    const item = document.createElement('a');
    const label = document.createElement('small');
    label.textContent = page;
    item.href = link;
    item.append(label, section);
    item.onclick = () => search.close();
    results.append(item);
  }
  if (!matches.length) results.textContent = 'No matches. Try “voice”, “queue” or “install”.';
  results.scrollTop = 0;
}

function openSearch() {
  closeMenu();
  showResults();
  search.showModal();
  input.select();
}
one('.search').onclick = openSearch;
input.oninput = showResults;
search.onkeydown = event => {
  if (event.key === 'Enter' && event.target === input) results.firstElementChild?.click();
  if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
    event.preventDefault();
    const down = event.key === 'ArrowDown';
    if (event.target === input) (down ? results.firstElementChild : results.lastElementChild)?.focus();
    else (down ? event.target.nextElementSibling : event.target.previousElementSibling)?.focus();
    if (!down && event.target === results.firstElementChild) input.focus();
  }
};
document.addEventListener('keydown', event => {
  if (search.open || viewer.open || event.ctrlKey || event.altKey || event.metaKey) return;
  if (event.key === '/') {
    event.preventDefault();
    openSearch();
  }
  if (event.key === 'Escape') {
    if (guides.open) guides.querySelector('summary').focus();
    else if (nav.classList.contains('visible')) menu.focus();
    closeMenu();
  }
});
for (const dialog of [search, viewer]) {
  dialog.querySelector('button').onclick = () => dialog.close();
  dialog.onclick = event => {
    if (event.target === dialog) dialog.close();
  };
}

function enhanceGallery(figure) {
  const links = [...figure.querySelectorAll('.switcher a')];
  const screen = figure.querySelector('.screen');
  const image = screen.querySelector('img');
  const caption = figure.querySelector('figcaption');
  function show(active) {
    for (const link of links) link.setAttribute('aria-current', String(link === active));
    screen.href = image.src = active.href;
    image.alt = active.dataset.caption;
    if (caption) caption.textContent = image.alt;
    figure.classList.toggle('cool', active.href.endsWith('/lyrics.png'));
    if (!matchMedia('(prefers-reduced-motion: reduce)').matches) {
      image.animate([{opacity: .5}, {opacity: 1}], {duration: 240});
    }
  }
  for (const [i, link] of links.entries()) {
    link.onclick = event => {
      if (event.ctrlKey || event.metaKey) return;
      event.preventDefault();
      show(link);
    };
    link.onkeydown = event => {
      if (!['ArrowRight', 'ArrowLeft'].includes(event.key)) return;
      const step = event.key === 'ArrowRight' ? 1 : -1;
      const next = links[(i + step + links.length) % links.length];
      next.focus();
      show(next);
    };
  }
  screen.onclick = event => {
    if (event.ctrlKey || event.metaKey) return;
    event.preventDefault();
    const enlarged = viewer.querySelector('img');
    enlarged.src = image.src;
    enlarged.alt = image.alt;
    viewer.showModal();
  };
}
document.querySelectorAll('.gallery').forEach(enhanceGallery);

if (navigator.clipboard) {
  for (const block of document.querySelectorAll('pre')) {
    const copy = document.createElement('button');
    copy.textContent = 'Copy';
    copy.onclick = async () => {
      try {
        await navigator.clipboard.writeText(block.querySelector('code').textContent);
        copy.textContent = 'Copied';
      } catch {
        copy.textContent = 'Select text to copy';
      }
      setTimeout(() => { copy.textContent = 'Copy'; }, 2000);
    };
    block.append(copy);
  }
}
document.documentElement.classList.add('enhanced');
