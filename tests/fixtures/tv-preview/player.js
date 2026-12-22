// Shared offline fixtures. The previews have no audio stream or account access.
'use strict';
const previewPlayer = (() => {
  const heart = document.querySelector('#heart'), repeat = document.querySelector('#repeat');
  const rail = document.querySelector('.seek-track');
  const modes = ['Repeat off', 'Repeat one', 'Repeat all'];
  let mode = 0;
  heart.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21C10 19 2 14 2 8.5C2 3 9 1 12 6C15 1 22 3 22 8.5C22 14 14 19 12 21Z"/></svg>';
  repeat.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M17 2l3 3-3 3M4 11V9a4 4 0 014-4h12M7 22l-3-3 3-3m13-3v2a4 4 0 01-4 4H4"/><path class="one" d="M10 10l2.5-1.5v7"/></svg>';
  const peaks = [4,6,9,7,4,3,6,10,5,6,8,4,7,9,5,3,6,4,5,8,10,5,3,6,9,4,6,7,5,7,5,4];
  let curve = 'M0 14';
  peaks.forEach((height,i) => {
    const y = height * (i % 2 ? 1 : -1) * 4 / 3;
    curve += 'c3 ' + y + ' 7 ' + y + ' 10 0';
  });
  rail.insertAdjacentHTML('afterbegin','<svg aria-hidden="true" viewBox="0 0 320 28" preserveAspectRatio="none">' +
    '<path d="' + curve + '"/><path class="played" d="' + curve + '"/></svg>');
  return {
    position: fraction => rail.style.setProperty('--played', (100 * fraction) + '%'),
    favourite(saved) {
      heart.setAttribute('aria-pressed', saved);
      heart.setAttribute('aria-label', saved ? 'Remove from favourites' : 'Add to favourites');
    },
    cycle() {
      mode = (mode + 1) % modes.length;
      repeat.setAttribute('aria-label', modes[mode]);
      repeat.setAttribute('aria-pressed', mode !== 0);
      return modes[mode];
    },
    get repeat() { return mode; }
  };
})();
