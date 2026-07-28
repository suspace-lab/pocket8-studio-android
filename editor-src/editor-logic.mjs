export const PICO8_TOKEN_LIMIT = 8192;

const LUA_KEYWORDS = new Set([
  'and', 'break', 'do', 'else', 'elseif', 'end', 'false', 'for', 'function',
  'goto', 'if', 'in', 'local', 'nil', 'not', 'or', 'repeat', 'return', 'then',
  'true', 'until', 'while',
]);

export function sanitizeLua(source) {
  const text = String(source || '');
  const output = text.split('');
  const diagnostics = [];
  let index = 0;
  while (index < text.length) {
    const char = text[index];
    const next = text[index + 1];
    if (char === '-' && next === '-') {
      const start = index;
      const longComment = longBracketRange(text, index + 2);
      if (longComment) index = longComment.end;
      else {
        index += 2;
        while (index < text.length && text[index] !== '\n') index++;
      }
      for (let i = start; i < index; i++) if (output[i] !== '\n') output[i] = ' ';
      continue;
    }
    if (char === '"' || char === "'") {
      const quote = char;
      const start = index++;
      let closed = false;
      while (index < text.length) {
        if (text[index] === '\\') {
          index += 2;
          continue;
        }
        if (text[index] === quote) {
          index++;
          closed = true;
          break;
        }
        if (text[index] === '\n') break;
        index++;
      }
      for (let i = start; i < index; i++) if (output[i] !== '\n') output[i] = ' ';
      if (!closed) diagnostics.push(problem(text, start, Math.max(start + 1, index), 'error', 'Unclosed string literal'));
      continue;
    }
    if (char === '[') {
      const longString = longBracketRange(text, index);
      if (longString) {
        const start = index;
        index = longString.end;
        for (let i = start; i < index; i++) if (output[i] !== '\n') output[i] = ' ';
        continue;
      }
    }
    index++;
  }
  return {text: output.join(''), diagnostics};
}

function longBracketRange(text, start) {
  if (text[start] !== '[') return null;
  let cursor = start + 1;
  while (text[cursor] === '=') cursor++;
  if (text[cursor] !== '[') return null;
  const close = ']' + '='.repeat(cursor - start - 1) + ']';
  const closeAt = text.indexOf(close, cursor + 1);
  return {end: closeAt < 0 ? text.length : closeAt + close.length};
}

export function lineColumn(source, position) {
  const text = String(source || '');
  const safe = Math.max(0, Math.min(text.length, position | 0));
  const prefix = text.slice(0, safe);
  const line = prefix.split('\n').length;
  const lastBreak = prefix.lastIndexOf('\n');
  return {line, column: safe - lastBreak};
}

export function isPico8ShortIfLine(sourceLine) {
  const clean = sanitizeLua(String(sourceLine || '')).text;
  const opening = /^\s*if\s*\(/i.exec(clean);
  if (!opening) return false;
  let depth = 0;
  for (let index = clean.indexOf('(', opening.index); index < clean.length; index++) {
    const char = clean[index];
    if (char === '(') depth++;
    else if (char === ')' && --depth === 0) {
      const statement = clean.slice(index + 1).trim();
      return !!statement && !/^then\b/i.test(statement);
    }
  }
  return false;
}

export function indexDocumentSymbols(source) {
  const text = String(source || '');
  const clean = sanitizeLua(text).text;
  const functions = [];
  const variables = [];
  const seenFunctions = new Set();
  const seenVariables = new Set();
  let match;

  const functionPattern = /\b(?:local\s+)?function\s+([A-Za-z_]\w*)\s*\(([^)]*)\)/g;
  while ((match = functionPattern.exec(clean))) {
    const name = match[1];
    const params = match[2].split(',').map(item => item.trim()).filter(Boolean);
    if (!seenFunctions.has(name)) {
      const location = lineColumn(text, match.index);
      functions.push({name, params, line: location.line, position: match.index});
      seenFunctions.add(name);
    }
    for (const param of params) addVariable(param, match.index, 'parameter');
  }

  const assignedFunctionPattern = /\b([A-Za-z_]\w*)\s*=\s*function\s*\(([^)]*)\)/g;
  while ((match = assignedFunctionPattern.exec(clean))) {
    const name = match[1];
    const params = match[2].split(',').map(item => item.trim()).filter(Boolean);
    if (!seenFunctions.has(name)) {
      const location = lineColumn(text, match.index);
      functions.push({name, params, line: location.line, position: match.index});
      seenFunctions.add(name);
    }
    addVariable(name, match.index, 'function');
    for (const param of params) addVariable(param, match.index, 'parameter');
  }

  const localPattern = /\blocal\s+([A-Za-z_]\w*(?:\s*,\s*[A-Za-z_]\w*)*)/g;
  while ((match = localPattern.exec(clean))) {
    for (const name of match[1].split(',').map(item => item.trim())) addVariable(name, match.index, 'local');
  }

  // Numeric and generic for variables are declarations in Lua. Keep this
  // before the assignment pass so `for i=1,10` is indexed as a loop variable,
  // rather than as a global assignment.
  const loopPattern = /\bfor\s+([A-Za-z_]\w*(?:\s*,\s*[A-Za-z_]\w*)*)\s*(?==|\bin\b)/g;
  while ((match = loopPattern.exec(clean))) {
    for (const name of match[1].split(',').map(item => item.trim())) addVariable(name, match.index, 'loop');
  }

  // A bare assignment creates or updates globals in Lua. Index every simple
  // name on the left-hand side, including multi-assignment and assignments in
  // one-line PICO-8 statements, while leaving member/index assignments alone.
  const assignmentPattern = /\b([A-Za-z_]\w*(?:\s*,\s*[A-Za-z_]\w*)*)\s*=(?!=)/g;
  while ((match = assignmentPattern.exec(clean))) {
    const before = clean.slice(Math.max(0, match.index - 16), match.index);
    if (/[.:\[]\s*$/.test(before)) continue;
    for (const name of match[1].split(',').map(item => item.trim())) addVariable(name, match.index, 'global');
  }

  function addVariable(name, position, kind) {
    if (!/^[A-Za-z_]\w*$/.test(name) || LUA_KEYWORDS.has(name) || seenVariables.has(name)) return;
    const location = lineColumn(text, position);
    variables.push({name, kind, line: location.line, position});
    seenVariables.add(name);
  }

  return {functions, variables};
}

