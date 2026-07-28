'use strict';
const assert = require('node:assert/strict');
const MusicEditor = require('../app/src/main/assets/editor/music-editor-core.js');

const blank = {flags:0,channels:Array.from({length:4},()=>({enabled:false,sfx:0}))};
const patterns = Array.from({length:64},()=>MusicEditor.clonePattern(blank));
patterns[3] = {flags:1,channels:[{enabled:true,sfx:1},{enabled:false,sfx:0},{enabled:false,sfx:0},{enabled:false,sfx:0}]};
patterns[4] = {flags:0,channels:[{enabled:true,sfx:2},{enabled:false,sfx:0},{enabled:false,sfx:0},{enabled:false,sfx:0}]};
patterns[5] = {flags:2,channels:[{enabled:true,sfx:3},{enabled:false,sfx:0},{enabled:false,sfx:0},{enabled:false,sfx:0}]};
patterns[6] = {flags:4,channels:[{enabled:true,sfx:4},{enabled:false,sfx:0},{enabled:false,sfx:0},{enabled:false,sfx:0}]};
assert.equal(MusicEditor.nextPattern(3,index=>patterns[index]),4);
assert.equal(MusicEditor.nextPattern(5,index=>patterns[index]),3);
assert.equal(MusicEditor.nextPattern(6,index=>patterns[index]),null);
assert.deepEqual(MusicEditor.flowSettings(index=>patterns[index]),{loopStart:3,loopEnd:5,songEnd:6});
const changedFlow = MusicEditor.withFlowSettings(patterns,{loopStart:2,loopEnd:7,songEnd:9});
assert.equal(changedFlow[2].flags,1);
assert.equal(changedFlow[7].flags,2);
assert.equal(changedFlow[9].flags,4);
assert.equal(changedFlow[3].flags,0);
assert.equal(changedFlow[5].flags,0);
assert.equal(changedFlow[6].flags,0);

const sfx = {
  1:{speed:12,loopStart:4,loopEnd:8},
  2:{speed:6,loopStart:16,loopEnd:0},
};
assert.equal(MusicEditor.patternDuration({flags:0,channels:[{enabled:true,sfx:1},{enabled:true,sfx:2}]},id=>sfx[id]),.8);
assert.equal(MusicEditor.patternDuration({flags:0,channels:[{enabled:true,sfx:2},{enabled:true,sfx:1}]},id=>sfx[id]),.8);
assert.equal(MusicEditor.channelStep({speed:12,loopStart:4,loopEnd:8},1),5);
assert.equal(MusicEditor.channelStep({speed:12,loopStart:0,loopEnd:0},4),-1);
assert.equal(MusicEditor.isPatternEmpty(blank),true);
assert.equal(MusicEditor.isPatternEmpty(patterns[3]),false);

console.log('music-editor-core: flow, duration, loop step and empty-pattern rules passed');
