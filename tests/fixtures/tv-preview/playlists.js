// Like TV Favourites, the offline demo keeps its data for this page session.
'use strict';
const playlists = [];
let activePlaylist;
const songCount = list => list.tracks.length + (list.tracks.length === 1 ? ' song' : ' songs');

function listButton(label, action) {
  const button = document.createElement('button');
  button.className = 'list-row';
  button.textContent = label;
  button.setAttribute('data-focusable', '');
  button.onclick = action;
  return button;
}

function playlistDialog(title, ...controls) {
  closeModals();
  $('#playlistPrompt').textContent = title;
  $('#playlistOptions').replaceChildren(...controls);
  openModal('playlistModal');
  $('#playlistModal .modal-card').scrollTop = 0;
}

function renderPlaylists() {
  playlists.sort((a, b) => a.title.localeCompare(b.title));
  const rows = $('#playlistRows');
  rows.replaceChildren();
  if (!playlists.length) rows.textContent = 'Choose New playlist or Add to playlist from a song’s actions.';
  for (const list of playlists) {
    // Keep the original button as a focus target when returning to a renamed list.
    if (!list.button) list.button = listButton('', () => {
      navigateTo('playlist');
      renderPlaylist(list);
      $(list.tracks.length ? '#playPlaylist' : '#findMusic').focus();
    });
    list.button.textContent = list.title + ' · ' + songCount(list);
    rows.append(list.button);
  }
}

function backToPlaylists() {
  const last = historyStack[historyStack.length - 1];
  navigateTo('playlists', last?.screen === 'playlists' ? historyStack.pop() : {});
}

function namePlaylist(existing, tracks = []) {
  if (!existing && playlists.length >= 100) return showToast('TV storage holds up to 100 playlists.');
  if (tracks.length > 200) return showToast('Select up to 200 songs.');
  const input = document.createElement('input');
  input.id = 'playlistName';
  input.maxLength = 100;
  input.placeholder = 'Playlist name';
  input.setAttribute('aria-label', 'Playlist name');
  input.setAttribute('data-focusable', '');
  input.value = existing?.title || '';
  const verb = existing ? 'Rename' : 'Create';
  playlistDialog(verb + ' playlist', input, listButton(verb, () => {
    const title = input.value.trim();
    if (!title || /[\p{Cc}\p{Cf}]/u.test(title)) {
      $('#playlistPrompt').textContent = 'Choose a name of 1–100 characters.';
      return input.focus();
    }
    closeModals();
    const list = existing || {tracks};
    list.title = title;
    if (!existing) playlists.push(list);
    renderPlaylists();
    if (existing) renderPlaylist(list);
    else if (currentScreen === 'playlists') {
      list.button.focus();
      list.button.click();
    } else showToast('Saved to ' + title);
  }), listButton('Cancel', closeModals));
  input.focus();
  input.select();
}

function choosePlaylist(tracks) {
  if (!playlists.length) return namePlaylist(null, tracks);
  playlistDialog('Add to playlist', listButton('New playlist', () => namePlaylist(null, tracks)),
    ...playlists.map(list => listButton(list.title + ' · ' + songCount(list), () => {
      closeModals();
      if (list.tracks.length + tracks.length > 200) return showToast('Select up to 200 songs.');
      list.tracks.push(...tracks);
      renderPlaylists();
      if (list === activePlaylist) renderPlaylist(list);
      showToast('Added to ' + list.title);
    })));
}

function confirmDeletePlaylist() {
  playlistDialog('Delete “' + activePlaylist.title + '”?', listButton('Cancel', closeModals),
    listButton('Delete', () => {
      closeModals();
      playlists.splice(playlists.indexOf(activePlaylist), 1);
      // Do not let Back reopen a previously visited, now deleted playlist.
      for (let i = historyStack.length - 1; i >= 0; i--) {
        if (historyStack[i].playlist === activePlaylist) historyStack.splice(i, 1);
      }
      activePlaylist = null;
      renderPlaylists();
      backToPlaylists();
    }));
}

function renderPlaylist(list = activePlaylist) {
  activePlaylist = list;
  $('#playlistTitle').textContent = list.title;
  $('#playlistCount').textContent = songCount(list);
  const songs = $('#playlistSongs');
  const focused = [...songs.children].indexOf(document.activeElement.closest('.list-row'));
  songs.replaceChildren();
  for (const button of $$('#screen-playlist > .action-row button:not(#findMusic)')) {
    button.disabled = !list.tracks.length;
  }
  if (!list.tracks.length) songs.textContent = 'Choose Find music, then open a song’s actions and select Add to playlist.';
  list.tracks.forEach((track, i) => {
    const row = $('#screen-album .list-row').cloneNode(true);
    row.querySelector('.row-title').textContent = (i + 1) + '. ' + track.title;
    row.querySelector('.row-sub').textContent = track.artist;
    row.querySelector('img').src = track.cover;
    row.querySelector('img').alt = track.title;
    row.onclick = () => { selection = track; playSelected(); };
    row.querySelector('button').onclick = event => {
      event.stopPropagation();
      openTrackActions(track.title, track.artist);
      const edits = $('#playlistEdits');
      function edit(to) {
        closeModals();
        list.tracks.splice(i, 1);
        if (to !== undefined) list.tracks.splice(to, 0, track);
        renderPlaylists();
        renderPlaylist(list);
        songs.children[to ?? Math.min(i, list.tracks.length - 1)]?.focus();
      }
      if (i > 0) edits.append(listButton('Move up', () => edit(i - 1)));
      if (i < list.tracks.length - 1) edits.append(listButton('Move down', () => edit(i + 1)));
      edits.append(listButton('Remove from playlist', () => edit()));
    };
    songs.append(row);
  });
  if (focused >= 0) (songs.children[focused] || $('#findMusic')).focus();
}

function queuePlaylist(next) {
  if (activePlaylist.tracks.length + queue.children.length > 200) return showToast('The queue holds up to 200 songs.');
  addToQueue(activePlaylist.tracks, next);
  showToast(next ? 'Playlist will play next' : 'Playlist added to queue');
}

function queueTrack(row) {
  return {
    title: row.querySelector('.row-title').textContent.replace(' (Now Playing)', ''),
    artist: row.querySelector('.row-sub').textContent,
    cover: row.querySelector('img').src
  };
}

function saveQueue() {
  choosePlaylist([...queue.children].map(queueTrack));
}

renderPlaylists();
