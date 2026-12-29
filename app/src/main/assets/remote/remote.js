'use strict';
const $=id=>document.getElementById(id);
function el(tag,text='',style=''){
  const e=document.createElement(tag);e.textContent=text;e.className=style;return e;
}
const paths={
  play:'M7 4l12 8-12 8z',pause:'M8 5v14M16 5v14',
  previous:'M6 5v14M19 5 9 12l10 7z',next:'M18 5v14M5 5l10 7-10 7z',
  shuffle:'M3 6h3c5 0 7 12 12 12h3m-3-3 3 3-3 3M3 18h3c2 0 3-2 4-4m4-5c1-2 2-3 4-3h3m-3-3 3 3-3 3',
  reverse:'M7 20V4M3 8l4-4 4 4M17 4v16m-4-4 4 4 4-4',
  repeat:'M17 2l3 3-3 3M4 11V9a4 4 0 014-4h12M7 22l-3-3 3-3m13-3v2a4 4 0 01-4 4H4',
  now:'M4 9v6m5-11v16m6-14v12m5-8v4',
  search:'M17 10a7 7 0 11-14 0 7 7 0 0114 0zm-2 5 6 6',
  queue:'M3 5h18M3 12h9M3 19h7m6-10 6 5-6 5z',
  lists:'M4 5h9M4 10h6M4 15h4m10-10v12a3 3 0 11-3-3h3M18 5l4 2',
  more:'M5 12h.1M12 12h.1M19 12h.1',check:'M4 12l5 5 11-11',
  plus:'M5 12h14M12 5v14',move:'M5 9h14M5 15h14',select:'M21 12a9 9 0 11-18 0 9 9 0 0118 0z'
};
function icon(name){
  const ns='http://www.w3.org/2000/svg',s=document.createElementNS(ns,'svg'),p=document.createElementNS(ns,'path');
  s.setAttribute('viewBox','0 0 24 24');s.setAttribute('aria-hidden','true');
  p.setAttribute('stroke','currentColor');p.setAttribute('stroke-linejoin','round');p.setAttribute('stroke-linecap','round');
  p.setAttribute('stroke-width',['pause','more'].includes(name)?3.5:1.9);
  p.setAttribute('fill',['play','next','previous'].includes(name)?'currentColor':'none');
  p.setAttribute('d',paths[name]);s.append(p);return s;
}
function btn(text,run,cls='',symbol=''){
  const b=el('button',symbol?'':text,cls);b.type='button';
  if(symbol){b.append(icon(symbol));b.setAttribute('aria-label',text);b.title=text;}
  b.onclick=()=>{if(b.closest('dialog'))$('sheet').close();perform(run);};return b;
}
function disabled(b,condition){b.disabled=!!condition;return b;}
function pressed(b,v){b.setAttribute('aria-pressed',String(!!v));return b;}
function sheet(title,...children){
  $('choices').replaceChildren(el('h2',title),...children);
  if(!$('sheet').open)$('sheet').showModal();
  $('sheet').scrollTop=0;
}
let toastTimer;
function toast(message){
  $('toast').textContent=message;$('toast').hidden=false;
  clearTimeout(toastTimer);toastTimer=setTimeout(()=>$('toast').hidden=true,4200);
}
async function perform(run){try{await run();}catch(e){toast(e.message);}}
let session=sessionStorage.getItem('remote')||'',state=null,queue=[],selected=[],tab='now',connected=false;
let searchPreview=null,focusTimer,focusedId='';
function previewHint(){
  if(document.hidden||tab!=='search'||!searchPreview||searching||$('query').value.trim()!==searchPreview.query)return {};
  return {first:searchPreview.first,focus:$('sheet').open?focusedId:''};
}
$('sheet').addEventListener('close',()=>{
  clearTimeout(focusTimer);focusedId='';
  if(!$('sheet').open&&$('playbackLog'))$('choices').replaceChildren();
});
let timer,refreshId=0,writing=false,seekActive=false,discovery=0,libraryView=0;
const landing='Open Connect phone on the TV, then check both devices are on the same home network.';
$('device').value=/iPhone/i.test(navigator.userAgent)?'iPhone':/Android/i.test(navigator.userAgent)?'Android phone':'My phone';
if(location.protocol==='http:')$('warning').textContent+=' Local control is unencrypted.';
function status(text,ok=false){$('connection').textContent=text;$('connection').className=ok?'online':'';}
let songLookup;
function cancelSongLookup(){songLookup?.abort();}
function reset(message){
  cancelSongLookup();
  spotifyPending=null;$('spotifyFiles').onchange=null;
  clearTimeout(timer);refreshId++;discovery++;libraryView++;
  session='';searching=false;searchPreview=null;kind='SONG';$('query').value='';filters();source='local';forgetCovers();sessionStorage.removeItem('remote');state=null;queue=[];selected=[];connected=false;
  for(const id of ['results','library','selection','mini','upcoming','pinned','cover','choices','tools','title','artist','toast'])$(id).replaceChildren();
  $('selection').hidden=$('toast').hidden=true;seekActive=false;
  $('app').hidden=$('leave').hidden=$('code').hidden=document.querySelector('footer').hidden=true;
  $('pair').hidden=$('join').hidden=false;$('instructions').textContent=message;
  $('tv').textContent='Music for TV';$('sheet').close();status('Approval required');
}
async function api(data,timeout=22000){
  const key=session,controller=new AbortController(),limit=setTimeout(()=>controller.abort(),timeout);
  try{
    if(data.op==='matchSong')songLookup=controller;
    const r=await fetch('/api',{method:'POST',cache:'no-store',credentials:'omit',
      headers:{'Content-Type':'application/json','X-TV-Remote':'1','X-Session':key},
      body:JSON.stringify(data),signal:controller.signal});
    if(!r.ok)throw Error();
    const result=await r.json();
    if(session!==key)throw Error();
    if(result.disconnected){
      const ended=state||data.op==='bye'?'Disconnected. ':'Approval declined or expired. ';
      reset(ended+landing);throw Error('This TV session ended.');
    }
    if(result.error)throw new Error(result.error);
    return result;
  }catch(e){
    if(e.name==='Error'&&e.message)throw e;
    throw new Error('Connection interrupted. Check the TV and refresh before retrying.');
  }finally{clearTimeout(limit);if(songLookup===controller)songLookup=null;}
}
$('join').onsubmit=async e=>{
  e.preventDefault();const b=e.target.querySelector('button');b.disabled=true;
  try{
    const res=await api({op:'pair',name:$('device').value.trim()},8000);
    session=res.token;sessionStorage.setItem('remote',session);
    $('join').hidden=true;$('leave').hidden=false;poll();
  }catch(e){$('instructions').textContent=e.message;}
  finally{b.disabled=false;}
};
$('leave').onclick=async()=>{try{await api({op:'bye'},2500);}catch(e){}reset('Disconnected. '+landing);};
function clearLists(){
  cancelSongLookup();
  libraryView++;$('library').replaceChildren();$('sheet').close();$('choices').replaceChildren();
  $('toast').hidden=true;$('toast').textContent='';selected=[];showSelection();
}
function suspend(){
  clearTimeout(timer);refreshId++;connected=false;seekActive=false;
  $('app').inert=true;document.querySelector('footer').inert=true;
  $('sheet').close();
  if(state?.rights&2||$('spotifyImport')){
    // Clear confidential results even when the TV has closed its listener.
    clearLists();forgetCovers();state.account='';state.rightsVersion=-1;
  }
}
let misses=0;
async function poll(){
  clearTimeout(timer);
  const n=++refreshId;
  if(!session||document.hidden)return;
  const delay=720;
  try{
    const s=await api({op:'state',...previewHint(),known:state?.version||'',rightsVersion:state?.rightsVersion??-1},4500);
    if(n!==refreshId)return;
    misses=0;
    if(s.waiting){
      $('code').textContent=s.waiting;$('code').hidden=$('leave').hidden=false;$('join').hidden=true;
      $('instructions').textContent='Match this code on your TV and choose Allow within two minutes.';
      status('Waiting for approval');return;
    }
    const first=!state,updated=first||state.version!==s.version,access=first||state.rightsVersion!==s.rightsVersion;
    if(access&&!first){
      clearLists();forgetCovers();searchPreview=null;$('results').replaceChildren();searching=false;discovery++;
      if(source===cloud&&!(s.rights&2))source='local';
    }
    const old=state;state=s;if(s.queue)queue=s.queue;
    connected=true;nextCover();$('tv').textContent=s.tv||'Music for TV';status('Connected',true);
    $('app').inert=false;document.querySelector('footer').inert=false;
    if(first){
      $('pair').hidden=true;$('app').hidden=$('leave').hidden=document.querySelector('footer').hidden=false;
      go('now');
    }
    if(access&&tab==='lists')showLibrary();
    if(updated||access||old?.playing!==s.playing||old?.shuffle!==s.shuffle||old?.repeat!==s.repeat||old?.video!==s.video||old?.notice!==s.notice||
        old?.undo!==s.undo||old?.next!==s.next||old?.previous!==s.previous||old?.problem!==s.problem)render();
    updateTime();
  }catch(e){
    if(n!==refreshId)return;
    misses++;suspend();status(misses>=3?'Disconnected':'Reconnecting…');
    if(!state)$('instructions').textContent=e.message+' '+landing;
    if(session&&!document.hidden)timer=setTimeout(poll,misses>=3?5000:1800);
  }finally{if(session&&n===refreshId&&!document.hidden)timer=setTimeout(poll,delay);}
}
document.addEventListener('visibilitychange',()=>{
  if(document.hidden)suspend();
  else if(session){status('Reconnecting…');poll();}
});
window.addEventListener('pageshow',e=>{if(e.persisted)poll();});
async function write(data){
  if(!connected||writing)throw Error(writing?'Wait for the current change.':'Reconnect before making changes.');
  writing=true;
  const seq=Math.max(Date.now(),Number(sessionStorage.getItem('seq')||0)+1);
  sessionStorage.setItem('seq',String(seq));
  try{
    if(data.op==='accountWrite')toast('Review and confirm on the TV.');
    return await api({...data,seq},data.op==='accountWrite'?300000:12000);
  }finally{writing=false;await poll();}
}
async function control(action,extra={}){
  await write({op:'control',action,current:state.current,version:state.version,...extra});
}
function go(target,fetchLists=true){
  if(target!=='lists')spotifyPending=null;
  if(target!=='lists'&&$('spotifyImport'))clearLists();
  if(target==='search'&&tab!=='search'&&!$('query').value.trim()){kind='SONG';filters();}
  tab=target;
  for(const id of ['now','search','queue','lists'])$(id).hidden=id!==tab;
  for(const b of document.querySelectorAll('nav button'))b.setAttribute('aria-current',b.dataset.id===tab?'page':'false');
  if(tab==='lists'&&fetchLists)showLibrary();
  render();window.scrollTo(0,0);
}
for(const [id,title] of Object.entries({now:'Playing',search:'Search',queue:'Queue',lists:'Playlists'})){
  const button=btn('',()=>go(id));button.dataset.id=id;button.append(icon(id),title);
  document.querySelector('nav').append(button);
}
// Request visible covers one at a time so playback and state can always use a connection.
const covers=new Map(),visibleCovers=new Set();
let fetchingCover=false;
const observer=new IntersectionObserver(entries=>{
  for(const entry of entries){
    if(entry.isIntersecting)visibleCovers.add(entry.target);
    else visibleCovers.delete(entry.target);
  }
  nextCover();
},{rootMargin:'96px'});
function forgetCovers(){
  covers.clear();observer.disconnect();visibleCovers.clear();delete $('cover').dataset.id;
}
async function nextCover(){
  if(fetchingCover||document.hidden||!connected)return;
  for(const img of visibleCovers){
    visibleCovers.delete(img);observer.unobserve(img);
    if(!img.isConnected)continue;
    const {key,large}=img.dataset,id=key+large,access=state.rightsVersion;
    if(covers.has(id)){img.src=covers.get(id);continue;}
    fetchingCover=true;
    try{
      const data=await api({op:'art',key,large:large==='1'},12000);
      if(data.image&&access===state?.rightsVersion){
        if(covers.size>=48)covers.delete(covers.keys().next().value);
        covers.set(id,data.image);if(img.isConnected)img.src=data.image;
      }else img.onerror();
    }catch(e){img.onerror();}
    finally{fetchingCover=false;}
    if(document.hidden||!connected)return;
  }
}
function image(row,large=false){
  const fallback=()=>large?icon('now'):el('span','','thumb');
  if(!row?.art)return fallback();
  const img=el('img','','thumb');img.alt='';img.dataset.key=row.art;img.dataset.large=large?'1':'0';
  img.onerror=()=>img.replaceWith(fallback());
  observer.observe(img);return img;
}
new MutationObserver(changes=>{
  for(const mutation of changes)for(const node of mutation.removedNodes){
    if(node.nodeType!==1)continue;
    for(const img of node.matches('img')?[node]:node.querySelectorAll('img')){
      observer.unobserve(img);visibleCovers.delete(img);
    }
  }
}).observe($('app'),{childList:true,subtree:true});
function clock(ms){const n=Math.floor(Math.max(ms,0)/1000);return Math.floor(n/60)+':'+String(n%60).padStart(2,'0');}
function updateTime(){
  if(!state)return;
  const slider=$('seek');slider.disabled=!state.duration||state.seekable===false;
  if(!seekActive){slider.max=state.duration||1;slider.value=state.position;}
  $('elapsed').textContent=clock(seekActive?slider.value:state.position);
  $('duration').textContent=state.duration?clock(state.duration):'–';
  $('playState').textContent=state.problem||state.notice||(state.buffering?'Buffering…':state.running?'Playing on '+state.tv:state.current?'Paused':'');
}
let seekSong;
$('seek').oninput=()=>{if(!seekActive)seekSong=state.current;seekActive=true;updateTime();};
$('seek').onchange=()=>{seekActive=false;perform(()=>control('seek',{ms:+$('seek').value,current:seekSong}));};
$('seek').onpointercancel=()=>{seekActive=false;};
function playButton(){
  if(state.problem)return btn('Retry playback',()=>control('retry'),'round','play');
  const a=state.playing?'pause':'play';
  return disabled(btn(state.playing?'Pause':'Play',()=>control(a),'round',a),!queue.length);
}
function render(){
  if(!state)return;
  const song=queue[0];
  if($('cover').dataset.id!==(song?.id||'-')){
    $('cover').dataset.id=song?.id||'-';$('cover').replaceChildren(image(song,true));
  }
  $('title').textContent=song?.title||'Your queue is empty';
  $('artist').textContent=song?details(song):'Search for music to start listening';
  const repeat=pressed(btn(['Repeat off','Repeat one','Repeat all'][state.repeat],()=>control('repeat',{value:(state.repeat+1)%3}),'','repeat'),state.repeat>0);
  if(state.repeat===1)repeat.append('1');
  const next=()=>disabled(btn('Next',()=>control('next'),'quiet','next'),!state.next);
  $('transport').replaceChildren(pressed(btn('Shuffle',()=>control('shuffle',{value:!state.shuffle}),'','shuffle'),state.shuffle),
    disabled(btn('Previous',()=>control('previous'),'','previous'),!state.previous),playButton(),next(),repeat);
  $('aux').replaceChildren(song?btn('Restart',()=>control('restart')):btn('Find music',()=>go('search'),'primary'),
    btn('Queue · '+queue.length,()=>go('queue')));
  if(song&&typeof state.video==='boolean'){
    const mode=btn(state.video?'Use audio':'Use video',()=>control('video',{value:!state.video}));
    mode.title='Switch playback mode for this recording on the TV';
    $('aux').append(mode);
  }
  if(state.problem)$('aux').append(btn('Retry',()=>control('retry')));
  if(state.rights&8)$('aux').append(btn('Playback logs',showPlaybackLogs));
  $('mini').hidden=tab==='now'||!song;
  if(song)$('mini').replaceChildren(btn(song.title,()=>go('now'),'info'),playButton(),next());
  if(tab==='queue')showQueue();
  updateTime();
}

