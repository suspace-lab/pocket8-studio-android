'use strict';
const assert = require('node:assert/strict');
const SfxEditor = require('../app/src/main/assets/editor/sfx-editor-core.js');

assert.equal(SfxEditor.pitchName(0), 'C0');
assert.equal(SfxEditor.pitchName(25), 'C♯2');
assert.equal(SfxEditor.pitchName(63), 'D♯5');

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
assert.deepEqual(SfxEditor.patchNote({pitch:24,waveform:3,volume:7,effect:2},'erase',0,{}),{pitch:24,waveform:3,volume:0,effect:2});

console.log('sfx-editor-core: pitch names, stroke interpolation and independent note channels passed');
