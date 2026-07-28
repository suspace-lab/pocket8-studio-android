import {Pico8LanguageService} from './pico8-language-service.mjs';

const api = (label, signature, documentation, snippet) => ({
  label,
  type: 'function',
  signature,
  detail: signature,
  documentation,
  snippet,
});

export const TIC80_CALLBACKS = ['TIC', 'BOOT', 'SCN', 'BDR', 'OVR', 'MENU'];

export const TIC80_API = [
  api('cls', 'cls([color])', 'Clear the 240×136 screen.', 'cls(${1:0})'),
  api('pix', 'pix(x, y, [color])', 'Read or write a screen pixel.', 'pix(${1:x}, ${2:y}, ${3:color})'),
  api('line', 'line(x0, y0, x1, y1, color)', 'Draw a line.'),
  api('rect', 'rect(x, y, w, h, color)', 'Draw a filled rectangle.', 'rect(${1:x}, ${2:y}, ${3:w}, ${4:h}, ${5:color})'),
  api('rectb', 'rectb(x, y, w, h, color)', 'Draw a rectangle outline.'),
  api('circ', 'circ(x, y, radius, color)', 'Draw a filled circle.'),
  api('circb', 'circb(x, y, radius, color)', 'Draw a circle outline.'),
  api('elli', 'elli(x, y, a, b, color)', 'Draw a filled ellipse.'),
  api('ellib', 'ellib(x, y, a, b, color)', 'Draw an ellipse outline.'),
  api('tri', 'tri(x1, y1, x2, y2, x3, y3, color)', 'Draw a filled triangle.'),
  api('trib', 'trib(x1, y1, x2, y2, x3, y3, color)', 'Draw a triangle outline.'),
  api('spr', 'spr(id, x, y, [colorkey], [scale], [flip], [rotate], [w], [h])', 'Draw a sprite from cartridge graphics.', 'spr(${1:id}, ${2:x}, ${3:y})'),
  api('map', 'map(x, y, w, h, sx, sy, [colorkey], [scale], [remap])', 'Draw a region of the cartridge map.'),
  api('mget', 'mget(x, y)', 'Read a map cell.'),
  api('mset', 'mset(x, y, value)', 'Write a map cell.'),
  api('sget', 'sget(x, y)', 'Read a sprite-sheet pixel.'),
  api('sset', 'sset(x, y, color)', 'Write a sprite-sheet pixel.'),
  api('fget', 'fget(sprite, flag)', 'Read a sprite flag.'),
  api('fset', 'fset(sprite, flag, value)', 'Write a sprite flag.'),
  api('font', 'font(text, x, y, [transcolor], [char_width], [char_height], [fixed], [scale])', 'Draw text using the cartridge font.'),
  api('print', 'print(text, [x], [y], [color], [fixed], [scale], [smallfont])', 'Draw text and return its width.', 'print(${1:"text"}, ${2:x}, ${3:y}, ${4:15})'),
  api('btn', 'btn([id])', 'Read the current gamepad state.', 'btn(${1:id})'),
  api('btnp', 'btnp([id], [hold], [period])', 'Read a gamepad press edge or repeat.'),
  api('key', 'key([code])', 'Read the current keyboard state.'),
  api('keyp', 'keyp([code], [hold], [period])', 'Read a keyboard press edge or repeat.'),
  api('mouse', 'mouse()', 'Read mouse position, buttons, and wheel state.'),
  api('sfx', 'sfx(id, [note], [duration], [channel], [volume], [speed])', 'Play or stop a sound effect.', 'sfx(${1:id})'),
  api('music', 'music([track], [frame], [row], [loop], [sustain], [tempo], [speed])', 'Play or stop a music track.'),
  api('peek', 'peek(address, [bits])', 'Read cartridge memory.'),
  api('poke', 'poke(address, value, [bits])', 'Write cartridge memory.'),
  api('peek1', 'peek1(address)', 'Read one bit from memory.'),
  api('peek2', 'peek2(address)', 'Read two bits from memory.'),
  api('peek4', 'peek4(address)', 'Read four bits from memory.'),
  api('poke1', 'poke1(address, value)', 'Write one bit to memory.'),
  api('poke2', 'poke2(address, value)', 'Write two bits to memory.'),
  api('poke4', 'poke4(address, value)', 'Write four bits to memory.'),
  api('memcpy', 'memcpy(destination, source, size)', 'Copy a memory range.'),
  api('memset', 'memset(destination, value, size)', 'Fill a memory range.'),
  api('pmem', 'pmem(index, [value])', 'Read or write persistent memory.'),
  api('sync', 'sync([mask], [bank], [to_cart])', 'Synchronize cartridge resource banks.'),
  api('time', 'time()', 'Return milliseconds since the cartridge started.'),
  api('tstamp', 'tstamp()', 'Return the current Unix timestamp.'),
  api('trace', 'trace(message, [color])', 'Write a message to the host trace console.'),
  api('exit', 'exit()', 'Exit the running cartridge.'),
  api('reset', 'reset()', 'Reset the running cartridge.'),
];

const callbackSnippets = TIC80_CALLBACKS.map(label => ({
  label,
  type: 'snippet',
  signature: `function ${label}() … end`,
  detail: 'TIC-80 lifecycle callback',
  documentation: `Define the TIC-80 ${label} callback.`,
  snippet: `function ${label}()\n  \${1}\nend`,
}));

export class Tic80LanguageService extends Pico8LanguageService {
  constructor() {
    super(TIC80_API, {
      callbacks: TIC80_CALLBACKS,
      callbackDetail: 'TIC-80 lifecycle callback',
      snippets: callbackSnippets,
    });
  }
}
