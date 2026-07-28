import {lua} from '@codemirror/legacy-modes/mode/lua';

import {isPico8ShortIfLine} from './editor-logic.mjs';

// The legacy Lua stream mode treats every `if` as a block opener. PICO-8 also
// supports `if (condition) statement`, which deliberately has no matching
// `end`. Undo that single depth increment so Enter and whole-document
// reindentation do not push every following line to the right.
export const pico8Lua = {
  ...lua,
  name: 'pico8-lua',
  token(stream, state) {
    const depthBeforeToken = state.indentDepth;
    const style = lua.token(stream, state);
    if (style === 'keyword'
        && stream.current().toLowerCase() === 'if'
        && isPico8ShortIfLine(stream.string)) {
      state.indentDepth = depthBeforeToken;
    }
    return style;
  },
};
