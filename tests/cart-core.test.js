'use strict';
const assert = require('node:assert/strict');
const Cart = require('../app/src/main/assets/editor/cart-core.js');

const base = 'pico-8 cartridge // http://www.pico-8.com\nversion 42\n__lua__\nprint("keep")\n__label__\n1234\n';

let source = Cart.writeFlag(base, 3, 0xa5);
source = Cart.writeFlag(source, 200, 0x42);
assert.equal(Cart.readFlag(source, 3), 0xa5);
assert.equal(Cart.readFlag(source, 200), 0x42);
assert.match(source, /__label__\n1234/);

const sfx = {editorMode: 2, speed: 7, loopStart: 4, loopEnd: 12,
  notes: Array.from({length: 32}, (_, i) => ({pitch: i * 2, waveform: i % 16, volume: i % 8, effect: (i + 1) % 8}))};
source = Cart.writeSfx(source, 17, sfx);
assert.deepEqual(Cart.readSfx(source, 17), sfx);
assert.equal(Cart.readFlag(source, 3), 0xa5);

const music = {flags: 7, channels: [
  {enabled: true, sfx: 17}, {enabled: false, sfx: 2},
  {enabled: true, sfx: 63}, {enabled: false, sfx: 0},
]};
source = Cart.writeMusic(source, 9, music);
assert.deepEqual(Cart.readMusic(source, 9), music);
assert.deepEqual(Cart.readSfx(source, 17), sfx);
assert.match(source, /__lua__\nprint\("keep"\)/);

assert.equal(Cart.readLua(source), 'print("keep")');
const assetsBeforeCodeEdit = {
  gfx: Cart.readSection(source, 'gfx', 128, 128),
  flags: [Cart.readFlag(source, 3), Cart.readFlag(source, 200)],
  sfx: Cart.readSfx(source, 17),
  music: Cart.readMusic(source, 9),
};
source = Cart.writeLua(source, 'function _draw()\n  cls(1)\nend');
assert.equal(Cart.readLua(source), 'function _draw()\n  cls(1)\nend');
assert.deepEqual(Cart.readSection(source, 'gfx', 128, 128), assetsBeforeCodeEdit.gfx);
assert.deepEqual([Cart.readFlag(source, 3), Cart.readFlag(source, 200)], assetsBeforeCodeEdit.flags);
assert.deepEqual(Cart.readSfx(source, 17), assetsBeforeCodeEdit.sfx);
assert.deepEqual(Cart.readMusic(source, 9), assetsBeforeCodeEdit.music);
assert.doesNotMatch(Cart.readLua(source), /__(gfx|gff|sfx|music|label)__/);

const label = Cart.readLabel(source);
label[0] = 8;
label[127] = 16;
label[128 * 127 + 127] = 31;
source = Cart.writeLabel(source, label);
const labelRoundTrip = Cart.readLabel(source);
assert.equal(labelRoundTrip[0], 8);
assert.equal(labelRoundTrip[127], 16);
assert.equal(labelRoundTrip[128 * 127 + 127], 31);
assert.equal(Cart.readLua(source), 'function _draw()\n  cls(1)\nend');
assert.deepEqual(Cart.readSfx(source, 17), sfx);

console.log('cart-core: Lua projection, Label, Flags, SFX and Music round trips passed');
