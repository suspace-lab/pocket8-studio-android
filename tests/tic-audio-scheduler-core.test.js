'use strict';
const assert = require('node:assert/strict');
const Scheduler = require('../app/src/main/assets/editor/tic-audio-scheduler-core.js');

const sequence = {
  tempo: 150,
  speed: 6,
  rows: 8,
  frames: Array.from({length: 16}, (_, id) => ({
    id,
    channels: [null, null, null, null],
  })),
};
const emptyRows = () => Array.from({length: 64}, () => ({
  note: null,
  sfx: 0,
  command: 'none',
  param1: 0,
  param2: 0,
}));
const pattern = {id: 4, rows: emptyRows()};
pattern.rows[0] = {note: 48, sfx: 3, command: 'delay', param1: 8, param2: 0};
pattern.rows[1] = {note: 'off', sfx: 3, command: 'none', param1: 0, param2: 0};

assert.ok(Math.abs(Scheduler.rowDuration(sequence)-0.4)<1e-9);
const plan = Scheduler.patternEvents(pattern, sequence);
assert.ok(Math.abs(plan.events[0].time-0.2)<1e-9, 'delay is expressed inside the row');
assert.ok(Math.abs(plan.events[1].time-0.4)<1e-9);
assert.ok(Math.abs(plan.duration-3.2)<1e-9);

const looping = {id: 5, rows: emptyRows()};
looping.rows[0] = {note: 36, sfx: 1, command: 'jump', param1: 0, param2: 1};
looping.rows[1] = {note: 40, sfx: 2, command: 'jump', param1: 0, param2: 0};
const guarded = Scheduler.patternEvents(looping, sequence);
assert.equal(guarded.truncated, true, 'backward tracker jumps have a deterministic guard');
assert.equal(guarded.events.length, 256);

sequence.frames[2].channels[0] = {kind: 'pattern', id: 4, enabled: true};
sequence.frames[2].channels[3] = {kind: 'pattern', id: 4, enabled: true};
const track = Scheduler.trackEvents(sequence, id => id === 4 ? pattern : looping, 2);
assert.equal(track.events.filter(event => event.frame === 2).length, 16);
assert.ok(track.duration >= plan.duration);

const sound = {
  baseNote: 48,
  reverseChord: true,
  notes: Array.from({length: 30}, (_, index) => ({
    waveform: index,
    volume: index,
    chord: index % 4,
    finePitch: -4 + index % 8,
  })),
  laneLoops: {
    waveform: {start: 2, length: 3},
    volume: {start: 4, length: 2},
    chord: {start: 1, length: 4},
    finePitch: {start: 3, length: 5},
  },
};
const tick = Scheduler.resolveSfxTick(sound, 8);
assert.equal(tick.waveform, 2);
assert.equal(tick.volume, 4);
assert.equal(tick.chord, 0);
assert.equal(tick.finePitch, -1);
assert.equal(tick.pitch, 48);

console.log('tic-audio-scheduler: lane loops, timing, delay, flow guards and track events passed');
