(() => {
  const demo = document.querySelector('#remote-demo');
  const songs = [...demo.querySelectorAll('.picks button')];
  const select = demo.querySelector('.ok');
  const actions = demo.querySelector('.options');
  const status = demo.querySelector('[role=status]');
  let selected = 0;
  let playing = 'Wildfire';
  let timer;
  let held = false;

  function highlight(index) {
    selected = (index + songs.length) % songs.length;
    songs.forEach((song, i) => song.setAttribute('aria-pressed', String(selected === i)));
    actions.hidden = true;
    status.textContent = 'Playing ' + playing + '. Selected ' + songs[selected].textContent + '.';
  }

  function openActions() {
    actions.hidden = false;
    status.textContent = 'Choose what to do with ' + songs[selected].textContent + '.';
    actions.querySelector('button').focus({preventScroll: true});
  }

  function startHold() {
    held = false;
    timer = setTimeout(() => {
      held = true;
      openActions();
    }, 550);
  }

  songs.forEach((song, i) => { song.onclick = () => highlight(i); });
  demo.querySelector('.prev').onclick = () => highlight(selected - 1);
  demo.querySelector('.next').onclick = () => highlight(selected + 1);
  demo.querySelector('.hold').onclick = openActions;
  select.onpointerdown = event => {
    if (event.button !== 0) return;
    select.setPointerCapture(event.pointerId);
    startHold();
  };
  select.onpointerup = select.onpointercancel = select.onlostpointercapture = () => clearTimeout(timer);
  select.oncontextmenu = event => event.preventDefault();
  select.onclick = () => {
    if (held) {
      held = false;
      return;
    }
    playing = songs[selected].textContent;
    highlight(selected);
    status.textContent = 'Now playing ' + playing + '. A short press starts the song immediately.';
  };
  demo.onkeydown = event => {
    if (!['ArrowUp', 'ArrowDown'].includes(event.key) || !actions.hidden) return;
    event.preventDefault();
    highlight(selected + (event.key === 'ArrowDown' ? 1 : -1));
    select.focus();
  };
  for (const action of actions.querySelectorAll('button')) {
    action.onclick = () => {
      highlight(selected);
      const title = songs[selected].textContent;
      if (action.value === 'next') status.textContent = title + ' plays right after ' + playing + '.';
      if (action.value === 'end') status.textContent = title + ' goes to the end. ' + playing + ' keeps playing.';
      select.focus({preventScroll: true});
    };
  }
  select.onkeydown = () => { held = false; };
  highlight(0);
  demo.hidden = false;
})();
