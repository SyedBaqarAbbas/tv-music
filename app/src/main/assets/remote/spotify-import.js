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

  return {LIMIT,files,batch,exact};
})();
if(typeof module!=='undefined')module.exports=SpotifyImport;
