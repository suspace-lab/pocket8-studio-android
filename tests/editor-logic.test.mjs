import assert from 'node:assert/strict';

import {
  analyzeDiagnostics,
  countPico8Tokens,
  indexDocumentSymbols,
  lineColumn,
  parseBridgeCommand,
  semanticHighlightSpans,
  wrapSelectionText,
} from '../editor-src/editor-logic.mjs';
import {PICO8_API, PICO8_CALLBACKS, Pico8LanguageService} from '../editor-src/pico8-language-service.mjs';

const service = new Pico8LanguageService();

const source = `local speed = 2
local player_x, player_y = 64, 64

function move_player(dx, dy)
  player_x += dx * speed
end

function _draw()
  spr(1, player_x, player_y)
end`;

const symbols = indexDocumentSymbols(source);
assert.deepEqual(symbols.functions.map(item => item.name), ['move_player', '_draw']);
assert.ok(symbols.variables.some(item => item.name === 'speed' && item.kind === 'local'));
assert.ok(symbols.variables.some(item => item.name === 'dx' && item.kind === 'parameter'));

const completions = service.getCompletions(source, 'sp');
assert.ok(completions.some(item => item.label === 'spr' && item.signature.startsWith('spr(')));
assert.ok(completions.some(item => item.label === 'speed' && item.type === 'variable'));
assert.ok(service.getCompletions(source, 'move').some(item => item.label === 'move_player'));
assert.equal(service.getHoverInfo('spr').documentation, 'Draw sprite n at screen position x, y.');

const semanticSource = `local function move_player() end
function _draw()
  cls(1)
  print("cls() is text")
  -- circfill() is a comment
  local literal = [[print() is also text]]
  move_player()
  console.print("member call")
end`;
const semantic = semanticHighlightSpans(semanticSource, PICO8_API.map(item => item.label), PICO8_CALLBACKS)
  .map(item => `${semanticSource.slice(item.from, item.to)}:${item.kind}`);
assert.deepEqual(semantic, ['move_player:function', '_draw:callback', 'cls:api', 'print:api', 'move_player:function']);

const wrapped = wrapSelectionText('print player_x', 6, 14, '(', ')');
assert.equal(wrapped.document, 'print (player_x)');
assert.deepEqual(wrapped.selection, {from: 7, to: 15});
const paired = wrapSelectionText('abc', 1, 1, '[', ']');
assert.equal(paired.document, 'a[]bc');
assert.deepEqual(paired.selection, {from: 2, to: 2});

const problems = analyzeDiagnostics('function _draw()\n  print("oops)\n');
assert.ok(problems.some(item => item.message === 'Unclosed string literal' && item.line === 2));
assert.ok(problems.some(item => item.message.includes("Expected 'end'") && item.line === 1));
const bracket = analyzeDiagnostics('function _draw()\n  spr(1, 2]\nend');
assert.ok(bracket.some(item => item.message === "Unexpected ']'" && item.line === 2));
assert.deepEqual(lineColumn('one\ntwo', 5), {line: 2, column: 2});

const tokenCount = countPico8Tokens('local x=1\n-- ignored\nx+=2');
assert.equal(tokenCount, 7);
assert.ok(tokenCount < 8192);

assert.deepEqual(parseBridgeCommand('{"type":"wrapSelection","prefix":"(","suffix":")"}'), {type: 'wrapSelection', prefix: '(', suffix: ')'});
assert.throws(() => parseBridgeCommand('{"type":"deleteProject"}'), /Unsupported editor command/);

console.log('editor-logic: completions, symbols, wrapping, diagnostics, token count and bridge parsing passed');