// Fetch only on demand. Never include the log in the polling state or browser storage.
async function showPlaybackLogs(){
  const access=state.rightsVersion;
  const log=el('pre','Reading from TV…');
  log.id='playbackLog';log.tabIndex=0;
  sheet('Playback logs',log,btn('Refresh',showPlaybackLogs));
  let text;
  try{
    const result=await api({op:'playbackLogs'},5000);
    text=result.log||'No events yet. Try playing a song on the TV, then refresh.';
  }catch(e){text=e.message;}
  if(!connected||state?.rightsVersion!==access||!$('sheet').open||!log.isConnected)return;
  log.textContent=text;
  log.scrollTop=log.scrollHeight;
}

function details(row){
  const type={SONG:'Song',MUSIC_VIDEO:'Music video',VIDEO:'Video',UPLOAD:'Upload'}[row.type]||(row.video?'Video':'');
  return [row.artist,type,row.duration>0?clock(row.duration*1000):'',row.album].filter(Boolean).join(' · ');
}
function track(row,open,...actions){
  const line=el('div','','track'),body=btn('',open,'info'),label=el('span','','grow');
  label.append(el('strong',row.title),el('small',details(row)));
  body.append(image(row),label);line.append(body);
  if(actions.length){
    const controls=el('div','','actions');controls.append(...actions);line.append(controls);
  }
  return line;
}
function count(n){return n+' song'+(n===1?'':'s');}
function preview(rows){
  const list=el('ol','','preview');
  for(const row of rows)list.append(el('li',[row.title,row.artist].filter(Boolean).join(' · ')));
  return list;
}
function selectButton(row){
  const b=btn('Select '+row.title,()=>{
    const index=selected.indexOf(row);
    if(index>=0)selected.splice(index,1);
    else if(selected.length===200)throw Error('Select up to 200 songs.');
    else selected.push(row);
    showSelection();
  },'pick','select');
  b.song=row;return b;
}
function showSelection(){
  document.querySelectorAll('.pick').forEach(b=>{
    const i=selected.indexOf(b.song);
    pressed(b,i!==-1);b.classList.toggle('marked',i!==-1);
    b.replaceChildren(i===-1?icon('select'):String(i+1));
  });
  $('selection').hidden=!selected.length;
  $('selection').replaceChildren(btn('Clear',()=>{selected=[];showSelection();},'quiet'),
    btn('Review '+count(selected.length),()=>songActions(selected.slice(),true),'primary'));
}
function snapshot(){return {current:state.current,version:state.version};}
function songActions(rows,review=false,extra=[]){
  const version=snapshot(),ids=rows.map(t=>t.id),over=rows.length>state.slots;
  const actions=[...extra];
  async function apply(action){
    await control(action,{ids,...version});
    if(review){selected=[];showSelection();}
    toast(action==='append'?'Added to queue':action==='playNext'?'Playing next':'Playing on TV');
  }
  if(review)actions.push(preview(rows));
  if(over)actions.push(el('p',rows.length+' selected, '+state.slots+' spaces left. Select fewer or replace the queue.'));
  if(rows.length===1)actions.push(disabled(btn('Play now',()=>apply('playNow')),over));
  actions.push(disabled(btn('Play next',()=>apply('playNext')),over),
    disabled(btn('Add to queue',()=>apply('append')),over),
    btn('Save or add to playlist',()=>saveDestination(rows)),
    btn('Replace queue and play',()=>{
      if(version.version!==state.version)throw Error('Queue changed. Review the new order first.');
      sheet('Replace the queue?',el('p','Replace all '+count(200-state.slots)+' including history with '+count(rows.length)+' and start playback.'),
        preview(rows),btn('Replace and play',()=>apply('replace'),'danger'));
    },'danger'));
  sheet(rows.length===1?rows[0].title:count(rows.length),...actions);
}
function showQueue(){
  const rows=queue,version=snapshot(),undo=state.undo,upcoming=rows.length-1;
  $('pinned').replaceChildren();$('tools').replaceChildren();$('upcoming').replaceChildren();
  if(!rows.length){
    $('pinned').append(el('p','Your queue is empty.'),btn('Find music',()=>go('search'),'primary'));return;
  }
  $('pinned').append(track({...rows[0],artist:'Now playing · '+rows[0].artist},()=>go('now'),playButton()));
  const reverse=btn('Reverse upcoming songs',()=>control('reverse',version),'','reverse');
  $('tools').append(btn('Save queue',()=>saveDestination(rows)),disabled(reverse,upcoming<2),disabled(btn('Clear upcoming',()=>{
    sheet('Clear '+count(upcoming)+'?',el('p','The current song will keep its place.'),
      btn('Clear upcoming',()=>control('clear',version),'danger'));
  }),!upcoming));
  if(undo)$('tools').append(btn('Undo · '+count(state.undoCount),()=>control('undo',{undo,...version}),'primary'));
  $('upcoming').append(el('h2',upcoming?'Up next · '+upcoming+(state.shuffle?' · Shuffled':''):'No upcoming songs'));
  for(let i=1;i<rows.length;i++){
    const row=rows[i],entry=row.entry;
    const call=(action,extra={})=>control(action,{...version,entry,...extra});
    const move=to=>call('move',{before:rows[to>i?to+1:to]?.entry||''});
    const menu=()=>sheet(row.title,el('p',row.artist),btn('Play this entry',()=>call('jump')),
      disabled(btn('Move up',()=>move(i-1)),i===1),disabled(btn('Move down',()=>move(i+1)),i===upcoming),
      btn('Save or add to playlist',()=>saveDestination([row])),btn('Remove',()=>call('remove'),'danger'));
    const handle=btn('Move '+row.title,menu,'handle','move');
    const line=track(row,menu,handle,btn('Options for '+row.title,menu,'','more'));
    line.dataset.index=i;
    let target;
    handle.onpointerdown=e=>{
      handle.setPointerCapture(e.pointerId);line.classList.add('dragging');
    };
    handle.onpointermove=e=>{
      if(!handle.hasPointerCapture(e.pointerId))return;
      target?.classList.remove('target');
      target=document.elementFromPoint(e.clientX,e.clientY)?.closest('[data-index]');
      target?.classList.add('target');
    };
    handle.onlostpointercapture=()=>{line.classList.remove('dragging');target?.classList.remove('target');target=null;};
    handle.onpointerup=()=>{
      const to=Number(target?.dataset.index);
      if(to&&to!==i){
        handle.onclick=null;perform(()=>move(to)).finally(()=>{handle.onclick=menu;});
      }
    };
    $('upcoming').append(line);
  }
}