export function semanticHighlightSpans(source, apiNames = [], callbackNames = []) {
  const text = String(source || '');
  const clean = sanitizeLua(text).text;
  const apis = new Set(apiNames);
  const callbacks = new Set(callbackNames);
  const cartFunctions = new Set(indexDocumentSymbols(text).functions.map(item => item.name));
  const spans = [];
  const identifiers = /[A-Za-z_]\w*/g;
  let match;
  while ((match = identifiers.exec(clean))) {
    const name = match[0];
    const before = clean.slice(Math.max(0, match.index - 16), match.index);
    if (/[.:]\s*$/.test(before)) continue;
    let kind = null;
    if (callbacks.has(name)) kind = 'callback';
    else if (cartFunctions.has(name)) kind = 'function';
    else if (apis.has(name)) kind = 'api';
    if (kind) spans.push({from: match.index, to: match.index + name.length, kind});
  }
  return spans;
}

export function countPico8Tokens(source) {
  const clean = sanitizeLua(source).text;
  const tokens = clean.match(/0x[\da-f]+|\d+(?:\.\d+)?|[A-Za-z_]\w*|\.\.|==|~=|<=|>=|\+=|-=|\*=|\/=|[+\-*\/%^#=<>()[\]{};:,.]/gi);
  return tokens ? tokens.length : 0;
}

export function analyzeDiagnostics(source, knownNames = []) {
  const text = String(source || '');
  const sanitized = sanitizeLua(text);
  const clean = sanitized.text;
  const diagnostics = [...sanitized.diagnostics];
  const bracketStack = [];
  const bracketPairs = {')': '(', ']': '[', '}': '{'};
  const opening = new Set(['(', '[', '{']);
  for (let i = 0; i < clean.length; i++) {
    const char = clean[i];
    if (opening.has(char)) bracketStack.push({char, position: i});
    else if (bracketPairs[char]) {
      const last = bracketStack[bracketStack.length - 1];
      if (!last || last.char !== bracketPairs[char]) diagnostics.push(problem(text, i, i + 1, 'error', `Unexpected '${char}'`));
      else bracketStack.pop();
    }
  }
  for (const item of bracketStack.slice(-8)) diagnostics.push(problem(text, item.position, item.position + 1, 'error', `Missing closing bracket for '${item.char}'`));

  const blockStack = [];
  const blockTokens = /\b(function|if|for|while|repeat|end|until)\b/g;
  let block;
  while ((block = blockTokens.exec(clean))) {
    const keyword = block[1];
    if (keyword === 'function' || keyword === 'if' || keyword === 'for' || keyword === 'while' || keyword === 'repeat') {
      if (keyword === 'if') {
        const lineStart = clean.lastIndexOf('\n', block.index - 1) + 1;
        const nextBreak = clean.indexOf('\n', block.index);
        const lineEnd = nextBreak < 0 ? clean.length : nextBreak;
        if (isPico8ShortIfLine(clean.slice(lineStart, lineEnd))) continue;
      }
      blockStack.push({keyword, position: block.index});
    } else if (keyword === 'until') {
      const index = findLast(blockStack, item => item.keyword === 'repeat');
      if (index >= 0) blockStack.splice(index, 1);
      else diagnostics.push(problem(text, block.index, block.index + keyword.length, 'error', "Unexpected 'until'"));
    } else {
      const index = findLast(blockStack, item => item.keyword !== 'repeat');
      if (index >= 0) blockStack.splice(index, 1);
      else diagnostics.push(problem(text, block.index, block.index + keyword.length, 'error', "Unexpected 'end'"));
    }
  }
  for (const item of blockStack.slice(-8)) {
    const closer = item.keyword === 'repeat' ? 'until' : 'end';
    diagnostics.push(problem(text, item.position, item.position + item.keyword.length, 'error', `Expected '${closer}' for ${item.keyword} block`));
  }

  const duplicatePattern = /\blocal\s+([A-Za-z_]\w*(?:\s*,\s*[A-Za-z_]\w*)*)/g;
  let duplicate;
  while ((duplicate = duplicatePattern.exec(clean))) {
    const names = duplicate[1].split(',').map(item => item.trim());
    const seen = new Set();
    for (const name of names) {
      if (seen.has(name)) diagnostics.push(problem(text, duplicate.index, duplicate.index + duplicate[0].length, 'warning', `Duplicate local declaration: ${name}`));
      seen.add(name);
    }
  }

  const symbols = indexDocumentSymbols(text);
  const known = new Set([...knownNames, ...LUA_KEYWORDS, ...symbols.functions.map(item => item.name), ...symbols.variables.map(item => item.name), 'self', '_ENV']);
  const occurrences = new Map();
  const identifierPattern = /\b[A-Za-z_]\w*\b/g;
  let identifier;
  while ((identifier = identifierPattern.exec(clean))) {
    const name = identifier[0];
    if (known.has(name)) continue;
    const before = clean.slice(Math.max(0, identifier.index - 12), identifier.index);
    const after = clean.slice(identifier.index + name.length, identifier.index + name.length + 4);
    if (/\b(function|local)\s*$/.test(before) || /[.:]\s*$/.test(before) || /^\s*=(?!=)/.test(after)) continue;
    const list = occurrences.get(name) || [];
    list.push(identifier.index);
    occurrences.set(name, list);
  }
  for (const [name, positions] of occurrences) {
    const first = positions[0];
    const followedByCall = /^\s*\(/.test(clean.slice(first + name.length));
    if (positions.length >= 2 || followedByCall) diagnostics.push(problem(text, first, first + name.length, 'warning', `Unknown variable or function: ${name}`));
  }

  const tokens = countPico8Tokens(text);
  if (tokens >= Math.floor(PICO8_TOKEN_LIMIT * 0.9)) {
    diagnostics.push({from: 0, to: 0, line: 0, column: 0, severity: 'warning', source: 'pico8', message: `Estimated token usage is high: ${tokens} / ${PICO8_TOKEN_LIMIT}`});
  }
  return dedupeDiagnostics(diagnostics).slice(0, 80);
}

export function wrapSelectionText(document, from, to, prefix, suffix) {
  const text = String(document || '');
  const start = Math.max(0, Math.min(text.length, from | 0));
  const end = Math.max(start, Math.min(text.length, to | 0));
  const left = String(prefix || '');
  const right = String(suffix || '');
  const selected = text.slice(start, end);
  const insert = left + selected + right;
  return {
    document: text.slice(0, start) + insert + text.slice(end),
    selection: selected ? {from: start + left.length, to: start + left.length + selected.length} : {from: start + left.length, to: start + left.length},
  };
}

export function parseBridgeCommand(value) {
  const command = typeof value === 'string' ? JSON.parse(value) : value;
  if (!command || typeof command !== 'object' || Array.isArray(command)) throw new TypeError('Editor command must be an object');
  if (typeof command.type !== 'string' || !command.type) throw new TypeError('Editor command requires a type');
  const supported = new Set(['setDocument', 'getDocument', 'insertText', 'wrapSelection', 'undo', 'redo', 'indent', 'format', 'find', 'goto', 'focusEditor', 'scrollToLine', 'setDiagnostics', 'requestEditorState', 'restoreEditorState', 'setMode', 'openProject', 'renameProject', 'run', 'flushSave', 'setViewportInset', 'showRuntimeError']);
  if (!supported.has(command.type)) throw new TypeError(`Unsupported editor command: ${command.type}`);
  return command;
}

function findLast(items, predicate) {
  for (let index = items.length - 1; index >= 0; index--) if (predicate(items[index])) return index;
  return -1;
}

function problem(source, from, to, severity, message) {
  const location = lineColumn(source, from);
  return {from, to, line: location.line, column: location.column, severity, source: 'pico8', message};
}

function dedupeDiagnostics(items) {
  const seen = new Set();
  return items.filter(item => {
    const key = `${item.from}:${item.to}:${item.severity}:${item.message}`;
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}
