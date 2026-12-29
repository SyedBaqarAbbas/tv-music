'use strict';

// This page runs on HTTPS, separate from the local TV remote. The remote receives
// a user-selected list only. OAuth credentials never cross into the remote.
const byId=id=>document.getElementById(id);
const say=message=>byId('status').textContent=message;
const client=document.querySelector('meta[name="spotify-client-id"]').content;
const redirect=location.origin+location.pathname;
const nativeRedirect='dev.ytmusictv.spotify://auth/callback';
const scopes=['user-library-read','playlist-read-private'];
const encode=bytes=>btoa(String.fromCharCode(...bytes)).replaceAll('+','-').replaceAll('/','_').replace(/=+$/,'');
const random=()=>encode(crypto.getRandomValues(new Uint8Array(32)));
const requests=new AbortController();
let authorization,access='',remote,requestId;
const timeout=setTimeout(()=>end('Connection expired. Start again from the remote.'),15*60*1000);

function end(message){
  clearTimeout(timeout);
  requests.abort();
  authorization?.close();
  access='';
  byId('playlist').replaceChildren();
  for(const id of ['intro','library','privacy','leave'])byId(id).hidden=true;
  byId('title').textContent='Spotify';
  say(message);
}
addEventListener('pagehide',()=>end('Return to your remote to reconnect.'));

// A separate login tab can return even if Spotify drops window.opener.
// Only the tab holding the random state and PKCE verifier can use the code.
function callback(params){
  const state=params.get('state');
  if(!/^[\w-]{43}$/.test(state)||params.getAll('state').length!==1){
    end('Invalid sign-in. Start again from the remote.');return;
  }
  const channel=new BroadcastChannel('tv-music-'+state);
  const code=!params.has('error')&&params.getAll('code').length===1?params.get('code'):'';
  channel.postMessage({state,code,android:params.get('android')==='1'});
  channel.close();
  end('Return to the Spotify connection tab to continue.');
  window.close();
}

async function prepare(){
  const state=random(),verifier=random();
  const hash=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(verifier));
  return {state,verifier,challenge:encode(new Uint8Array(hash))};
}

function urlFor({state,challenge}){
  return 'https://accounts.spotify.com/authorize?'+new URLSearchParams({
    client_id:client,redirect_uri:redirect,response_type:'code',scope:scopes.join(' '),
    state,code_challenge_method:'S256',code_challenge:challenge
  });
}

// Prepare a real link before the tap so Android can dispatch the user gesture.
// A missing companion falls back to the same browser flow in a new tab.
async function androidLink(){
  const link=byId('android');
  link.hidden=true;
  const attempt=await prepare();
  if(requests.signal.aborted)return;
  const params=new URLSearchParams({state:attempt.state,challenge:attempt.challenge});
  link.href='intent://signin/start?'+params+'#Intent;scheme=dev.ytmusictv.spotify;package=dev.ytmusictv.spotify;S.browser_fallback_url='+
    encodeURIComponent(urlFor(attempt))+';end';
  link.onclick=()=>{
    listen(attempt,true);
    setTimeout(()=>androidLink().catch(()=>{}),0);
  };
  link.hidden=byId('androidHint').hidden=false;
  byId('login').textContent='Use browser instead';
}

async function login(){
  const tab=window.open('about:blank','_blank');
  if(!tab){say('Allow pop-ups for this page, then try again.');return;}
  tab.opener=null;
  const attempt=await prepare();
  if(requests.signal.aborted){tab.close();return;}
  listen(attempt,false);
  tab.location.replace(urlFor(attempt));
}

function listen({state,verifier},native){
  byId('login').textContent=native?'Use browser instead':'Restart sign-in';
  say(native?'Return here after signing in. If the app does not open, use the browser.':
    'Finish signing in with Spotify in the new tab.');
  authorization?.close();
  const channel=authorization=new BroadcastChannel('tv-music-'+state);
  channel.onmessage=async({data})=>{
    if(channel!==authorization||data?.state!==state||data.android&&!native)return;
    channel.close();
    authorization=null;
    if(!data.code){say('Sign-in cancelled. You can try again.');return;}
    byId('intro').hidden=true;
    say('Loading your library…');
    try{
      const grant=await request('https://accounts.spotify.com/api/token',{
        method:'POST',body:new URLSearchParams({grant_type:'authorization_code',code:data.code,
          client_id:client,redirect_uri:data.android?nativeRedirect:redirect,code_verifier:verifier})
      });
      if(!grant.access_token||!scopes.every(s=>grant.scope?.split(' ').includes(s)))
        throw Error('Spotify did not grant both read permissions. Please reconnect.');
      access=grant.access_token;
      byId('leave').textContent='Disconnect';
      await library();
    }catch(error){
      if(requests.signal.aborted)return;
      access='';byId('intro').hidden=false;
      say(error.message);
    }
  };
}