let kind='SONG',searching=false;
function filters(){
  $('filters').replaceChildren();
  for(const [key,label] of Object.entries({SONG:'Songs',VIDEO:'Videos',ARTIST:'Artists',ALBUM:'Albums',PLAYLIST:'Playlists'})){
    $('filters').append(pressed(btn(label,()=>{
      if(searching)return;
      kind=key;filters();
      if($('query').value.trim())$('find').requestSubmit();
    }),kind===key));
  }
}
$('find').onsubmit=e=>{
  e.preventDefault();
  const q=$('query').value.trim();
  if(!q||searching)return;
  $('query').blur();
  const link=/^https?:\/\//i.test(q)||(kind==='PLAYLIST'&&/^(PL|OLAK5uy_|RD)[\w-]{8,}$/.test(q));
  browse(link?{op:'link',q}:{op:'search',q,kind});
};
async function browse(request,previous=null,existing=null){
  const id=++discovery,box=$('results');
  searchPreview=null;searching=true;box.replaceChildren(el('p','Looking for music…'));
  try{
    const result=await api(existing?{op:'more'}:request);
    if(id!==discovery)return;
    const page=existing||{tracks:[],unavailable:0};
    page.title=result.title||page.title;page.more=result.more;page.partial=page.partial||result.partial;
    page.cards=result.cards||page.cards||[];
    page.tracks.push(...(result.tracks||[]));page.unavailable+=result.unavailable||0;
    if(request.op==='search'&&page.tracks.length){
      searchPreview={query:request.q,first:page.tracks[0].id};
    }
    function display(){
      box.replaceChildren();
      if(previous)box.append(btn('‹ Back to results',previous,'quiet'));
      if(page.title)box.append(el('h2',page.title));
      if(page.partial||page.unavailable)box.append(el('p',(page.unavailable?page.unavailable+' unavailable. ':'')+
        'Incomplete results. Select individual songs or retry.'),btn('Retry',()=>browse(request,previous)));
      if(!page.tracks.length&&!page.cards.length&&!page.more)box.append(el('p','No matches. Try another search.'));
      if(page.tracks.length&&request.op!=='search'){
        box.append(el('p',count(page.tracks.length)+(page.more?' loaded · More available':''),'fine'));
        if(!page.partial&&!page.unavailable&&!page.more){
          if(page.tracks.length<=200)box.append(btn('Use all '+count(page.tracks.length),()=>songActions(page.tracks.slice(),true)));
          else box.append(el('p','Select a subset of up to 200 songs.'));
        }
      }
      if(page.more)box.append(btn(request.kind==='VIDEO'?'Load more videos':'Load more songs',()=>browse(request,previous,page),'wide'));
      for(const row of page.tracks)box.append(track(row,()=>{
        songActions([row]);
        // Opening the action sheet is deliberate. Scrolling through a list never requests media.
        if(searchPreview)focusTimer=setTimeout(()=>{if($('sheet').open)focusedId=row.id;},400);
      },selectButton(row)));
      if(page.more&&page.tracks.length>5)box.append(btn('Show more',()=>browse(request,previous,page),'wide'));
      if(page.cards.length&&page.tracks.length)box.append(el('h2','Releases'));
      for(const card of page.cards)box.append(track(card,()=>{
        window.scrollTo(0,0);browse({op:'collection',id:card.id},()=>browse(request,previous));
      }));
      showSelection();
    }
    display();
  }catch(e){
    if(id===discovery)box.replaceChildren(el('p',e.message),btn('Retry',()=>browse(request,previous,existing)));
  }finally{if(id===discovery)searching=false;}
}

