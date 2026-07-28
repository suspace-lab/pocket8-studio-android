import assert from 'node:assert/strict';
import {EditorState} from '@codemirror/state';
import {StreamLanguage, indentRange, indentUnit} from '@codemirror/language';

import {
  analyzeDiagnostics,
  countPico8Tokens,
  indexDocumentSymbols,
  isPico8ShortIfLine,
  lineColumn,
  parseBridgeCommand,
  semanticHighlightSpans,
  wrapSelectionText,
} from '../editor-src/editor-logic.mjs';
import {pico8Lua} from '../editor-src/pico8-lua-mode.mjs';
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

const loopSource = `local items = {10, 20}
for i=1,#items do
  print(i, items[i])
end
for key, value in pairs(items) do
  print(key, value)
end
left, right = 1, 2
print(left, right)`;
const loopSymbols = indexDocumentSymbols(loopSource);
assert.ok(loopSymbols.variables.some(item => item.name === 'i' && item.kind === 'loop'));
assert.ok(loopSymbols.variables.some(item => item.name === 'key' && item.kind === 'loop'));
assert.ok(loopSymbols.variables.some(item => item.name === 'value' && item.kind === 'loop'));
assert.ok(loopSymbols.variables.some(item => item.name === 'left' && item.kind === 'global'));
assert.ok(loopSymbols.variables.some(item => item.name === 'right' && item.kind === 'global'));
assert.ok(!service.getDiagnostics(loopSource).some(item => item.message.startsWith('Unknown variable or function:')));

const completions = service.getCompletions(source, 'sp');
assert.ok(completions.some(item => item.label === 'spr' && item.signature.startsWith('spr(')));
assert.ok(completions.some(item => item.label === 'speed' && item.type === 'variable'));
assert.ok(service.getCompletions(source, 'move').some(item => item.label === 'move_player'));
assert.equal(service.getHoverInfo('spr').documentation, 'Draw sprite n at screen position x, y.');
assert.equal(service.getHoverInfo('spr').parameters.find(item => item.name === 'n').documentation, 'Sprite index.');
assert.equal(service.getHoverInfo('spr').parameters.find(item => item.name === 'w').optional, true);
assert.equal(service.getHoverInfo('deli').signature, 'deli(table, [index])');
assert.equal(service.getHoverInfo('deli').parameters.find(item => item.name === 'index').documentation, 'One-based index to remove; omit it to remove the last value.');
assert.equal(service.getHoverInfo('t').signature, 't()');
assert.deepEqual(service.getHoverInfo('t').parameters, []);
assert.ok(service.getCompletions('', 'deli').some(item => item.label === 'deli'));
assert.ok(service.getCompletions('', 't').some(item => item.label === 't'));
assert.equal(new Set(PICO8_API.map(item => item.label)).size, PICO8_API.length);
assert.ok(PICO8_API.every(item => item.parameters.every(parameter => parameter.name && parameter.documentation)));
for (const name of ['deli', 't', 'count', 'split', 'pairs', 'cocreate', 'cartdata', 'memcpy', 'oval', 'tline']) {
  assert.ok(PICO8_API.some(item => item.label === name), `missing runtime API: ${name}`);
}
assert.ok(!service.getDiagnostics('local values={1,2}\ndeli(values, 1)\nprint(t())').some(item => item.message.startsWith('Unknown variable or function:')));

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

assert.equal(isPico8ShortIfLine('if (btn(0)) x-=1'), true);
assert.equal(isPico8ShortIfLine('if (btn(0)) then'), false);
const shortIfSource = 'function _update()\nif (btn(0)) x-=1\ny+=1\nend';
const indentationState = EditorState.create({
  doc: shortIfSource,
  extensions: [StreamLanguage.define(pico8Lua), indentUnit.of('  ')],
});
assert.equal(
  indentRange(indentationState, 0, indentationState.doc.length).apply(indentationState.doc).toString(),
  'function _update()\n  if (btn(0)) x-=1\n  y+=1\nend',
);
assert.ok(!analyzeDiagnostics(shortIfSource).some(item => item.message === "Expected 'end' for if block"));

assert.deepEqual(parseBridgeCommand('{"type":"wrapSelection","prefix":"(","suffix":")"}'), {type: 'wrapSelection', prefix: '(', suffix: ')'});
assert.deepEqual(parseBridgeCommand('{"type":"format"}'), {type: 'format'});
assert.throws(() => parseBridgeCommand('{"type":"deleteProject"}'), /Unsupported editor command/);

console.log('editor-logic: completions, symbols, wrapping, diagnostics, token count and bridge parsing passed');
