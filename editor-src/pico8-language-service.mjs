import {analyzeDiagnostics, indexDocumentSymbols} from './editor-logic.mjs';

export const PICO8_API = [
  api('spr', 'spr(n, x, y, [w], [h], [flip_x], [flip_y])', 'Draw sprite n at screen position x, y.', 'spr(${1:n}, ${2:x}, ${3:y})'),
  api('sspr', 'sspr(sx, sy, sw, sh, dx, dy, [dw], [dh], [flip_x], [flip_y])', 'Draw a rectangular sprite-sheet region.', 'sspr(${1:sx}, ${2:sy}, ${3:sw}, ${4:sh}, ${5:dx}, ${6:dy})'),
  api('sget', 'sget(x, y)', 'Read a sprite-sheet pixel colour.', 'sget(${1:x}, ${2:y})'),
  api('sset', 'sset(x, y, [c])', 'Write a sprite-sheet pixel colour.', 'sset(${1:x}, ${2:y}, ${3:c})'),
  api('map', 'map(cel_x, cel_y, sx, sy, cel_w, cel_h, [layer])', 'Draw a region of the cartridge map.', 'map(${1:cel_x}, ${2:cel_y}, ${3:sx}, ${4:sy}, ${5:cel_w}, ${6:cel_h})'),
  api('mget', 'mget(x, y)', 'Read the sprite number at a map cell.', 'mget(${1:x}, ${2:y})'),
  api('mset', 'mset(x, y, value)', 'Write a sprite number to a map cell.', 'mset(${1:x}, ${2:y}, ${3:value})'),
  api('btn', 'btn([i], [p])', 'Read the current button state.', 'btn(${1:i})'),
  api('btnp', 'btnp([i], [p])', 'Read a button press edge or repeat.', 'btnp(${1:i})'),
  api('cls', 'cls([col])', 'Clear the screen.', 'cls(${1:0})'),
  api('camera', 'camera([x], [y])', 'Set the drawing camera offset.', 'camera(${1:x}, ${2:y})'),
  api('color', 'color([col])', 'Set the default drawing colour.', 'color(${1:col})'),
  api('pal', 'pal([c0], [c1], [p])', 'Remap palette colours.', 'pal(${1:c0}, ${2:c1})'),
  api('palt', 'palt([c], [t])', 'Configure palette transparency.', 'palt(${1:c}, ${2:true})'),
  api('print', 'print(str, [x], [y], [col])', 'Draw text or print to the console.', 'print(${1:"text"}, ${2:x}, ${3:y}, ${4:7})'),
  api('rect', 'rect(x0, y0, x1, y1, [col])', 'Draw a rectangle outline.', 'rect(${1:x0}, ${2:y0}, ${3:x1}, ${4:y1})'),
  api('rectfill', 'rectfill(x0, y0, x1, y1, [col])', 'Draw a filled rectangle.', 'rectfill(${1:x0}, ${2:y0}, ${3:x1}, ${4:y1})'),
  api('circ', 'circ(x, y, r, [col])', 'Draw a circle outline.', 'circ(${1:x}, ${2:y}, ${3:r})'),
  api('circfill', 'circfill(x, y, r, [col])', 'Draw a filled circle.', 'circfill(${1:x}, ${2:y}, ${3:r})'),
  api('line', 'line(x0, y0, [x1], [y1], [col])', 'Draw a line.', 'line(${1:x0}, ${2:y0}, ${3:x1}, ${4:y1})'),
  api('pset', 'pset(x, y, [col])', 'Set a screen pixel.', 'pset(${1:x}, ${2:y})'),
  api('pget', 'pget(x, y)', 'Read a screen pixel colour.', 'pget(${1:x}, ${2:y})'),
  api('sfx', 'sfx(n, [channel], [offset], [length])', 'Play or stop a sound effect.', 'sfx(${1:n})'),
  api('music', 'music([n], [fade_len], [channel_mask])', 'Play or stop a music pattern.', 'music(${1:n})'),
  api('time', 'time()', 'Return seconds since the cart started.', 'time()'),
  api('rnd', 'rnd([x])', 'Return a random value.', 'rnd(${1:x})'),
  api('flr', 'flr(x)', 'Round a number down.', 'flr(${1:x})'),
  api('ceil', 'ceil(x)', 'Round a number up.', 'ceil(${1:x})'),
  api('mid', 'mid(x, y, z)', 'Return the middle of three values.', 'mid(${1:x}, ${2:y}, ${3:z})'),
  api('min', 'min(x, y)', 'Return the smaller value.', 'min(${1:x}, ${2:y})'),
  api('max', 'max(x, y)', 'Return the larger value.', 'max(${1:x}, ${2:y})'),
  api('sub', 'sub(str, pos0, [pos1])', 'Return a substring.', 'sub(${1:str}, ${2:pos0})'),
  api('add', 'add(table, value, [index])', 'Append or insert a table value.', 'add(${1:table}, ${2:value})'),
  api('del', 'del(table, value)', 'Delete the first matching table value.', 'del(${1:table}, ${2:value})'),
  api('all', 'all(table)', 'Iterate over all table values.', 'all(${1:table})'),
  api('foreach', 'foreach(table, function)', 'Call a function for each table value.', 'foreach(${1:table}, ${2:fn})'),
  api('fget', 'fget(n, [f])', 'Read sprite flags.', 'fget(${1:n}, ${2:f})'),
  api('fset', 'fset(n, [f], value)', 'Write sprite flags.', 'fset(${1:n}, ${2:f}, ${3:value})'),
  api('peek', 'peek(addr)', 'Read a byte from PICO-8 memory.', 'peek(${1:addr})'),
  api('poke', 'poke(addr, value)', 'Write a byte to PICO-8 memory.', 'poke(${1:addr}, ${2:value})'),
];

