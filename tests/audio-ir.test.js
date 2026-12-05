const assert = require('node:assert/strict');
const AudioIR = require('../app/src/main/assets/editor/audio-ir.js');

const lane = (unit, count, value = 0, loop = null) => ({
  unit,
  values: Array(count).fill(value),
  loop,
});

function picoResources() {
  const sound = {
    id: 0,
    tickCount: 32,
    stepRate: AudioIR.rateFor('pico8-compatible', 16),
    playbackLoop: {start: 4, length: 8},
    lanes: {
      note: lane('absolute-semitone', 32, 24),
      waveform: lane('waveform-index', 32, 9),
      volume: lane('amplitude', 32, 7),
      effect: lane('effect-index', 32, 2),
    },
    extensions: {pico8: {editorMode: 1}, future: {kept: true}},
  };
  return {
    audio: {
      sfx: {profile: {id: 'pico8-compatible'}, banks: [{id: 0, waveforms: [], sounds: [sound]}]},
      music: {
        profile: {id: 'pico8-compatible'},
        banks: [{
          id: 0,
          patterns: [],
          sequences: [{
            id: 0,
            tempo: 120,
            speed: 1,
            rows: 1,
            frames: [{
              id: 0,
              channels: [{kind: 'sfx', id: 0, enabled: true}, null, null, null],
              flow: {loopStart: true, loopEnd: false, stop: false},
            }],
          }],
        }],
      },
    },
  };
}

function ticResources() {
  const sound = {
    id: 0,
    tickCount: 30,
    stepRate: AudioIR.rateFor('tic80', -2),
    baseNote: 48,
    stereo: {left: true, right: false},
    reverseChord: true,
    pitchScale: 16,
    playbackLoop: null,
    lanes: {
      waveform: lane('waveform-index', 30, 15, {start: 1, length: 4}),
      volume: lane('amplitude', 30, 15, {start: 2, length: 5}),
      chord: lane('semitone-offset', 30, 3, {start: 3, length: 6}),
      finePitch: lane('frequency-delta', 30, -4, {start: 4, length: 7}),
    },
    extensions: {tic80: {nativeSpeed: -2}},
  };
  const makeRows = () => Array.from({length: 64}, () => ({
    note: null,
    sfx: 0,
    command: 'none',
    param1: 0,
    param2: 0,
  }));
  const frames = Array.from({length: 16}, (_, id) => ({
    id,
    channels: [null, null, null, null],
    flow: {loopStart: false, loopEnd: false, stop: false},
  }));
  return {
    audio: {
      sfx: {
        profile: {id: 'tic80'},
        banks: [{id: 0, waveforms: [{id: 15, samples: Array(32).fill(8)}], sounds: [sound]}],
      },
      music: {
        profile: {id: 'tic80'},
        banks: [{id: 0, patterns: Array.from({length: 60}, (_, id) => ({id, rows: makeRows()})), sequences: [{id: 0, tempo: 150, speed: 6, rows: 64, frames}]}],
      },
    },
  };
}

{
  const resources = picoResources();
  const value = AudioIR.readSfx(resources, 0);
  assert.equal(value.tickCount, 32);
  assert.equal(value.speed, 16);
  assert.equal(value.notes[0].waveform, 9, 'custom PICO-8 waveform ids remain semantic');
  value.notes[0].pitch = 37;
  const written = AudioIR.writeSfx(resources, 0, value);
  assert.equal(written.audio.sfx.banks[0].sounds[0].lanes.note.values[0], 37);
  assert.deepEqual(written.audio.sfx.banks[0].sounds[0].extensions.future, {kept: true});
  assert.equal(resources.audio.sfx.banks[0].sounds[0].lanes.note.values[0], 24, 'writes are immutable');

  const frame = AudioIR.picoFrame(resources, 0);
  assert.equal(frame.flags, 1);
  frame.flags = 6;
  const music = AudioIR.writePicoFrame(resources, 0, frame);
  assert.deepEqual(music.audio.music.banks[0].sequences[0].frames[0].flow,
    {loopStart: false, loopEnd: true, stop: true});
}

