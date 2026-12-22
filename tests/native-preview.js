// Loaded by scripts/check-browser.py inside the offline preview, never in the APK.
(async () => {
  const results = [];
  const check = (name, pass) => results.push({name,pass:!!pass});
  const key = value => document.dispatchEvent(new KeyboardEvent('keydown',{key:value,cancelable:true}));
  const button = selector => document.querySelector(selector);
  const inside = element => {
    const r = element.getBoundingClientRect();
    return r.width && r.height && r.left >= -1 && r.top >= -1 && r.right <= innerWidth+1 && r.bottom <= innerHeight+1;
  };
  try {
    const active = () => document.querySelector('.screen.active').id;
    check('Home opens with remote focus',active()==='screen-home' && document.activeElement.matches('#screen-home button'));
    check('Remote focus has a blue ring',getComputedStyle(document.activeElement).boxShadow.includes('rgb(28, 105, 233)'));
    key('ArrowRight');
    check('Right moves between Home actions',document.activeElement.textContent.trim()==='Refresh');
    for (const name of ['home','search','artist','album','queue','account','preferences','remote-guide','now-playing']) {
      const item = name==='account' ? button('#headerSignInBtn') : button('[data-screen="'+name+'"]');
      item.click();
      check(name+' opens with visible content',active()==='screen-'+name && inside(button('.screen.active h1')));
      check(name+' has a reachable rail',inside(button('#collapseNavBtn')));
      check(name+' uses mini player only while browsing',!!button('#miniPlayer').offsetWidth===(name!=='now-playing'));
    }
    button('#collapseNavBtn').click();
    check('Navigation collapses',button('#tvNav').classList.contains('collapsed'));
    button('#collapseNavBtn').click();
    const pulses = () => button('.lyrics-box').getAnimations({subtree:true});
    const lyric = button('.lyric-line.active');
    check('Only the current line has one animation per word',pulses().length===lyric.textContent.split(' ').length && pulses().every(a=>a.effect.target.parentElement===lyric));
    check('Word lift starts paused with playback',pulses().every(a=>a.playState==='paused'));
    button('#npPlayBtn').click();
    check('Playing starts the word animations',pulses().some(a=>a.playState==='running'));
    button('#npPlayBtn').click();
    const seek = button('.seek-track');
    seek.focus();const before = +seek.getAttribute('aria-valuenow');
    key('ArrowRight');
    check('Right seeks ten seconds',+seek.getAttribute('aria-valuenow')===before+10);
    button('#toggleVideoBtn').nextElementSibling.click();
    check('Fullscreen stops the word animations',pulses().length===0);
    check('Fullscreen controls visible',button('.fullscreen') && inside(button('#npPlayBtn')));
    key('Escape');
    check('Seeking switches to the new line',button('.lyric-line.active')!==lyric && pulses().length>0);
    check('Back exits fullscreen',!button('.fullscreen') && active()==='screen-now-playing');
    button('[data-screen="search"]').click();
    check('Leaving Now Playing stops the word animations',pulses().length===0);
    const voice=button('#screen-search .search-bar button');
    voice.focus();voice.click();
    check('Voice opens with modal focus',document.activeElement.closest('#listeningModal.open'));
    key('Escape');
    check('Voice cancel restores focus',document.activeElement===voice && !button('.modal-backdrop.open'));
    voice.click();button('#listeningModal button').click();
    check('Voice filters simulated catalogue',button('#searchInput').value==='Open skies' && document.querySelectorAll('#searchResults .list-row:not([hidden])').length===1);
    button('[data-screen="album"]').click();
    button('#screen-album .list-row button').click();
    check('Album actions open',button('#trackActionsModal.open'));
    button('#trackActionsModal button:nth-child(2)').click();
    button('[data-screen="queue"]').click();
    const queue = button('#queueList'), current=queue.firstElementChild;
    const upcoming=queue.children[1];
    check('Play next inserts after current',queue.children.length===4 && upcoming.textContent.includes('Open skies'));
    upcoming.querySelector('button:nth-of-type(2)').click();
    check('Move keeps current pinned',queue.children[2]===upcoming && queue.firstElementChild===current);
    upcoming.querySelector('button:last-child').click();button('#undoBtn').click();
    check('Undo restores original slot',queue.children[2]===upcoming);
    const reverse=button('#reverseBtn'), order=[...queue.children];
    reverse.previousElementSibling.focus();key('ArrowRight');
    check('Reverse is reachable by D-pad',inside(reverse) && document.activeElement===reverse);
    reverse.click();
    check('Reverse flips upcoming entries and pins the current song',
      [current, order[3], order[2], order[1]].every((row,i)=>queue.children[i]===row));
    reverse.click();
    check('A second reverse restores the order',order.every((row,i)=>queue.children[i]===row));
    button('#clearBtn').click();
    check('Reverse is disabled without upcoming songs',reverse.disabled);
    reverse.previousElementSibling.focus();key('ArrowRight');
    check('D-pad skips disabled Reverse',document.activeElement===button('#clearBtn'));
    check('Clear retains current',queue.children.length===1 && queue.firstElementChild===current);
    button('#undoBtn').click();
    check('Undo restores all upcoming entries',queue.children.length===4 && queue.children[2]===upcoming);
    button('[data-screen="artist"]').click();
    const playArtist=button('#playArtist');
    check('Artist Play all is reachable',document.activeElement===playArtist && inside(playArtist));
    playArtist.click();
    check('Reverse is disabled for one upcoming song',reverse.disabled);
    check('Artist Play all replaces the queue with the artist’s songs',queue.children.length===2 &&
      [...queue.children].every(row=>row.querySelector('.row-sub').textContent==='The Postal Service'));
    const play=button('#npPlayBtn'), mode=button('#toggleVideoBtn');
    check('Artist starts on the first song',active()==='screen-now-playing' && play.getAttribute('aria-label')==='Pause' &&
      queue.firstElementChild.textContent.includes('Air Mail') && +seek.getAttribute('aria-valuenow')===0);
    seek.focus();key('ArrowRight');
    mode.click();mode.click();
    check('Mode switches preserve playback and position',play.getAttribute('aria-label')==='Pause' && +seek.getAttribute('aria-valuenow')===10);
    play.click();mode.click();
    check('Changing mode while paused stays paused',play.getAttribute('aria-label')==='Play');
    key('Escape');
    check('Back returns to Artist Play all',active()==='screen-artist' && document.activeElement===playArtist);
    button('#headerSignInBtn').click();
    const accountLogin = button('#accountSignIn');
    check('Guest can sign in or search',document.activeElement===accountLogin &&
      inside(button('#accountGuest button')) && !button('#accountSongs').offsetWidth);
    accountLogin.click();
    check('Signed-in preview shows the channel and three likes',
      button('#accountStatusTitle').textContent==='Northline' && button('#accountStatusSub').textContent.includes('@northline') &&
      button('#accountSongs').children.length===3 && inside(button('.account-song:last-child')));
    key('ArrowDown');
    const liked = button('.account-song');
    check('Down reaches the first liked song',document.activeElement===liked);
    liked.click();
    check('Playing a like opens Now Playing',active()==='screen-now-playing' &&
      queue.firstElementChild.textContent.includes('Open skies'));
    key('Escape');
    check('Back returns to the liked song',active()==='screen-account' && document.activeElement===liked);
    button('#accountViewAll').click();
    check('View all focuses the Home library',active()==='screen-home' && document.activeElement.matches('.media-card'));
    key('Escape');
    button('.account-shortcut:last-child').click();
    check('Account can open Preferences',active()==='screen-preferences');
    key('Escape');
    accountLogin.click();
    check('Leaving the demo account hides the profile and library',!button('#accountSongs').offsetWidth &&
      button('#accountState').textContent==='Signed out' && !button('.profile-avatar img').offsetWidth);
    check('All cover art is local',Array.from(document.images).every(image=>image.src.startsWith(location.origin+'/tests/fixtures/tv-preview/covers/')));
    check('No script errors',!window.__previewErrors.length);
  } catch(error) {results.push({name:'native preview error',pass:false,detail:error.stack});}
  await fetch('/results/native',{method:'POST',body:JSON.stringify(results)});
  location.href='/__preview';
})();
