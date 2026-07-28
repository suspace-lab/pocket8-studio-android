const assert = require('node:assert/strict');
const VisualIR = require('../app/src/main/assets/editor/visual-ir.js');
const SpriteCore = require('../app/src/main/assets/editor/sprite-editor-core.js');
const MapCore = require('../app/src/main/assets/editor/map-editor-core.js');
const PaletteCore = require('../app/src/main/assets/editor/palette-editor-core.js');
const ArtworkCore = require('../app/src/main/assets/editor/artwork-editor-core.js');

const raster = (width, height, fill = 0) =>
  VisualIR.encodeRaster(width, height, new Uint8Array(width * height).fill(fill));
const palettes = (profile, banks) => ({
  profile: {id: profile},
  palettes: banks.flatMap(bank => [
    {bank, id: profile === 'tic80' ? 'vbank0' : 'display', colors: Array(16).fill('#000000')},
    ...(profile === 'tic80' ? [{bank, id: 'vbank1', colors: Array(16).fill('#111111')}] : []),
  ]),
});
const resources = profile => ({
  visual: {
    palettes: palettes(profile, profile === 'tic80' ? [0, 7] : [0]),
    sprites: {
      profile: {id: profile},
      banks: (profile === 'tic80' ? [0, 7] : [0]).map(id => ({
        id,
        sheets: profile === 'tic80'
          ? [
              {id: 'tiles', tileWidth: 8, tileHeight: 8, columns: 16, count: 256, palette: {bank: id, id: 'vbank0'}, raster: raster(128, 128)},
              {id: 'sprites', tileWidth: 8, tileHeight: 8, columns: 16, count: 256, palette: {bank: id, id: 'vbank0'}, raster: raster(128, 128)},
            ]
          : [{id: 'shared', tileWidth: 8, tileHeight: 8, columns: 16, count: 128, palette: {bank: 0, id: 'display'}, raster: raster(128, 64)}],
        flags: {values: Array(profile === 'tic80' ? 512 : 256).fill(0)},
      })),
    },
    tilemaps: {
      profile: {id: profile},
      banks: (profile === 'tic80' ? [0, 7] : [0]).map(id => ({
        id,
        maps: [{id: 0, width: profile === 'tic80' ? 240 : 128, height: profile === 'tic80' ? 136 : 64, layers: [{id: 'tiles', cells: raster(profile === 'tic80' ? 240 : 128, profile === 'tic80' ? 136 : 64)}]}],
      })),
    },
    artwork: {profile: {id: profile}, items: []},
  },
});

{
  let state = resources('pico8-compatible');
  const pixels = Uint8Array.from({length: 64}, (_, index) => index & 15);
  state = VisualIR.writeSprite(state, 255, pixels);
  assert.deepEqual(VisualIR.readSprite(state, 255), pixels);

  const map = VisualIR.readMap(state, 0, 0);
  for (let y = 0; y < 8; y++) {
    for (let pair = 0; pair < 4; pair++) {
      const packed = map.cells[(60 + Math.floor(y / 2)) * 128 + (y & 1) * 64 + 60 + pair];
      assert.equal(packed & 15, pixels[y * 8 + pair * 2]);
      assert.equal(packed >>> 4, pixels[y * 8 + pair * 2 + 1]);
    }
  }
}

{
  let state = resources('tic80');
  assert.deepEqual(VisualIR.bankIds(state), [0, 7]);
  assert.deepEqual(VisualIR.sheetIds(state, 7), ['tiles', 'sprites']);
  const pixels = new Uint8Array(64).fill(13);
  state = VisualIR.writeSprite(state, 23, pixels, 7, 'sprites');
  state = VisualIR.writeFlag(state, 279, 0xa5, 7);
  const cells = VisualIR.readMap(state, 7, 0).cells;
  cells[240 * 135 + 239] = 23;
  state = VisualIR.writeMap(state, 7, 0, cells);
  state = VisualIR.writePaletteColor(state, 7, 'vbank1', 13, '#abcdef');
  assert.deepEqual(VisualIR.readSprite(state, 23, 7, 'sprites'), pixels);
  assert.equal(VisualIR.readFlag(state, 279, 7), 0xa5);
  assert.equal(VisualIR.readMap(state, 7, 0).cells[240 * 135 + 239], 23);
  assert.equal(VisualIR.paletteColors(state, 7, 'vbank1')[13], '#abcdef');
}

assert.equal(SpriteCore.flagId('tic80', 'sprites', 23), 279);
assert.equal(SpriteCore.flagId('tic80', 'tiles', 23), 23);
assert.equal(MapCore.tileSheet('tic80'), 'tiles');
assert.deepEqual(PaletteCore.ids('tic80'), ['vbank0', 'vbank1']);
assert.equal(ArtworkCore.available(resources('tic80')), false);

console.log('visual-ir tests passed');
