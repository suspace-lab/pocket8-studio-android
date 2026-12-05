'use strict';
const assert = require('node:assert/strict');
const SfxEditor = require('../app/src/main/assets/editor/sfx-editor-core.js');

assert.equal(SfxEditor.pitchName(0), 'C0');
assert.equal(SfxEditor.pitchName(25), 'C♯2');
assert.equal(SfxEditor.pitchName(63), 'D♯5');
assert.equal(SfxEditor.pitchName(95), 'B7');

assert.deepEqual(
  SfxEditor.interpolatePoints({x:2,pitch:12},{x:5,pitch:18},'pitch',0,63),
  [{x:2,pitch:12},{x:3,pitch:14},{x:4,pitch:16},{x:5,pitch:18}],
);
assert.deepEqual(
  SfxEditor.interpolatePoints({x:4,volume:7},{x:2,volume:1},'volume',0,7),
  [{x:4,volume:7},{x:3,volume:4},{x:2,volume:1}],
);

const source = {pitch:12,waveform:2,volume:0,effect:1};
assert.deepEqual(SfxEditor.patchNote(source,'pitch',24,{waveform:3,effect:2,volume:7}),{pitch:24,waveform:3,volume:7,effect:2});
assert.deepEqual(SfxEditor.patchNote({pitch:24,waveform:3,volume:7,effect:2},'volume',4,{}),{pitch:24,waveform:3,volume:4,effect:2});
assert.deepEqual(SfxEditor.patchNote({pitch:24,waveform:0,volume:0,effect:0},'volume',4,{waveform:3,effect:2}),{pitch:24,waveform:3,volume:4,effect:2});
assert.deepEqual(SfxEditor.patchNote({pitch:24,waveform:3,volume:7,effect:2},'erase',0,{}),{pitch:24,waveform:3,volume:0,effect:2});
assert.deepEqual(SfxEditor.playbackRange(4,12),{mode:'loop',start:4,end:12,count:9});
assert.deepEqual(SfxEditor.playbackRange(9,0),{mode:'length',start:0,end:8,count:9});
assert.equal(SfxEditor.playbackRange(0,0),null);
assert.deepEqual(
  SfxEditor.pitchWindow([
    {pitch:48,volume:7},
    {pitch:60,volume:7},
    {pitch:0,volume:0},
  ],2),
  {min:45,max:63},
);
assert.deepEqual(
  SfxEditor.pitchWindow([{pitch:84,volume:0}],0),
  {min:0,max:95},
);
assert.deepEqual(
  SfxEditor.interpolatePoints({x:28,pitch:72},{x:29,pitch:95},'pitch',0,95,29),
  [{x:28,pitch:72},{x:29,pitch:95}],
);
assert.deepEqual(
  SfxEditor.patchNote(
    {pitch:84,waveform:15,volume:15,effect:0,chord:3,finePitch:-4},
    'volume',
    12,
    {pitchMax:95,waveformMax:15,volumeMax:15},
  ),
  {pitch:84,waveform:15,volume:12,effect:0,chord:3,finePitch:-4},
);

console.log('sfx-editor-core: pitch names, stroke interpolation, note channels and playback ranges passed');
