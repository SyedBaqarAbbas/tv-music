// Run in the temporary Firefox profile created by scripts/check-browser.py.
(async () => {
  const results = [];
  const check = (name, pass) => results.push({ name, pass: !!pass });
  const preview = document.createElement('iframe');
  preview.width = 1200;
  preview.height = 675;
  const loaded = () => new Promise(resolve => { preview.onload = resolve; });
  const find = selector => preview.contentDocument.querySelector(selector);
  const click = selector => find(selector).click();
  const accent = selector => getComputedStyle(find(selector)).getPropertyValue('--accent').trim().toUpperCase();
  const edit = value => {
    const input = find('#fields input');
    input.focus();
    input.value = value;
    input.dispatchEvent(new Event('input'));
  };
  try {
    const ready = loaded();
    preview.src = '/dev/color-study/index.html';
    document.body.append(preview);
    await ready;
    await preview.contentDocument.fonts.ready;
    const jade = accent('#gallery');
    check('First visit uses Jade and Space Grotesk', jade === '#76E5BE' &&
      find('#gallery .tv').dataset.face === 'space' &&
      preview.contentDocument.fonts.check('670 55px "Space Grotesk"'));
    click('#type');
    click('button[data-face="fraunces"]');
    click('#customize');
    edit('oops');
    check('An invalid code leaves the last valid preview in place',
      find('#save-colors').disabled && accent('#example') === jade);
    edit('F0A');
    check('Short hex updates the draft only', accent('#example') === '#FF00AA' && accent('#gallery') === jade);
    find('#wheel').dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight' }));
    check('The wheel synchronizes the hex field', accent('#example') !== '#FF00AA' &&
      find('#fields input').value === accent('#example'));
    click('#reset-colors');
    check('Reset restores all starting colors', accent('#example') === jade);
    edit('#051A1B');
    check('Low contrast gives a warning', find('#color-hint.warning'));
    click('#cancel-colors');
    check('Cancel leaves the theme unchanged', find('#custom').hidden && accent('#gallery') === jade);
    click('#customize');
    edit('#CD45EF');
    click('[data-view="lyrics"]');
    click('#save-colors');
    check('Save applies the theme to the previewed screen', find('#gallery .lyrics') && accent('#gallery') === '#CD45EF');
    const reloaded = loaded();
    preview.contentWindow.location.reload();
    await reloaded;
    check('Custom colors and chosen font survive a reload',
      accent('#gallery') === '#CD45EF' && find('#gallery .tv').dataset.face === 'fraunces');
    click('#palettes [data-palette="jade"]');
    check('Jade is unchanged', accent('#gallery') === jade);
    click('#compare');
    check('Compare includes the saved theme', accent('.tile[data-palette="custom"]') === '#CD45EF');
  } catch (error) {
    results.push({ name: 'design preview error', pass: false, detail: error.stack });
  }
  await fetch('/results/design', { method: 'POST', body: JSON.stringify(results) });
  location.href = '/__native';
})();
