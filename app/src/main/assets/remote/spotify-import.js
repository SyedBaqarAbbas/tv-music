'use strict';

// Read only the playable metadata fields in Spotify Account data. Never retain the full document.
const SpotifyImport=(()=>{
  const LIMIT=200;
  const clean=value=>typeof value==='string'?value.replace(/[\p{Cc}\p{Cf}]+/gu,' ').trim():'';
  const key=value=>clean(value).normalize('NFKC').toLowerCase().replace(/[\s\p{P}]+/gu,' ').trim();

  function read(document){
    const lists=[];
    function add(name,items,liked){
      if(!name||!Array.isArray(items))return;
      const tracks=[];
      for(const item of items){
        const row=liked?item:item?.track;
        const title=clean(liked?row?.track:row?.trackName);
        const artist=clean(liked?row?.artist:row?.artistName);
        const album=clean(liked?row?.album:row?.albumName);
        const uri=clean(liked?row?.uri:row?.trackUri);
        if(!title||!artist||title.length+artist.length+1>256||uri.startsWith('spotify:local:'))continue;
        tracks.push({title,artist,album});
      }
      lists.push({name,tracks,skipped:items.length-tracks.length});
    }
    add('Liked Songs',document?.tracks,true);
    if(Array.isArray(document?.playlists)){
      for(const item of document.playlists)add(clean(item?.name),item?.items,false);
    }
    return lists;
  }

  async function files(selection){
    if(selection.length>32||selection.reduce((size,file)=>size+file.size,0)>16*1024*1024)
      throw Error('Select up to 32 JSON files totalling 16 MB at a time.');
    const lists=[];
    for(const file of selection){
      let parsed;
      try{parsed=read(JSON.parse((await file.text()).replace(/^\uFEFF/,'')));}
      catch{throw Error('Could not read this file. Unzip your Spotify download and select the JSON files.');}
      if(!parsed.length)throw Error('Select YourLibrary.json or Playlist files from your Spotify Account data.');
      for(const list of parsed)lists.push(list);
    }
    if(!lists.some(list=>list.tracks.length))throw Error('No songs with both a title and artist were found.');
    return lists;
  }

  function batch(list,index){
    const start=index*LIMIT,tracks=list.tracks.slice(start,start+LIMIT);
    const suffix=list.tracks.length>LIMIT?' · Part '+(index+1):'';
    const title=list.name.slice(0,100-suffix.length).replace(/[\uD800-\uDBFF]$/,'').trim()+suffix;
    return {title,tracks};
  }

  function exact(song,options){
    const name=key(song.title),artist=key(song.artist),album=key(song.album);
    if(!name||!artist)return '';
    const same=options.filter(row=>key(row.title)===name&&key(row.artist)===artist);
    // Prefer the same release. Never select an ambiguous version silently.
    const release=album?same.filter(row=>key(row.album)===album):[];
    return release.length===1?release[0].id:same.length===1?same[0].id:'';
  }

  return {LIMIT,files,batch,exact,read};
})();
if(typeof module!=='undefined')module.exports=SpotifyImport;

const spotifyPage='https://syedbaqarabbas.github.io/tv-music/spotify.html';
let spotifyPending;
function connectSpotify(){
  const id=Array.from(crypto.getRandomValues(new Uint8Array(16)),n=>n.toString(16).padStart(2,'0')).join('');
  const params=new URLSearchParams({request:id,remote:location.origin});
  const popup=window.open(spotifyPage+'#'+params,'_blank');
  if(!popup)throw Error('Allow pop-ups for this remote, then tap Connect Spotify again.');
  spotifyPending={popup,id,key:session,until:Date.now()+15*60*1000};
}
if(typeof window!=='undefined')window.addEventListener('message',event=>{
  const pending=spotifyPending,data=event.data;
  if(!pending||event.origin!==new URL(spotifyPage).origin||event.source!==pending.popup||
     data?.type!=='spotify-list'||data.requestId!==pending.id)return;
  spotifyPending=null;
  perform(async()=>{
    if(Date.now()>pending.until)throw Error('Spotify connection expired. Please reconnect.');
    if(!Array.isArray(data.tracks)||data.tracks.length>100000||typeof data.name!=='string')
      throw Error('Could not read this list.');
    const [list]=SpotifyImport.read({tracks:data.tracks});
    list.name=data.name.trim().slice(0,256)||list.name;
    if(!list.tracks.length)throw Error('No supported songs in this list.');
    await startSpotifyImport([list],pending.key,true);
  });
});

