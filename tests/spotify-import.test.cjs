'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {files,batch,exact}=require('../app/src/main/assets/remote/spotify-import.js');

const liked={tracks:[{track:'One',artist:'Artist',album:'Album',uri:'spotify:track:test'}],email:'private'};
const row={track:{trackName:'Two',artistName:'Artist',albumName:'Release',trackUri:'spotify:track:test2'}};
const lists={playlists:[{name:'My list',items:[row,{episode:{}},row,null,{track:{trackName:'No artist'}},
  {localTrack:{}},{track:{...row.track,trackUri:'spotify:local:file'}}]}]};
const file=data=>new Blob(['\uFEFF'+JSON.stringify(data)]);

test('accepts combined and separate exports, preserves duplicate entries and discards private fields',async()=>{
  const combined=await files([file({...liked,...lists})]);
  assert.deepEqual(combined,await files([file(liked),file(lists)]));
  assert.deepEqual(combined[0],{name:'Liked Songs',skipped:0,tracks:[{title:'One',artist:'Artist',album:'Album'}]});
  assert.deepEqual(combined[1],{name:'My list',skipped:5,tracks:Array(2).fill({title:'Two',artist:'Artist',album:'Release'})});
});

test('snapshot gaps block replacement for affected lists only',async()=>{
  const snapshot={tracks:[null,...liked.tracks],playlists:[
    {name:'Partial',items:[row,null,null,row]},{name:'Complete',items:[row]}
  ]};
  const results=await files([file(snapshot)]);
  assert.deepEqual(results.map(list=>[list.tracks.length,list.skipped]),[[1,1],[2,2],[1,0]]);
});

test('rejects malformed, unrelated and oversized downloads before querying anything',async()=>{
  await assert.rejects(files([new Blob(['not JSON'])]),/Unzip/);
  await assert.rejects(files([file({profile:'name'})]),/YourLibrary/);
  await assert.rejects(files([file({tracks:[null,{track:'Incomplete'}]})]),/No songs/);
  await assert.rejects(files([{size:17*1024*1024}]),/16 MB/);
  await assert.rejects(files(Array(33).fill(file(liked))),/32 JSON/);
});

test('splits large libraries without dropping a track or exceeding the TV name limit',()=>{
  const list={name:'🎶'.repeat(70),tracks:Array.from({length:403},(_,i)=>i)};
  const parts=[0,1,2].map(index=>batch(list,index));
  assert.deepEqual(parts.map(part=>part.tracks.length),[200,200,3]);
  assert.deepEqual(parts.flatMap(part=>part.tracks),list.tracks);
  assert.ok(parts.every((part,i)=>part.title.length<=100&&part.title.endsWith(' · Part '+(i+1))));
});

test('only selects the right title and artist, breaking ties by release',()=>{
  const song={title:'Été – Part One',artist:'The Band',album:'Studio'};
  const a={id:'a',title:'ÉTÉ part one',artist:'the band',album:'Live'};
  const b={...a,id:'b',album:'Studio'};
  assert.equal(exact(song,[a,b]),'b');
  assert.equal(exact(song,[a,{...b,album:'Other'}]),'');
  assert.equal(exact(song,[{...b,artist:'Different'}]),'');
  assert.equal(exact(song,[{...b,title:'Été Part One (Remix)'}]),'');
});
