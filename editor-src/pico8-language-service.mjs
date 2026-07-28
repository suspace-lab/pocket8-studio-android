import {analyzeDiagnostics, indexDocumentSymbols} from './editor-logic.mjs';

const PARAMETER_DOCUMENTATION = {
  '...': 'Additional values passed to the function.',
  a: 'First value.',
  addr: 'Starting PICO-8 memory address.',
  address: 'Starting PICO-8 memory address.',
  angle: 'Angle measured in turns, where 1 is a full rotation.',
  b: 'Second value.',
  bits: 'Number of bit positions.',
  c: 'Colour index.',
  c0: 'Source colour index.',
  c1: 'Destination colour index.',
  callback: 'Function called when the action is triggered.',
  cel_h: 'Height of the map region in cells.',
  cel_w: 'Width of the map region in cells.',
  cel_x: 'Map-cell X coordinate.',
  cel_y: 'Map-cell Y coordinate.',
  channel: 'Audio or serial channel index.',
  channel_mask: 'Bit mask selecting audio channels.',
  code: 'P8SCII character code.',
  col: 'Colour index.',
  command: 'Host command name.',
  condition: 'Expression that must evaluate to true.',
  convert_numbers: 'Convert numeric-looking fields to numbers when true.',
  coroutine: 'Coroutine returned by cocreate().',
  count: 'Number of values to process.',
  dest_addr: 'Destination PICO-8 memory address.',
  dh: 'Destination height in pixels.',
  dw: 'Destination width in pixels.',
  dx: 'Destination X coordinate or horizontal direction.',
  dy: 'Destination Y coordinate or vertical direction.',
  f: 'Sprite flag index from 0 to 7.',
  fade_len: 'Fade duration in milliseconds.',
  filename: 'Optional cartridge filename when supported by the runtime.',
  finish: 'Last table index to return.',
  flags: 'Conversion option flags.',
  flip_x: 'Flip the result horizontally when true.',
  flip_y: 'Flip the result vertically when true.',
  fps: 'Target frames per second.',
  function: 'Function to call.',
  h: 'Height in pixels.',
  i: 'Index of the item or button.',
  id: 'Persistent cart-data identifier.',
  index: 'One-based table index unless the function says otherwise.',
  key: 'Table key.',
  label: 'Text shown for the item.',
  layer: 'Sprite-flag mask used to filter map cells.',
  length: 'Number of bytes, items, or steps to process.',
  mdx: 'Map-texture X increment per screen pixel.',
  mdy: 'Map-texture Y increment per screen pixel.',
  message: 'Optional error or trace message.',
  metatable: 'Metatable to attach to the table.',
  mx: 'Starting map-texture X coordinate.',
  my: 'Starting map-texture Y coordinate.',
  n: 'Function-specific sprite, sound, music, or item index.',
  offset: 'Starting offset.',
  overwrite: 'Overwrite the destination when true.',
  p: 'Player index or palette selector, depending on the function.',
  pattern: 'Fill-pattern bit mask.',
  pos0: 'One-based starting character position.',
  pos1: 'One-based ending character position.',
  r: 'Radius in pixels.',
  radius: 'Corner radius in pixels.',
  seed: 'Seed used by the random-number generator.',
  separator: 'String or character used to divide fields.',
  sh: 'Source height in pixels.',
  source_addr: 'Source PICO-8 memory address.',
  start: 'First table index to return.',
  str: 'Input text.',
  sw: 'Source width in pixels.',
  sx: 'Source or screen X coordinate, depending on the function.',
  sy: 'Source or screen Y coordinate, depending on the function.',
  t: 'Transparency state.',
  table: 'Table operated on by the function.',
  value: 'Value to read, write, insert, or compare.',
  w: 'Width in pixels.',
  x: 'Horizontal coordinate or primary numeric input.',
  x0: 'Starting X coordinate.',
  x1: 'Ending X coordinate.',
  y: 'Vertical coordinate or secondary numeric input.',
  y0: 'Starting Y coordinate.',
  y1: 'Ending Y coordinate.',
  z: 'Third numeric input.',
};

