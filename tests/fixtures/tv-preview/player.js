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
  const wave = document.createElement('canvas');
  wave.className = 'played';
  wave.setAttribute('aria-hidden', 'true');
  rail.prepend(wave);
  const ctx = wave.getContext('2d');
  let frame, started, last, position = 0, duration = 1, playing = false;
  function draw(at) {
    const span = wave.width / 2;
    const fraction = Math.min(1, Math.max(0, at / duration));
    rail.style.setProperty('--played', (100 * fraction) + '%');
    const length = span * fraction - 4;
    ctx.clearRect(0, 0, span, 28);
    if (length <= 0) return;
    ctx.beginPath();
    ctx.moveTo(0, 14);
    const wavelength = span < 220 ? 15 : 20;
    for (let x = 1; x < length; x++) {
      const i = x / span * (peaks.length - 1), a = Math.floor(i);
      const height = peaks[a] + (peaks[a+1] - peaks[a]) * (i-a);
      const fade = Math.min(1, x/5, (length-x)/5);
      ctx.lineTo(x, 14 + height * fade * Math.sin(2 * Math.PI * (x/wavelength + at * .68)));
    }
    ctx.lineTo(length, 14);
    ctx.stroke();
  }
  function animate(now) {
    if (now - last >= 32) {
      last = now;
      draw(position + (now - started) / 1000);
    }
    frame = requestAnimationFrame(animate);
  }
  function refresh() {
    cancelAnimationFrame(frame);
    if (!rail.clientWidth || document.hidden) return;
    if (wave.width !== rail.clientWidth * 2 || wave.height !== 56) {
      wave.width = rail.clientWidth * 2;
      wave.height = 56;
      ctx.scale(2, 2);
      ctx.strokeStyle = '#f6f8ff';
      ctx.lineCap = ctx.lineJoin = 'round';
      ctx.lineWidth = 2;
    }
    last = performance.now();
    draw(position + (playing ? (last - started) / 1000 : 0));
    if (playing) frame = requestAnimationFrame(animate);
  }
  new ResizeObserver(refresh).observe(rail);
  return {
    position(seconds, total, running) {
      position = seconds;
      duration = total;
      playing = running;
      started = performance.now();
      refresh();
    },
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
