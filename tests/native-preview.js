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
    const favourites = button('[data-screen="favourites"]');
    button('#collapseNavBtn').click();
    await new Promise(resolve => setTimeout(resolve, 250));
    button('[data-screen="search"]').focus();
    key('ArrowDown');
    check('Collapsed rail exposes the Favourites heart below Search',document.activeElement===favourites &&
      favourites.getAttribute('aria-label')==='Favourites' && inside(favourites.querySelector('svg')));
    check('Mini player leaves the expand button clear',button('#collapseNavBtn').getBoundingClientRect().bottom <
      button('#miniPlayer').getBoundingClientRect().top);
    favourites.click();
    check('Empty Favourites offers Find music',active()==='screen-favourites' && favourites.classList.contains('active') &&
      inside(button('#favouritesEmpty')) && button('#favouritesEmpty').textContent.includes('heart') &&
      document.activeElement.textContent.trim()==='Find music');
    key('Escape');
    check('Back restores focus to the Favourites shortcut',active()==='screen-home' && document.activeElement===favourites);
    button('#collapseNavBtn').click();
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
    const heart = button('#heart'), repeat = button('#repeat');
    button('#npPlayBtn').focus();
    for (let i=0; i<3; i++) key('ArrowLeft');
    check('Heart reachable from Play',document.activeElement===heart && inside(heart));
    heart.click();
    check('Heart saves the current track',heart.getAttribute('aria-pressed')==='true');
    for (let i=0; i<6; i++) key('ArrowRight');
    check('Repeat reachable on the right',document.activeElement===repeat && inside(repeat));
    for (const mode of ['Repeat one','Repeat all','Repeat off']) {
      repeat.click();
      check('Now Playing and Queue share '+mode,repeat.getAttribute('aria-label')===mode && button('#queueRepeat').textContent===mode);
    }
    check('Audio has larger lyrics',getComputedStyle(lyric).fontSize==='22px');
    button('#toggleVideoBtn').click();
    check('Video retains compact lyrics',getComputedStyle(lyric).fontSize==='15px');
    button('#toggleVideoBtn').click();
    check('Only the current line has one animation per word',pulses().length===lyric.textContent.split(' ').length && pulses().every(a=>a.effect.target.parentElement===lyric));
    check('Word lift starts paused with playback',pulses().every(a=>a.playState==='paused'));
    const seek = button('.seek-track'), wave = seek.querySelector('canvas');
    const waveAtRest = wave.toDataURL();
    button('#npPlayBtn').click();
    check('Playing starts the word animations',pulses().some(a=>a.playState==='running'));
    await new Promise(resolve => setTimeout(resolve, 180));
    check('Wave ripples during playback',waveAtRest!==wave.toDataURL());
    button('#npPlayBtn').click();
    const frozen = wave.toDataURL();
    await new Promise(resolve => setTimeout(resolve, 100));
    check('Pause freezes the waveform',frozen===wave.toDataURL());
    const tail = wave.getContext('2d').getImageData(wave.width/2,0,wave.width/2,wave.height);
    check('Unplayed rail stays straight',!tail.data.some(Boolean) && getComputedStyle(seek,'::before').height==='2px');
    const waveStart = seek.style.getPropertyValue('--played');
    seek.focus();const before = +seek.getAttribute('aria-valuenow');
    key('ArrowRight');
    check('Waveform progress follows the seek',inside(seek) && frozen!==wave.toDataURL() && seek.style.getPropertyValue('--played')!==waveStart);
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
    upcoming.querySelector('button:nth-of-type(3)').click();button('#undoBtn').click();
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
    const playlistNav = button('[data-screen="playlists"]');
    playlistNav.focus();
    playlistNav.click();
    check('Playlists opens signed out with a focused creation action',
      inside(playlistNav) && active()==='screen-playlists' && document.activeElement===button('#newPlaylist'));
    button('#newPlaylist').click();
    key('Enter');
    check('An empty playlist name stays in the editor',document.activeElement===button('#playlistName') &&
      button('#playlistPrompt').textContent.includes('1–100'));
    button('#playlistName').value='  Evening <mix>  ';
    key('Enter');
    check('New empty list has a literal name and a way to find music',
      active()==='screen-playlist' && button('#playlistTitle').textContent==='Evening <mix>' &&
      inside(button('#findMusic')) && document.activeElement===button('#findMusic') && button('#playPlaylist').disabled);
    button('#findMusic').click();
    const songAction=button('#searchResults button');
    songAction.focus();songAction.click();
    button('#addToPlaylist').click();
    key('ArrowDown');
    check('D-pad reaches the existing playlist',document.activeElement.textContent==='Evening <mix> · 0 songs');
    document.activeElement.click();
    check('Adding a song returns to its actions',document.activeElement===songAction);
    key('Escape');
    check('Back shows the updated playlist',active()==='screen-playlist' && button('#playlistCount').textContent==='1 song');
    button('#renamePlaylist').click();
    button('#playlistName').value='Evening';
    key('Enter');key('Escape');
    check('Back restores the renamed playlist row',document.activeElement===button('#playlistRows button') &&
      document.activeElement.textContent==='Evening · 1 song');
    button('[data-screen="queue"]').click();
    button('#saveQueue').click();
    button('#playlistOptions button:last-child').click();
    playlistNav.click();
    button('#playlistRows button').click();
    const playlistSongs=button('#playlistSongs');
    check('Save queue includes current, upcoming and duplicates',document.activeElement===button('#playPlaylist') && playlistSongs.children.length===5 &&
      playlistSongs.children[1].textContent.includes('Open skies') && playlistSongs.lastElementChild.textContent.includes('Cold Hard Fact'));
    playlistSongs.lastElementChild.querySelector('button').click();
    button('#playlistEdits button').click();
    check('Move up preserves focus on the moved song',document.activeElement===playlistSongs.children[3] &&
      document.activeElement.textContent.includes('Cold Hard Fact'));
    playlistSongs.firstElementChild.querySelector('button').click();
    button('#playlistEdits button:last-child').click();
    check('Removing one copy leaves the other and does not edit the queue',playlistSongs.children.length===4 &&
      playlistSongs.firstElementChild.textContent.includes('Open skies') && queue.firstElementChild===current);
    button('#playPlaylist + button').click();
    check('Play next inserts a whole list after the current song',queue.children.length===8 &&
      queue.firstElementChild===current && queue.children[3].textContent.includes('Cold Hard Fact'));
    button('#playPlaylist').click();
    check('Play all starts a fresh queue in playlist order',active()==='screen-now-playing' &&
      queue.children.length===4 && queue.children[2].textContent.includes('Cold Hard Fact'));
    button('#playingActions').click();
    button('#addToPlaylist').click();
    key('Escape');key('Escape');
    button('#deletePlaylist').click();
    key('Escape');
    check('Cancelling deletion retains the list',active()==='screen-playlist' && playlistSongs.children.length===4);
    button('#deletePlaylist').click();
    button('#playlistOptions button:last-child').click();
    check('Confirmed delete returns to empty playlists without clearing playback',
      active()==='screen-playlists' && !button('#playlistRows button') && queue.children.length===4);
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
    check('Heart tracks song changes',heart.getAttribute('aria-pressed')==='false');
    seek.focus();key('ArrowRight');
    mode.click();mode.click();
    check('Mode switches preserve playback and position',play.getAttribute('aria-label')==='Pause' && +seek.getAttribute('aria-valuenow')===10);
    play.click();mode.click();
    check('Changing mode while paused stays paused',play.getAttribute('aria-label')==='Play');
    key('Escape');
    check('Back returns to Artist Play all',active()==='screen-artist' && document.activeElement===playArtist);
    button('[data-screen="home"]').click();
    button('#favouritesTab').click();
    check('Saved track is available on Home',button('#favourites .media-title')?.textContent==='Open skies');
    favourites.click();
    const saved = button('#favouritesGrid .media-card');
    check('Favourites focuses the first saved song',saved===document.activeElement && inside(saved) &&
      saved.textContent.includes('Open skies') && button('#favouritesEmpty').hidden);
    saved.click();
    check('Sidebar favourite opens Now Playing',active()==='screen-now-playing' && heart.getAttribute('aria-pressed')==='true');
    key('Escape');
    check('Back from Now Playing restores the saved card',active()==='screen-favourites' && document.activeElement===saved);
    button('[data-screen="home"]').click();
    button('#favourites .media-card').click();
    check('Playing a saved song restores its heart',heart.getAttribute('aria-pressed')==='true');
    heart.click();
    check('Removing a favourite updates Home and Favourites',!button('#favourites .media-card') && !button('#favouritesGrid .media-card'));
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
    check('View all focuses the Home library',active()==='screen-home' && document.activeElement.matches('#likedSongs .media-card'));
    key('Escape');
    button('.account-shortcut:last-child').click();
    check('Account can open Preferences',active()==='screen-preferences');
    key('Escape');
    accountLogin.click();
    check('Leaving the demo account hides the profile and library',!button('#accountSongs').offsetWidth &&
      button('#accountState').textContent==='Signed out' && !button('.profile-avatar img').offsetWidth);
    button('[data-screen="home"]').click();
    const followed = button('#followedTab'), artistCard = button('#followedCard');
    button('#favouritesTab').focus();key('ArrowRight');
    check('Followed artists is reachable from TV Favourites',document.activeElement===followed && inside(followed));
    followed.click();key('ArrowRight');
    check('Empty artist library offers search',inside(button('#followedEmpty')) && document.activeElement===button('#findArtists'));
    document.activeElement.click();
    check('Find artists selects Artists',active()==='screen-search' && button('#artistsFilter').classList.contains('active'));
    key('Enter');key('Enter');
    check('Artist result opens the matching page',active()==='screen-artist' && document.activeElement===playArtist);
    key('ArrowRight');
    const followArtist = button('#followArtist');
    check('Follow is reachable beside Play all',document.activeElement===followArtist && inside(followArtist));
    followArtist.click();
    check('Follow changes to Unfollow',followArtist.textContent==='Unfollow');
    key('Escape');key('Escape');
    check('Back shows the followed artist on Home',active()==='screen-home' && artistCard.offsetWidth && !button('#followedEmpty').offsetWidth);
    followed.focus();key('ArrowDown');
    check('Down reaches the followed artist',document.activeElement===artistCard);
    artistCard.click();
    check('The artist card opens its page',active()==='screen-artist' && followArtist.textContent==='Unfollow');
    followArtist.click();key('Escape');
    check('Removing the last artist returns focus to the tab',!artistCard.offsetWidth && document.activeElement===followed);
    button('#likedTab').click();
    check('Liked Songs restores the song grid',button('#likedSongs').offsetWidth && !button('#followedArtists').offsetWidth);
    check('All cover art is local',Array.from(document.images).every(image=>image.src.startsWith(location.origin+'/tests/fixtures/tv-preview/covers/')));
    check('No script errors',!window.__previewErrors.length);
  } catch(error) {results.push({name:'native preview error',pass:false,detail:error.stack});}
  await fetch('/results/native',{method:'POST',body:JSON.stringify(results)});
  location.href='/__preview';
})();