const API_PARAMETER_DOCUMENTATION = {
  spr: {n: 'Sprite index.', x: 'Destination screen X coordinate.', y: 'Destination screen Y coordinate.'},
  sspr: {sx: 'Source sprite-sheet X coordinate.', sy: 'Source sprite-sheet Y coordinate.', dx: 'Destination screen X coordinate.', dy: 'Destination screen Y coordinate.'},
  map: {sx: 'Destination screen X coordinate.', sy: 'Destination screen Y coordinate.'},
  mapdraw: {sx: 'Destination screen X coordinate.', sy: 'Destination screen Y coordinate.'},
  btn: {i: 'Button index from 0 to 5; omit it to read the complete button mask.', p: 'Player index.'},
  btnp: {i: 'Button index from 0 to 5; omit it to read the complete press mask.', p: 'Player index.'},
  pal: {p: 'Palette to change: 0 for drawing, 1 for display.'},
  palt: {t: 'True to make the colour transparent.'},
  sfx: {n: 'Sound-effect index; use -1 to stop a channel.', offset: 'Starting note from 0 to 31.', length: 'Number of notes to play.'},
  music: {n: 'Music-pattern index; use -1 to stop music.'},
  rnd: {x: 'Upper bound, or a table from which to choose a random value.'},
  fget: {n: 'Sprite index.', f: 'Flag index; omit it to return the full flag byte.'},
  fset: {n: 'Sprite index.', f: 'Flag index, or the full flag byte when value is omitted.'},
  deli: {index: 'One-based index to remove; omit it to remove the last value.'},
  peek: {addr: 'PICO-8 memory address to read.'},
  poke: {addr: 'PICO-8 memory address to write.'},
  cartdata: {id: 'Stable name used to select this cart’s persistent data.'},
  dget: {index: 'Persistent value slot from 0 to 63.'},
  dset: {index: 'Persistent value slot from 0 to 63.'},
  stat: {index: 'Status selector identifying the runtime value to read.'},
};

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

  // Remaining cart-facing globals exposed by the bundled FAKE-08 runtime.
  // Keeping these here makes diagnostics, completion, hover, and semantic
  // highlighting agree with the functions that a cart can actually call.
  api('assert', 'assert(condition, [message])', 'Raise an error when condition is false.'),
  api('getmetatable', 'getmetatable(value)', 'Return the metatable for a value.'),
  api('setmetatable', 'setmetatable(table, metatable)', 'Set the metatable for a table.'),
  api('rawequal', 'rawequal(a, b)', 'Compare two values without invoking metamethods.'),
  api('rawget', 'rawget(table, key)', 'Read a table key without invoking metamethods.'),
  api('rawset', 'rawset(table, key, value)', 'Write a table key without invoking metamethods.'),
  api('rawlen', 'rawlen(value)', 'Return a raw table or string length.'),
  api('type', 'type(value)', 'Return the type name for a value.'),
  api('tostring', 'tostring(value)', 'Convert a value to a Lua string.'),
  api('select', 'select(index, ...)', 'Return selected values from a vararg list.'),
  api('pack', 'pack(...)', 'Pack values into a table.'),
  api('unpack', 'unpack(table, [start], [finish])', 'Return values stored in a table range.'),
  api('next', 'next(table, [index])', 'Return the next table key and value.'),
  api('inext', 'inext(table, [index])', 'Return the next integer key and value.'),
  api('pairs', 'pairs(table)', 'Iterate over all table key/value pairs.'),
  api('ipairs', 'ipairs(table)', 'Iterate over consecutive integer table keys.'),

  api('chr', 'chr(code, ...)', 'Create a string from P8SCII character codes.'),
  api('ord', 'ord(str, [index], [count])', 'Read one or more P8SCII character codes.'),
  api('tostr', 'tostr(value, [flags])', 'Convert a value to a PICO-8 string.'),
  api('tonum', 'tonum(value, [flags])', 'Convert a value to a number.'),
  api('split', 'split(str, [separator], [convert_numbers])', 'Split a string into a table.'),
  api('count', 'count(table, [value])', 'Count table entries, or entries equal to value.'),
  api('deli', 'deli(table, [index])', 'Delete and return a table value by index.'),

  api('abs', 'abs(x)', 'Return the absolute value.'),
  api('sgn', 'sgn(x)', 'Return the sign of a number.'),
  api('sqrt', 'sqrt(x)', 'Return the square root.'),
  api('cos', 'cos(angle)', 'Return the cosine of an angle in turns.'),
  api('sin', 'sin(angle)', 'Return the sine of an angle in turns.'),
  api('atan2', 'atan2(dx, dy)', 'Return a direction angle in turns.'),
  api('srand', 'srand(seed)', 'Set the random-number seed.'),
  api('band', 'band(x, y, ...)', 'Return the bitwise AND of the arguments.'),
  api('bor', 'bor(x, y, ...)', 'Return the bitwise OR of the arguments.'),
  api('bxor', 'bxor(x, y, ...)', 'Return the bitwise XOR of the arguments.'),
  api('bnot', 'bnot(x)', 'Return the bitwise complement.'),
  api('shl', 'shl(x, bits)', 'Shift bits left.'),
  api('shr', 'shr(x, bits)', 'Arithmetic-shift bits right.'),
  api('lshr', 'lshr(x, bits)', 'Logical-shift bits right.'),
  api('rotl', 'rotl(x, bits)', 'Rotate bits left.'),
  api('rotr', 'rotr(x, bits)', 'Rotate bits right.'),

  api('cursor', 'cursor([x], [y], [col])', 'Set or read the text cursor.'),
  api('clip', 'clip([x], [y], [w], [h], [clip_previous])', 'Set or reset the clipping rectangle.'),
  api('fillp', 'fillp([pattern])', 'Set the fill pattern.'),
  api('oval', 'oval(x0, y0, x1, y1, [col])', 'Draw an oval outline.'),
  api('ovalfill', 'ovalfill(x0, y0, x1, y1, [col])', 'Draw a filled oval.'),
  api('rrect', 'rrect(x0, y0, x1, y1, [radius], [col])', 'Draw a rounded rectangle outline.'),
  api('rrectfill', 'rrectfill(x0, y0, x1, y1, [radius], [col])', 'Draw a filled rounded rectangle.'),
  api('tline', 'tline(x0, y0, x1, y1, mx, my, [mdx], [mdy])', 'Draw a textured line from the map.'),
  api('mapdraw', 'mapdraw(cel_x, cel_y, sx, sy, cel_w, cel_h, [layer])', 'Draw a map region using the runtime alias.'),
  api('serial', 'serial(channel, address, length)', 'Transfer bytes over a PICO-8 serial channel.'),

  api('t', 't()', 'Alias of time(); return seconds since the cart started.'),
  api('cocreate', 'cocreate(function)', 'Create a coroutine.'),
  api('coresume', 'coresume(coroutine, ...)', 'Resume a coroutine.'),
  api('costatus', 'costatus(coroutine)', 'Return a coroutine status.'),
  api('yield', 'yield(...)', 'Yield from the current coroutine.'),
  api('trace', 'trace([message])', 'Return or print a stack trace.'),
  api('stop', 'stop([message])', 'Stop the current cart.'),
  api('flip', 'flip()', 'Present a frame and yield until the next update.'),
  api('menuitem', 'menuitem(index, [label], [callback])', 'Configure a pause-menu item.'),

  api('cartdata', 'cartdata(id)', 'Select persistent cart data storage.'),
  api('dget', 'dget(index)', 'Read a persistent cart-data value.'),
  api('dset', 'dset(index, value)', 'Write a persistent cart-data value.'),
  api('cstore', 'cstore(dest_addr, source_addr, length, [filename])', 'Store a cartridge memory range.'),
  api('memcpy', 'memcpy(dest_addr, source_addr, length)', 'Copy a memory range.'),
  api('memset', 'memset(dest_addr, value, length)', 'Fill a memory range.'),
  api('peek2', 'peek2(addr)', 'Read a 16-bit value from memory.'),
  api('poke2', 'poke2(addr, value, ...)', 'Write one or more 16-bit values to memory.'),
  api('peek4', 'peek4(addr)', 'Read a 32-bit fixed-point value from memory.'),
  api('poke4', 'poke4(addr, value, ...)', 'Write one or more 32-bit values to memory.'),
  api('reload', 'reload(dest_addr, source_addr, length, [filename])', 'Reload cartridge data into memory.'),
  api('reset', 'reset()', 'Reset the running cart.'),
  api('run', 'run()', 'Restart the running cart.'),
  api('stat', 'stat(index)', 'Read a runtime status value.'),
  api('printh', 'printh(str, [filename], [overwrite])', 'Write a string to the host log.'),
  api('extcmd', 'extcmd(command)', 'Request a supported host command.'),
  api('_update_buttons', '_update_buttons()', 'Update the runtime button state.'),
  api('_set_fps', '_set_fps(fps)', 'Set the runtime frame rate.'),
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
  constructor(apiItems = PICO8_API, options = {}) {
    this.apiItems = apiItems;
    this.apiByName = new Map(apiItems.map(item => [item.label, item]));
    this.callbacks = options.callbacks || PICO8_CALLBACKS;
    this.callbackDetail = options.callbackDetail || 'PICO-8 callback';
    this.snippets = options.snippets || SNIPPETS;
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
    const callbacks = this.callbacks.map(label => ({label, type: 'function', signature: `${label}()`, detail: this.callbackDetail, documentation: 'Built-in cart lifecycle callback.', apply: `${label}()`}));
    const merged = [...this.apiItems, ...callbacks, ...this.snippets, ...dynamic];
    const seen = new Set();
    return merged.filter(item => {
      if (seen.has(item.label) || (query && !item.label.toLowerCase().includes(query))) return false;
      seen.add(item.label);
      return true;
    }).sort((a, b) => rank(a.label, query) - rank(b.label, query) || a.label.localeCompare(b.label));
  }

  getDiagnostics(source) {
    return analyzeDiagnostics(source, this.apiItems.map(item => item.label).concat(this.callbacks));
  }

  getHoverInfo(symbol) {
    const name = String(symbol || '');
    return this.apiByName.get(name) || this.snippets.find(item => item.label === name) || (this.callbacks.includes(name) ? {label: name, signature: `${name}()`, detail: this.callbackDetail, documentation: 'Built-in cart lifecycle callback.'} : null);
  }

  getFunctionSignature(symbol) {
    return this.getHoverInfo(symbol)?.signature || null;
  }
}

function api(label, signature, documentation, snippet) {
  return {
    label,
    type: 'function',
    signature,
    detail: signature,
    documentation,
    parameters: signatureParameters(label, signature),
    snippet,
  };
}

function signatureParameters(label, signature) {
  const open = signature.indexOf('(');
  const close = signature.lastIndexOf(')');
  if (open < 0 || close <= open + 1) return [];
  return signature.slice(open + 1, close).split(',').map(value => {
    const display = value.trim();
    const optional = display.startsWith('[') && display.endsWith(']');
    const name = optional ? display.slice(1, -1) : display;
    return {
      name,
      display,
      optional,
      documentation: API_PARAMETER_DOCUMENTATION[label]?.[name]
        || PARAMETER_DOCUMENTATION[name]
        || `Value for ${name.replace(/_/g, ' ')}.`,
    };
  });
}

function rank(label, query) {
  if (!query) return 2;
  const lower = label.toLowerCase();
  if (lower === query) return 0;
  if (lower.startsWith(query)) return 1;
  return 2;
}