async function request(url,options){
  const controller=new AbortController();
  const cancel=()=>controller.abort();
  const timer=setTimeout(cancel,20000);
  requests.signal.throwIfAborted();
  requests.signal.addEventListener('abort',cancel);
  try{
    const response=await fetch(url,{...options,cache:'no-store',credentials:'omit',
      redirect:'error',signal:controller.signal});
    if(response.status===429)throw Error('Spotify is busy. Wait a few minutes before trying again.');
    if(response.status===403)throw Error('Spotify denied access. Ask the app owner to check your invite.');
    if(response.status===401)throw Error('Sign-in expired. Disconnect and reconnect to Spotify.');
    if(!response.ok)throw Error('Spotify could not complete the request. Try again.');
    return await response.json();
  }catch(error){
    if(error.name==='Error')throw error;
    throw Error('Could not reach Spotify. Check your connection and try again.');
  }finally{
    clearTimeout(timer);
    requests.signal.removeEventListener('abort',cancel);
  }
}

const get=path=>request('https://api.spotify.com/v1'+path,{headers:{Authorization:'Bearer '+access}});
async function pages(path,visit){
  // Build each request on the same API host. Never forward credentials to next.
  let offset=0,total;
  do{
    const page=await get(path+'?limit=50&offset='+offset);
    total??=page.total;
    if(!Number.isSafeInteger(total)||total!==page.total||page.offset!==offset||!Array.isArray(page.items)
        ||offset+page.items.length>total||(!page.items.length&&offset<total))
      throw Error('This list changed. Try again.');
    if(total>100000)throw Error('This list is too large. Choose a smaller playlist.');
    for(const row of page.items)visit(row);
    offset+=page.items.length;
    if(offset<total&&!page.next)throw Error('Incomplete list. Please try again.');
  }while(offset<total);
}

async function library(){
  const select=byId('playlist');
  select.replaceChildren(new Option('Liked Songs',''));
  let warning='';
  try{
    const owner=(await get('/me')).id;
    if(!owner)throw Error('Could not check playlist ownership.');
    await pages('/me/playlists',row=>{
      if(row?.owner?.id===owner&&row.name&&/^[A-Za-z0-9]+$/.test(row.id))
        select.add(new Option(row.name,row.id));
    });
  }catch(error){
    if(requests.signal.aborted)return;
    warning='Could not load all playlists. '+error.message;
  }
  if(requests.signal.aborted)return;
  say(warning);
  byId('title').textContent='Choose a list';
  byId('destination').textContent='Share this list’s name, titles, artists and albums with your remote at '+remote+'. You can review the songs there before matching.';
  byId('library').hidden=false;
}

async function transfer(){
  const select=byId('playlist'),id=select.value;
  const name=select.selectedOptions[0].textContent;
  select.disabled=byId('send').disabled=true;
  say('Reading songs…');
  try{
    const tracks=[];
    await pages(id?'/playlists/'+id+'/items':'/me/tracks',row=>{
      const song=row?.item===undefined?row?.track:row.item;
      // Null marks every unsupported entry, preventing accidental partial replacements.
      tracks.push(song?.type==='track'&&!song.is_local&&!row.is_local?
        {track:song.name,artist:song.artists?.[0]?.name,album:song.album?.name}:null);
    });
    if(!tracks.some(track=>track?.track&&track.artist))throw Error('No songs found. Choose another list.');
    if(!window.opener||window.opener.closed)throw Error('Remote closed. Reconnect from the remote.');
    window.opener.postMessage({type:'spotify-list',requestId,name,tracks},remote);
    end('Return to your remote to review the songs.');
    window.close();
  }catch(error){
    if(!requests.signal.aborted)say(error.message);
  }finally{select.disabled=byId('send').disabled=false;}
}

function start(){
  const query=new URLSearchParams(location.search),launch=new URLSearchParams(location.hash.slice(1));
  history.replaceState(null,'',location.pathname);
  if(window.top!==window||!window.isSecureContext||!window.BroadcastChannel){
    end('Open the remote in a current browser and try again.');return;
  }
  if(launch.get('android')==='1'){callback(launch);return;}
  if(query.has('state')||query.has('code')||query.has('error')){callback(query);return;}
  remote=launch.get('remote');requestId=launch.get('request');
  const target=new URL(remote);
  const home=/^(127\.0\.0\.1|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[01])\.\d+\.\d+)$/.test(target.hostname);
  if(!window.opener||target.origin!==remote||target.port!=='8787'||!(/^[a-f0-9]{32}$/.test(requestId))
      ||!(target.protocol==='https:'||target.protocol==='http:'&&home)){
    end('Open Connect Spotify from your TV remote.');return;
  }
  if(!/^[a-fA-F0-9]{32}$/.test(client)){
    end('The app owner needs to finish Spotify setup. Return to the remote.');return;
  }
  for(const id of ['intro','privacy','leave'])byId(id).hidden=false;
  say('');
  if(/Android/i.test(navigator.userAgent))androidLink().catch(()=>{});
  byId('login').onclick=()=>login().catch(()=>say('Could not start sign-in. Please try again.'));
  byId('leave').onclick=()=>{end('Disconnected. Return to the remote.');window.close();};
  byId('send').onclick=transfer;
}
try{start();}catch{end('Start from Connect Spotify on your remote.');}