// Both the file picker and sign-in can suspend polling. Refresh TV permissions
// after returning to the tab before displaying any song or playlist data.
async function startSpotifyImport(library,key,direct=false){
  while(document.hidden)await new Promise(done=>document.addEventListener('visibilitychange',done,{once:true}));
  if(!key||session!==key||tab!=='lists'||source!==local)return;
  await poll();
  if(!connected||session!==key||tab!=='lists'||source!==local||!permitted(local))return;
  const view=++libraryView,targets=await lists(local);
  if(view===libraryView&&connected&&tab==='lists')openSpotifyImport(library,targets.lists,direct);
}
function chooseSpotifyFiles(){
  const picker=$('spotifyFiles'),key=session;
  picker.onchange=()=>perform(async()=>{
    const selection=Array.from(picker.files);
    picker.value='';
    if(selection.length)await startSpotifyImport(await SpotifyImport.files(selection),key);
  });
  sheet('Import from Spotify',
    el('p','Choose a Spotify snapshot or unzip your Account data and select YourLibrary.json for Liked Songs or Playlist files for your own playlists.'),
    el('p','Your files stay in this browser. You can review a list before searching for songs.','fine'),
    btn('Choose JSON files',()=>picker.click(),'primary'));
}

function openSpotifyImport(library,targets,direct){
  $('toast').hidden=true;
  const root=el('div');
  root.id='spotifyImport';
  $('library').replaceChildren(root);
  const back=btn('‹ All playlists',()=>showLibrary(),'quiet');
  const options=(items,label)=>{
    const select=el('select');
    select.setAttribute('aria-label',label);
    items.forEach((text,index)=>select.add(new Option(text,String(index))));
    return select;
  };
  const list=options(library.map(item=>item.name+' · '+count(item.tracks.length)),'Spotify playlist');
  list.selectedIndex=library.findIndex(item=>item.tracks.length);
  list.onchange=()=>choose();
  function page(...children){
    cancelSongLookup();
    root.replaceChildren(back,el('h2','Import from Spotify'),...children);
    window.scrollTo(0,0);
  }
  function choose(index=0){
    const item=library[list.selectedIndex],size=item.tracks.length;
    const total=Math.ceil(size/SpotifyImport.LIMIT);
    const ranges=Array.from({length:total},(_,i)=>'Part '+(i+1)+' · Songs '+(i*SpotifyImport.LIMIT+1)+'–'+Math.min(size,(i+1)*SpotifyImport.LIMIT));
    const part=options(ranges,'Songs to import');
    part.selectedIndex=index;
    part.onchange=()=>choose(part.selectedIndex);
    const batch=SpotifyImport.batch(item,index);
    if(direct)page(el('p',item.name+' · '+count(size)));
    else page(el('label','Spotify playlist'),list);
    if(total>1)root.append(el('label','Choose up to 200 songs for each TV playlist'),part);
    if(item.skipped)root.append(el('p','Skipped '+item.skipped+' unsupported or incomplete '+(item.skipped===1?'entry.':'entries.'),'fine'));
    if(!size){root.append(el('p','No songs with a title and artist in this playlist.'));return;}
    root.append(preview(batch.tracks),el('p','Matching sends the selected song titles and artists through your TV to YouTube Music. Keep this page open. You’ll review the results before saving.','fine'),
      btn('Match '+count(batch.tracks.length),()=>match(batch,index,total),'wide primary'));
  }

  async function match(batch,index,total){
    const progress=el('progress'),note=el('p');
    progress.max=batch.tracks.length;progress.value=0;
    note.setAttribute('role','status');
    page(el('p',batch.title),progress,note,btn('Cancel',()=>choose(index),'wide'));
    const cache=new Map(),rows=[];
    for(const song of batch.tracks){
      const query=song.title+' '+song.artist;
      note.textContent='Matching '+(rows.length+1)+' of '+batch.tracks.length+' · '+song.title;
      if(!cache.has(query)){
        // Serial requests, including on a fast cache hit. Navigation cancels any remaining work.
        if(rows.length)await new Promise(done=>setTimeout(done,350));
        if(!progress.isConnected||!connected||document.hidden)return;
        try{
          const result=await api({op:'matchSong',q:query});
          cache.set(query,result.tracks);
        }catch(e){
          if(progress.isConnected)page(el('p',e.message),el('p','Nothing was saved.'),
            btn('Try again',()=>match(batch,index,total)),btn('Back',()=>choose(index),'quiet'));
          return;
        }
        if(!progress.isConnected||!connected||document.hidden)return;
      }
      const hits=cache.get(query);
      rows.push({song,hits,id:SpotifyImport.exact(song,hits)});
      progress.value=rows.length;
    }
    review(batch,index,total,rows);
  }

  function review(batch,index,total,rows){
    const title=el('input'),summary=el('p'),details=el('div','','review');
    const skipped=library[list.selectedIndex].skipped;
    title.maxLength=100;title.value=batch.title;title.setAttribute('aria-label','New TV playlist name');
    const target=options(['Create a new TV playlist',...targets.map(t=>'Replace “'+t.title+'” · '+count(t.count))],'Save to');
    const confirm=btn('Review and save',prepare,'wide primary');
    function update(){
      const n=rows.filter(row=>row.id).length,partial=n<rows.length||skipped>0;
      if(partial)target.selectedIndex=0;
      target.disabled=partial;
      title.hidden=target.selectedIndex!==0;
      confirm.disabled=!n||(!title.hidden&&!title.value.trim());
      summary.textContent=n+' of '+count(rows.length)+' selected. '+
        (skipped?skipped+' unsupported '+(skipped===1?'entry':'entries')+' in this list. ':'')+(partial?
        'Check skipped songs. Partial matches can only create a new playlist.':'Check the recordings before saving.');
    }
    title.oninput=target.onchange=update;
    for(const [i,row] of rows.entries()){
      const label=(i+1)+'. '+row.song.title+' · '+row.song.artist;
      const heading=el('label',label);
      const select=options([row.hits.length?'Skip this song':'No matches',...row.hits.map(hit=>[hit.title,hit.artist,hit.album].filter(Boolean).join(' · '))],label);
      select.selectedIndex=row.hits.findIndex(hit=>hit.id===row.id)+1;
      select.disabled=!row.hits.length;
      heading.classList.toggle('missing',!row.id);
      select.onchange=()=>{
        row.id=row.hits[select.selectedIndex-1]?.id||'';
        heading.classList.toggle('missing',!row.id);update();
      };
      details.append(heading,select);
    }
    function prepare(){
      const ids=rows.filter(row=>row.id).map(row=>row.id);
      const previous=targets[target.selectedIndex-1];
      const name=previous?previous.title:title.value.trim();
      const action=previous?'Replace playlist':'Create playlist';
      const warning=previous?'This replaces all '+count(previous.count)+' on this TV. Other copies stay unchanged.':
        'This playlist will be visible on the TV and to phones with TV playlist access.';
      sheet(action+'?',el('p',name+' · '+count(ids.length)+' · '+(rows.length-ids.length)+' skipped in this batch'+
        (skipped?' · '+skipped+' unsupported in this list':'')),
        el('p',warning),btn(action,async()=>{
          if(!confirm.isConnected||confirm.disabled)return;
          confirm.disabled=true;
          try{
            const saved=await write({op:'saveList',id:previous?.id,version:previous?.version,title:name,ids});
            if(!confirm.isConnected)return;
            targets=targets.filter(t=>t.id!==saved.id);
            targets.push({id:saved.id,title:saved.title,count:saved.count,version:saved.version});
            page(el('p','Saved “'+saved.title+'” · '+count(saved.count)),
              btn('Open TV playlist',()=>displayList(local,saved),'wide'),
              direct&&index+1===total?btn('Connect Spotify',connectSpotify,'wide primary'):
              btn(index+1<total?'Next part':'Import another list',()=>choose(index+1<total?index+1:0),'wide primary'));
          }catch(e){
            if(confirm.isConnected){update();toast(e.message);}
          }
        },previous?'danger':'primary'));
    }
    update();
    page(el('p',batch.title),summary,details,target,title,confirm,btn('Back to import',()=>choose(index),'wide quiet'));
  }
  choose();
}
