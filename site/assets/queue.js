(() => {
  'use strict';
  const demo = document.querySelector('#queue-demo');
  if (!demo) return;

  const list = demo.querySelector('ol');
  const initial = [...list.children];
  const reverse = demo.querySelector('.reverse');
  const reset = demo.querySelector('.reset');
  const title = row => row.querySelector('b').textContent;

  function update(message) {
    reverse.disabled = list.children.length < 2;
    demo.querySelector('.empty').hidden = list.children.length > 0;
    for (const row of list.children) {
      row.querySelector('.up').disabled = !row.previousElementSibling;
      row.querySelector('.down').disabled = !row.nextElementSibling;
    }
    demo.querySelector('[role=status]').textContent = message;
  }

  for (const row of initial) {
    row.append(demo.querySelector('template').content.cloneNode(true));
    const up = row.querySelector('.up');
    const down = row.querySelector('.down');
    const remove = row.querySelector('.remove');
    up.title = 'Move ' + title(row) + ' up';
    down.title = 'Move ' + title(row) + ' down';
    remove.title = 'Remove ' + title(row);
    for (const button of [up, down, remove]) button.setAttribute('aria-label', button.title);

    function move(button) {
      if (button === up) row.previousElementSibling.before(row);
      else row.nextElementSibling.after(row);
      const position = [...list.children].indexOf(row) + 1;
      update(title(row) + ' moved to position ' + position + '.');
      const opposite = button === up ? down : up;
      (button.disabled ? opposite : button).focus();
    }
    up.onclick = () => move(up);
    down.onclick = () => move(down);
    remove.onclick = () => {
      const neighbour = row.nextElementSibling || row.previousElementSibling;
      row.remove();
      update(title(row) + ' removed. ' + list.children.length + ' remaining.');
      (neighbour ? neighbour.querySelector('.remove') : reset).focus();
    };
  }

  reverse.onclick = () => {
    const order = [...list.children].reverse();
    list.replaceChildren(...order);
    update('Upcoming songs reversed. ' + order.map(title).join(', ') + '.');
  };
  reset.onclick = () => {
    list.replaceChildren(...initial);
    update('Original queue restored.');
  };
  update('');
  demo.hidden = false;
})();
