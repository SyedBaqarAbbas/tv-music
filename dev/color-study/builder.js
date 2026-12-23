'use strict';

const themeBuilder = (() => {
  const dialog = document.getElementById('builder');
  const preview = document.getElementById('example');
  const wheel = document.getElementById('wheel');
  const brightness = document.getElementById('brightness');
  const hint = document.getElementById('color-hint');
  const fields = document.getElementById('fields');
  const save = document.getElementById('save-colors');
  const roles = { accent: 'Accent', bg: 'Background', glow: 'Background glow', ink: 'Text', secondary: 'Secondary text' };
  const keys = Object.keys(roles);
  let initial, draft, active, hue, saturation, value;

  function hex(input) {
    const raw = input.trim().replace(/^#/, '').toUpperCase();
    if (!/^([A-F0-9]{3}|[A-F0-9]{6})$/.test(raw)) return null;
    return '#' + (raw.length === 3 ? raw.replace(/./g, '$&$&') : raw);
  }

  function restore(theme) {
    if (!theme || !keys.every(key => typeof theme[key] === 'string' && hex(theme[key]))) return null;
    return Object.fromEntries(keys.map(key => [key, hex(theme[key])]));
  }

  function rgb(color) {
    return color.slice(1).match(/../g).map(pair => parseInt(pair, 16) / 255);
  }

  function luminance(color) {
    const [r, g, b] = rgb(color).map(v => v <= .04045 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4);
    return .2126 * r + .7152 * g + .0722 * b;
  }

  function contrast(a, b) {
    const x = luminance(a) + .05, y = luminance(b) + .05;
    return Math.max(x, y) / Math.min(x, y);
  }

  function apply(element, theme) {
    for (const key of keys) element.style.setProperty('--custom-' + key, theme[key]);
    const dark = contrast(theme.accent, '#000000') >= contrast(theme.accent, '#FFFFFF');
    element.style.setProperty('--custom-on-accent', dark ? '#000000' : '#FFFFFF');
  }

  // The wheel maps angle to hue and distance from the center to saturation.
  // Retain the last hue on neutral colors so the user can add saturation again.
  function setWheel(color) {
    const [r, g, b] = rgb(color);
    value = Math.max(r, g, b);
    const delta = value - Math.min(r, g, b);
    saturation = value ? delta / value : 0;
    if (delta) {
      const sector = value === r ? (g - b) / delta : value === g ? 2 + (b - r) / delta : 4 + (r - g) / delta;
      hue = (sector * 60 + 360) % 360;
    }
    positionWheel();
  }

  function wheelColor(level) {
    const channel = n => {
      const k = (n + hue / 60) % 6;
      const intensity = level * (1 - saturation * Math.max(0, Math.min(k, 4 - k, 1)));
      return Math.round(255 * intensity).toString(16).padStart(2, '0');
    };
    return ('#' + channel(5) + channel(3) + channel(1)).toUpperCase();
  }

  function positionWheel() {
    const angle = hue * Math.PI / 180;
    const cursor = wheel.firstElementChild;
    cursor.style.left = (50 + 50 * saturation * Math.sin(angle)) + '%';
    cursor.style.top = (50 - 50 * saturation * Math.cos(angle)) + '%';
    cursor.style.background = draft[active];
    wheel.style.setProperty('--value', value);
    brightness.value = value * 100;
    brightness.style.setProperty('--bright', wheelColor(1));
    brightness.setAttribute('aria-valuetext', Math.round(value * 100) + '%');
  }

  function update() {
    apply(preview, draft);
    const invalid = fields.querySelector('[aria-invalid=true]');
    const low = ['ink', 'secondary', 'accent'].filter(key =>
      Math.min(contrast(draft[key], draft.bg), contrast(draft[key], draft.glow)) < 4.5);
    save.disabled = !!invalid;
    hint.classList.toggle('warning', !!invalid || low.length > 0);
    hint.textContent = invalid ? 'Use 3 or 6 hex digits, like #76E5BE.'
      : low.length ? 'Low contrast for ' + low.map(key => roles[key].toLowerCase()).join(', ') + '.'
      : 'Text and accent contrast is at least 4.5 to 1 against both background colors.';
  }

  const inputs = {};
  function activate(key) {
    active = key;
    for (const role of keys) inputs[role].parentElement.classList.toggle('editing', role === key);
    setWheel(draft[key]);
  }

  function change(key, color, fromWheel) {
    const input = inputs[key];
    input.setAttribute('aria-invalid', !color);
    if (color) {
      draft[key] = color;
      input.parentElement.style.setProperty('--sample', color);
      if (fromWheel) {
        input.value = color;
        positionWheel();
      } else setWheel(color);
    }
    update();
  }

  for (const key of keys) {
    const label = document.createElement('label');
    label.innerHTML = `<i></i><span>${roles[key]}</span>
      <input type="text" aria-label="${roles[key]} hex" aria-describedby="color-hint" spellcheck="false"
        autocapitalize="characters" autocomplete="off">`;
    const input = inputs[key] = label.querySelector('input');
    input.onfocus = () => { activate(key); input.select(); };
    input.oninput = () => change(key, hex(input.value), false);
    input.onblur = () => { if (hex(input.value)) input.value = draft[key]; };
    fields.append(label);
  }

  function reset() {
    draft = { ...initial };
    for (const key of keys) {
      inputs[key].value = draft[key];
      inputs[key].parentElement.style.setProperty('--sample', draft[key]);
      inputs[key].removeAttribute('aria-invalid');
    }
    hue = 0;
    activate('accent');
    update();
  }

  function pick(event) {
    const box = wheel.getBoundingClientRect();
    const x = event.clientX - box.left - box.width / 2;
    const y = event.clientY - box.top - box.height / 2;
    hue = (Math.atan2(x, -y) * 180 / Math.PI + 360) % 360;
    saturation = Math.min(1, Math.hypot(x, y) * 2 / box.width);
    change(active, wheelColor(value), true);
  }

  wheel.onpointerdown = event => {
    if (!event.isPrimary || event.button !== 0) return;
    wheel.setPointerCapture(event.pointerId);
    pick(event);
  };
  wheel.onpointermove = event => { if (wheel.hasPointerCapture(event.pointerId)) pick(event); };
  wheel.onkeydown = event => {
    const step = event.shiftKey ? 10 : 1;
    switch (event.key) {
      case 'ArrowLeft': hue = (hue + 360 - step) % 360; break;
      case 'ArrowRight': hue = (hue + step) % 360; break;
      case 'ArrowUp': saturation = Math.min(1, saturation + step / 100); break;
      case 'ArrowDown': saturation = Math.max(0, saturation - step / 100); break;
      default: return;
    }
    event.preventDefault();
    change(active, wheelColor(value), true);
  };
  brightness.oninput = () => {
    value = brightness.valueAsNumber / 100;
    change(active, wheelColor(value), true);
  };

  function fit() {
    const tv = preview.querySelector('.tv');
    if (tv) tv.style.transform = 'scale(' + preview.getBoundingClientRect().width / 960 + ')';
  }
  new ResizeObserver(fit).observe(preview);
  document.getElementById('reset-colors').onclick = reset;
  document.getElementById('cancel-colors').onclick = document.getElementById('dismiss').onclick = () => dialog.close();

  dialog.onclose = () => { if (!dialog.open) preview.replaceChildren(); };

  function open(base, view, render, names, current, commit) {
    const style = getComputedStyle(base);
    const name = document.getElementById('theme-name');
    const choice = document.getElementById('update-choice');
    const updateExisting = document.getElementById('update-existing');
    const taken = new Set([...names, 'Jade', 'Iris', 'Ember'].map(n => n.toLowerCase()));
    let next = 1;
    while (taken.has('custom ' + next)) next++;
    name.value = 'Custom ' + next;
    name.setCustomValidity('');
    name.oninput = () => name.setCustomValidity('');
    choice.hidden = !current;
    choice.querySelector('span').textContent = current;
    updateExisting.checked = false;
    updateExisting.onchange = () => {
      name.disabled = updateExisting.checked;
      save.textContent = updateExisting.checked ? 'Update theme' : 'Save as new';
    };
    updateExisting.onchange();
    initial = Object.fromEntries(keys.map(key => [key, hex(style.getPropertyValue('--' + key))]));
    const tabs = dialog.querySelectorAll('[data-view]');
    function show(next) {
      view = next;
      for (const tab of tabs) tab.setAttribute('aria-pressed', tab.dataset.view === view);
      preview.innerHTML = render(view);
      fit();
    }
    for (const tab of tabs) tab.onclick = () => show(tab.dataset.view);
    document.getElementById('editor').onsubmit = event => {
      event.preventDefault();
      if (save.disabled) return;
      const title = name.value.trim();
      if (!updateExisting.checked && (!title || taken.has(title.toLowerCase()))) {
        name.setCustomValidity('Choose a unique theme name.');
        name.reportValidity();
        return;
      }
      dialog.close();
      commit(draft, view, title, updateExisting.checked);
    };
    reset();
    dialog.showModal();
    show(view);
  }

  return { open, restore, apply };
})();