{
  const resources = ticResources();
  const value = AudioIR.readSfx(resources, 0);
  assert.equal(value.tickCount, 30);
  assert.equal(value.speed, -2);
  assert.equal(value.notes[0].pitch, 45, 'reverse chord is exposed as downward pitch');
  assert.deepEqual(value.stereo, {left: true, right: false});
  assert.deepEqual(value.laneLoops.finePitch, {start: 4, length: 7});

  const nativeBaseline = AudioIR.writeSfx(resources, 0, {
    ...value,
    notes: value.notes.map((note, index) => index === 0 ? {...note, waveform: 7} : note),
  }).audio.sfx.banks[0].sounds[0];
  assert.equal(nativeBaseline.baseNote, 48);
  assert.equal(nativeBaseline.reverseChord, true);
  assert.equal(nativeBaseline.pitchScale, 16);
  assert.deepEqual(nativeBaseline.lanes.waveform.loop, {start: 1, length: 4});
  assert.deepEqual(nativeBaseline.lanes.volume.loop, {start: 2, length: 5});
  assert.deepEqual(nativeBaseline.lanes.chord.loop, {start: 3, length: 6});
  assert.deepEqual(nativeBaseline.lanes.finePitch.loop, {start: 4, length: 7});

  value.notes[0].finePitch = 7;
  value.notes[1].pitch = 52;
  value.loopStart = 2;
  value.loopEnd = 8;
  const written = AudioIR.writeSfx(resources, 0, value);
  const sound = written.audio.sfx.banks[0].sounds[0];
  assert.equal(sound.lanes.finePitch.values[0], 7);
  assert.equal(sound.baseNote, 52);
  assert.equal(sound.reverseChord, true);
  assert.equal(sound.pitchScale, 16);
  assert.equal(sound.lanes.chord.values[0], 7);
  assert.equal(sound.lanes.chord.values[1], 0);
  assert.deepEqual(sound.lanes.chord.loop, {start: 2, length: 6});
  assert.deepEqual(sound.lanes.note.values.slice(0, 2), [45, 52]);
  assert.equal(sound.extensions['pixtridge.authoring'].model, 'pico8-sfx-steps');
  assert.deepEqual(sound.stepRate, {numerator: 20, denominator: 1, unit: 'steps-per-second'});

  value.notes[2] = {...value.notes[2], pitch: 95, volume: 0};
  const withSilentOutlier = AudioIR.writeSfx(resources, 0, value);
  assert.equal(withSilentOutlier.audio.sfx.banks[0].sounds[0].baseNote, 52);
  assert.equal(withSilentOutlier.audio.sfx.banks[0].sounds[0].lanes.chord.values[2], 3,
    'silent authored pitches do not consume TIC-80 chord range');

  const pattern = AudioIR.ticPattern(resources, 0);
  pattern.rows[0] = {note: 48, sfx: 3, command: 'vibrato', param1: 1, param2: 2};
  const withPattern = AudioIR.writeTicPattern(resources, 0, pattern);
  assert.equal(withPattern.audio.music.banks[0].patterns[0].rows[0].command, 'vibrato');
  assert.equal(resources.audio.music.banks[0].patterns[0].rows[0].command, 'none');

  const sequence = AudioIR.ticSequence(resources, 0);
  sequence.frames[0].channels[2] = {kind: 'pattern', id: 0, enabled: true};
  const withSequence = AudioIR.writeTicSequence(resources, 0, sequence);
  assert.equal(withSequence.audio.music.banks[0].sequences[0].frames[0].channels[2].kind, 'pattern');

  const complexResources = ticResources();
  const complexPattern = complexResources.audio.music.banks[0].patterns[0];
  complexPattern.rows[0] = {note: 48, sfx: 3, command: 'vibrato', param1: 1, param2: 2};
  complexPattern.rows[1] = {note: 52, sfx: 4, command: 'slide', param1: 3, param2: 4};
  complexPattern.extensions = {tic80: {nativeRows: true}};
  complexResources.audio.music.banks[0].sequences[0].frames[0].channels[0] =
    {kind: 'pattern', id: 0, enabled: true};
  const complexBefore = structuredClone(complexPattern);
  const projected = AudioIR.picoFrame(complexResources, 0, 0, 0);
  assert.equal(projected.channels[0].sfx, 3);
  const unchangedProjection = AudioIR.writePicoFrame(complexResources, 0, projected, 0, 0);
  assert.deepEqual(unchangedProjection.audio.music.banks[0].patterns[0], complexBefore);
  assert.deepEqual(unchangedProjection.audio.music.banks[0].sequences[0].frames[0].channels[0],
    {kind: 'pattern', id: 0, enabled: true});

  projected.channels[0].sfx = 63;
  const switchedProjection = AudioIR.writePicoFrame(complexResources, 0, projected, 0, 0);
  assert.deepEqual(switchedProjection.audio.music.banks[0].patterns[0], complexBefore,
    'switching SFX never rewrites an imported complex pattern');
  assert.deepEqual(switchedProjection.audio.music.banks[0].sequences[0].frames[0].channels[0],
    {kind: 'pattern', id: 1, enabled: true});
  assert.equal(switchedProjection.audio.music.banks[0].patterns[1].rows[0].sfx, 63);
  assert.equal(switchedProjection.audio.music.banks[0].patterns[1].extensions['pixtridge.authoring'].generatedFromSfx, 63);

  const sharedFrame = {flags: 0, channels: [
    {enabled: true, sfx: 0},
    {enabled: false, sfx: 0},
    {enabled: false, sfx: 0},
    {enabled: false, sfx: 0},
  ]};
  const lowered = AudioIR.writePicoFrame(resources, 0, sharedFrame, 0, 0);
  assert.deepEqual(lowered.audio.music.banks[0].sequences[0].frames[0].channels[0],
    {kind: 'pattern', id: 0, enabled: true});
  assert.equal(lowered.audio.music.banks[0].patterns[0].rows[0].sfx, 0);
  assert.equal(AudioIR.picoFrame(lowered, 0, 0, 0).channels[0].sfx, 0);
}

console.log('audio-ir: immutable PICO-8 and TIC-80 semantic resource operations passed');
