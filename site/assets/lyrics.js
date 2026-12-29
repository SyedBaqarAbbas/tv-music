(() => {
  const demo = document.querySelector('#lyric-demo');
  if (!demo) return;

  const play = demo.querySelector('.lyric-controls button');
  const elapsed = demo.querySelector('.lyric-controls span');
  const slider = demo.querySelector('input');
  const duration = Number(slider.max);
  const buttons = [...demo.querySelectorAll('.lyric-cues button')];
  const clock = seconds => '0:' + String(Math.floor(seconds)).padStart(2, '0');

  // Give longer words more time within each line, as the TV does.
  const cues = buttons.map((button, index) => {
    const start = Number(button.dataset.start);
    const end = index + 1 < buttons.length ? Number(buttons[index + 1].dataset.start) : duration;
    const words = button.textContent.split(' ');
    const weights = words.map(word => 2 + Math.min(8, word.length));
    const unit = (end - start) / weights.reduce((a, b) => a + b);
    const label = document.createElement('span');
    let at = start;
    const highlights = words.map((word, i) => {
      const span = document.createElement('span');
      span.textContent = word;
      if (i) label.append(' ');
      label.append(span);
      const highlight = { span, at };
      at += weights[i] * unit;
      return highlight;
    });
    button.replaceChildren(clock(start), label);
    button.addEventListener('click', () => seek(start));
    return { button, end, highlights };
  });

  let timer, origin, current;
  function pause() {
    clearInterval(timer);
    timer = undefined;
    play.setAttribute('aria-label', 'Play lyrics');
    play.classList.remove('playing');
  }

  function render(seconds) {
    slider.value = seconds;
    const time = slider.valueAsNumber;
    if (!current || clock(time) !== elapsed.textContent) {
      slider.setAttribute('aria-valuetext', clock(time) + ' of ' + clock(duration));
      elapsed.textContent = clock(time);
    }
    const cue = cues.find(c => time < c.end) || cues[cues.length - 1];
    if (cue !== current) {
      current?.button.removeAttribute('aria-current');
      cue.button.setAttribute('aria-current', 'time');
      current = cue;
    }
    for (const { span, at } of cue.highlights) span.classList.toggle('lit', time >= at);
    if (time === duration) pause();
  }

  function seek(seconds) {
    origin = performance.now() - seconds * 1000;
    render(seconds);
  }

  slider.addEventListener('input', () => seek(slider.valueAsNumber));
  play.addEventListener('click', () => {
    if (timer) return pause();
    seek(slider.valueAsNumber === duration ? 0 : slider.valueAsNumber);
    play.setAttribute('aria-label', 'Pause lyrics');
    play.classList.add('playing');
    timer = setInterval(() => render((performance.now() - origin) / 1000), 100);
  });
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) pause();
  });
  new IntersectionObserver(([entry]) => {
    if (!entry.isIntersecting) pause();
  }).observe(demo);

  render(0);
  demo.hidden = false;
})();