const local='local',cloud='account',sources={local:'On this TV',account:'YouTube Music'};
let source=local;
function permitted(where,edit=false){
  return !!(state.rights&(where===local?1:edit?4:2));
}
function destination(where){
  return where===local?'On this TV':'YouTube Music · '+state.account;
}
function listTabs(){
  $('sources').replaceChildren(...Object.keys(sources).map(where=>
    pressed(btn(sources[where],()=>{source=where;showLibrary();}),where===source)));
}
function lists(where){return api({op:where===local?'lists':'accountLists'});}
function openList(where,id){return api({op:where===local?'openList':'accountOpen',id});}
function editable(where,list){return permitted(where,true)&&(where===local||list.owner);}
function listLabel(where,item){
  return {title:item.title,artist:count(item.count)+' · '+(editable(where,item)?'Editable':'Read only')};
}
async function showLibrary(id){
  if(id||source!==local||!permitted(local))spotifyPending=null;
  cancelSongLookup();
  const view=++libraryView,where=source,box=$('library');
  listTabs();box.replaceChildren();
  if(!permitted(where)){
    box.append(el('p',where===local?'Choose Access on the TV and enable Manage TV playlists for this phone.':
      'To view account playlists, use trusted HTTPS, link YouTube Music on the TV and grant this phone access. Never enter Google credentials here.'));
    return;
  }
  box.append(el('p','Opening playlists…'));
  try{
    const data=await (id?openList(where,id):lists(where));
    if(view!==libraryView)return;
    if(id){displayList(where,data);return;}
    box.replaceChildren(el('p',where===local?'Shared with phones granted TV playlist access.':destination(where),'fine'));
    if(where===local)box.append(btn('Connect Spotify',connectSpotify,'wide primary'),
      btn('Import Spotify file',chooseSpotifyFiles,'wide quiet'));
    if(data.partial)box.append(el('p','Showing the first 200 playlists.'));
    if(!data.lists.length)box.append(el('p','Save a queue or select songs in Search to create a playlist.'));
    for(const item of data.lists)box.append(track(listLabel(where,item),()=>showLibrary(item.id)));
    box.append(btn('Refresh',()=>showLibrary(),'wide quiet'));
  }catch(e){
    if(view===libraryView)box.replaceChildren(el('p',e.message),btn('Retry',()=>showLibrary(id)),btn('All playlists',()=>showLibrary()));
  }
}
function displayList(where,list){
  const box=$('library'),rows=list.tracks,edit=editable(where,list);
  const actions=el('div','','aux');
  box.replaceChildren(btn('‹ All playlists',()=>showLibrary(),'quiet'),el('h2',list.title),
    el('p',destination(where)+' · '+count(list.count)+(edit?' · Editable':' · Read only'),'fine'));
  if(list.notice)box.append(el('p',list.notice));
  if(list.missing?.length)box.append(btn('Retry '+count(list.missing.length),()=>
    changeList(where,list,'add',{ids:list.missing}),'primary'));
  if(list.partial)box.append(el('p',list.unavailable+' unavailable. Showing '+count(rows.length)+'. Select individual songs or refresh.'));
  else if(rows.length){
    actions.append(btn('Use '+count(rows.length),()=>songActions(rows.slice(),true)));
    if(where===local&&permitted(cloud,true))actions.append(btn('Save a copy to YouTube Music',()=>nameList(cloud,rows,null,list.title)));
  }
  if(edit)actions.append(btn('Rename',()=>nameList(where,rows,list,list.title)));
  actions.append(btn('Refresh',()=>showLibrary(list.id)));
  box.append(actions);
  rows.forEach((row,i)=>{
    const change=(action,to)=>changeList(where,list,action,{from:i,to});
    const menu=()=>songActions([row],false,edit?[
      disabled(btn('Move up',()=>change('move',i-1)),!i),
      disabled(btn('Move down',()=>change('move',i+1)),i===rows.length-1),
      btn('Remove from playlist',()=>change('remove'),'danger')]:[]);
    box.append(track(row,menu,selectButton(row)));
  });
  if(where===local)box.append(btn('Delete TV playlist',()=>sheet('Delete “'+list.title+'”?',
    el('p','This removes the shared TV copy. Playback and other copies stay unchanged.'),
    btn('Delete',()=>changeList(where,list,'delete'),'danger')),'wide danger'));
  showSelection();
}
function saveDestination(rows){
  const options=[];
  for(const where of [local,cloud])if(permitted(where,true)){
    options.push(btn('Create · '+sources[where],()=>nameList(where,rows)),
      btn('Add to existing · '+sources[where],()=>chooseList(where,rows)));
  }
  sheet('Save '+count(rows.length),preview(rows),...options,
    el('p',options.length?'TV playlists are shared with other authorized phones. New YouTube Music playlists are private.':
      'Choose Access on the TV and grant playlist permissions to this phone.','fine'));
}
async function chooseList(where,rows){
  const view=++libraryView;
  sheet(destination(where),el('p','Opening playlists…'));
  let data;
  try{data=await lists(where);}catch(e){
    if(view===libraryView&&$('sheet').open)sheet('Could not open playlists',el('p',e.message),btn('Retry',()=>chooseList(where,rows)));
    return;
  }
  if(view!==libraryView||!$('sheet').open)return;
  const options=data.lists.filter(l=>editable(where,l)).map(l=>btn(l.title+' · '+count(l.count),async()=>{
    const list=await openList(where,l.id);
    if(view!==libraryView)return;
    if(!editable(where,list))throw Error('Playlist is incomplete or read only.');
    sheet('Add to “'+list.title+'”?',el('p',destination(where)+' · '+count(list.count)+' already saved'),
      preview(rows),btn('Add '+count(rows.length),()=>changeList(where,list,'add',{ids:rows.map(r=>r.id)}),'primary'));
  }));
  sheet(destination(where),...(options.length?options:[el('p','No editable playlists.')]),
    btn('Create playlist',()=>nameList(where,rows)));
}
function nameList(where,rows,list=null,title=''){
  const name=el('input');name.maxLength=100;name.placeholder='Playlist name';name.value=title;
  name.setAttribute('aria-label','Playlist name');
  const action=list?'Rename':'Create';
  const save=btn(action,()=>changeList(where,list,list?'rename':'create',
    {title:name.value.trim(),ids:rows.map(r=>r.id)}),'primary');
  name.oninput=()=>{save.disabled=!name.value.trim();};name.oninput();
  sheet(action+' playlist',el('p',destination(where)+(!list&&where===cloud?' · Private':'')),name,preview(rows),save);
  name.focus();
}
async function changeList(where,list,action,change={}){
  const access=state.rightsVersion;
  const data={id:list?.id,version:list?.version,...change};
  let result;
  try{
    if(where===cloud)result=await write({op:'accountWrite',action,...data});
    else if(action==='delete')await write({op:'deleteList',...data});
    else{
      const ids=(list?.tracks||[]).map(t=>t.id);
      if(action==='create'||action==='add')ids.push(...change.ids);
      if(action==='move')ids.splice(change.to,0,ids.splice(change.from,1)[0]);
      if(action==='remove')ids.splice(change.from,1);
      result=await write({op:'saveList',...data,title:change.title||list.title,ids});
    }
  }catch(e){
    if(connected&&tab==='lists'&&list&&source===where)showLibrary(list.id);
    throw e;
  }
  if(!connected||access!==state.rightsVersion)return;
  source=where;
  if(action==='delete'){toast('Deleted the TV copy.');showLibrary();return;}
  selected=[];showSelection();
  go('lists',false);libraryView++;listTabs();displayList(where,result);
  if(!result.notice)toast('Saved · '+destination(where));
}
filters();
if(session)poll();