export const PICO8_CALLBACKS = ['_init', '_update', '_update60', '_draw'];
const SNIPPETS = [
  {label: '_init', type: 'snippet', signature: 'function _init() … end', detail: 'PICO-8 startup callback', documentation: 'Runs once when the cart starts.', snippet: 'function _init()\n  ${1}\nend'},
  {label: '_update', type: 'snippet', signature: 'function _update() … end', detail: 'PICO-8 30 fps update callback', documentation: 'Runs once per update at 30 fps.', snippet: 'function _update()\n  ${1}\nend'},
  {label: '_update60', type: 'snippet', signature: 'function _update60() … end', detail: 'PICO-8 60 fps update callback', documentation: 'Runs once per update at 60 fps.', snippet: 'function _update60()\n  ${1}\nend'},
  {label: '_draw', type: 'snippet', signature: 'function _draw() … end', detail: 'PICO-8 draw callback', documentation: 'Draws the current frame.', snippet: 'function _draw()\n  ${1}\nend'},
  {label: 'if', type: 'snippet', signature: 'if condition then … end', detail: 'Conditional block', documentation: 'Insert a complete if block.', snippet: 'if ${1:condition} then\n  ${2}\nend'},
  {label: 'for', type: 'snippet', signature: 'for i=start,finish do … end', detail: 'Numeric loop', documentation: 'Insert a numeric for loop.', snippet: 'for ${1:i}=${2:1},${3:count} do\n  ${4}\nend'},
];

export class Pico8LanguageService {
  constructor(apiItems = PICO8_API) {
    this.apiItems = apiItems;
    this.apiByName = new Map(apiItems.map(item => [item.label, item]));
  }

  indexDocumentSymbols(source) {
    return indexDocumentSymbols(source);
  }

  getCompletions(source, prefix = '') {
    const query = String(prefix || '').toLowerCase();
    const symbols = this.indexDocumentSymbols(source);
    const dynamic = [
      ...symbols.functions.map(item => ({label: item.name, type: 'function', signature: `${item.name}(${item.params.join(', ')})`, detail: 'Function in current cart', documentation: `Declared on line ${item.line}.`, apply: `${item.name}()`})),
      ...symbols.variables.map(item => ({label: item.name, type: 'variable', signature: item.name, detail: `${item.kind} in current cart`, documentation: `Declared on line ${item.line}.`, apply: item.name})),
    ];
    const callbacks = PICO8_CALLBACKS.map(label => ({label, type: 'function', signature: `${label}()`, detail: 'PICO-8 callback', documentation: 'Built-in cart lifecycle callback.', apply: `${label}()`}));
    const merged = [...this.apiItems, ...callbacks, ...SNIPPETS, ...dynamic];
    const seen = new Set();
    return merged.filter(item => {
      if (seen.has(item.label) || (query && !item.label.toLowerCase().includes(query))) return false;
      seen.add(item.label);
      return true;
    }).sort((a, b) => rank(a.label, query) - rank(b.label, query) || a.label.localeCompare(b.label));
  }

  getDiagnostics(source) {
    return analyzeDiagnostics(source, this.apiItems.map(item => item.label).concat(PICO8_CALLBACKS));
  }

  getHoverInfo(symbol) {
    const name = String(symbol || '');
    return this.apiByName.get(name) || SNIPPETS.find(item => item.label === name) || (PICO8_CALLBACKS.includes(name) ? {label: name, signature: `${name}()`, detail: 'PICO-8 callback', documentation: 'Built-in cart lifecycle callback.'} : null);
  }

  getFunctionSignature(symbol) {
    return this.getHoverInfo(symbol)?.signature || null;
  }
}

function api(label, signature, documentation, snippet) {
  return {label, type: 'function', signature, detail: signature, documentation, snippet};
}

function rank(label, query) {
  if (!query) return 2;
  const lower = label.toLowerCase();
  if (lower === query) return 0;
  if (lower.startsWith(query)) return 1;
  return 2;
}
