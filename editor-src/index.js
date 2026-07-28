import {EditorState} from '@codemirror/state';
import {
  Decoration,
  EditorView,
  ViewPlugin,
  drawSelection,
  dropCursor,
  highlightActiveLine,
  highlightActiveLineGutter,
  highlightSpecialChars,
  hoverTooltip,
  keymap,
  lineNumbers,
} from '@codemirror/view';
import {
  HighlightStyle,
  StreamLanguage,
  bracketMatching,
  indentOnInput,
  indentRange,
  indentUnit,
  syntaxHighlighting,
} from '@codemirror/language';
import {
  acceptCompletion,
  autocompletion,
  closeBrackets,
  closeBracketsKeymap,
  completionKeymap,
  completionStatus,
  snippetCompletion,
} from '@codemirror/autocomplete';
import {
  defaultKeymap,
  history,
  historyKeymap,
  indentMore,
  indentWithTab,
  redoDepth,
  redo,
  undoDepth,
  undo,
} from '@codemirror/commands';
import {gotoLine, highlightSelectionMatches, openSearchPanel, searchKeymap} from '@codemirror/search';
import {lintGutter, setDiagnostics as setCodeMirrorDiagnostics} from '@codemirror/lint';
import {tags} from '@lezer/highlight';
import {indentationMarkers} from '@replit/codemirror-indentation-markers';
import {
  ArrowRight,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Circle,
  ClipboardPaste,
  Copy,
  CornerDownRight,
  Eraser,
  FlipHorizontal2,
  FlipVertical2,
  Grid2X2,
  Hand,
  Minus,
  PaintBucket,
  Pencil,
  Pipette,
  Play,
  Plus,
  Redo2,
  Repeat2,
  RotateCw,
  Scan,
  Slash,
  Square,
  Stamp,
  Trash2,
  Undo2,
  VolumeX,
  WandSparkles,
  createIcons,
} from 'lucide';

import {countPico8Tokens, PICO8_TOKEN_LIMIT, semanticHighlightSpans, wrapSelectionText} from './editor-logic.mjs';
import {pico8Lua} from './pico8-lua-mode.mjs';
import {PICO8_CALLBACKS, Pico8LanguageService} from './pico8-language-service.mjs';
import {TIC80_CALLBACKS, Tic80LanguageService} from './tic80-language-service.mjs';

const pixtridgeIcons = {
  ArrowRight,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Circle,
  ClipboardPaste,
  Copy,
  CornerDownRight,
  Eraser,
  FlipHorizontal2,
  FlipVertical2,
  Grid2X2,
  Hand,
  Minus,
  PaintBucket,
  Pencil,
  Pipette,
  Play,
  Plus,
  Redo2,
  Repeat2,
  RotateCw,
  Scan,
  Slash,
  Square,
  Stamp,
  Trash2,
  Undo2,
  VolumeX,
  WandSparkles,
};

window.renderPixtridgeIcons = (root = document) => createIcons({
  icons: pixtridgeIcons,
  root,
  attrs: {'stroke-width': 2, 'aria-hidden': 'true'},
});

let editorTarget = 'pico8-compatible';
let languageService = new Pico8LanguageService();
let lifecycleCallbacks = PICO8_CALLBACKS;
let semanticGeneration = 0;
const codeStats = value => editorTarget === 'tic80'
  ? {count: new TextEncoder().encode(value).length, limit: 512 * 1024, estimated: false, unit: 'bytes'}
  : {count: countPico8Tokens(value), limit: PICO8_TOKEN_LIMIT, estimated: true, unit: 'tokens'};
const luaLanguage = StreamLanguage.define(pico8Lua);
const syntaxColors = HighlightStyle.define([
  {tag: tags.keyword, color: '#C792EA'},
  {tag: [tags.name, tags.variableName], color: '#D7DEE9'},
  {tag: tags.function(tags.variableName), color: '#82AAFF'},
  {tag: [tags.number, tags.bool, tags.null], color: '#F2A272'},
  {tag: [tags.string, tags.special(tags.string)], color: '#A3BE8C'},
  {tag: [tags.comment, tags.lineComment, tags.blockComment], color: '#667085', fontStyle: 'italic'},
  {tag: [tags.operator, tags.punctuation], color: '#9AA4B2'},
]);

const semanticMarks = {
  api: Decoration.mark({class: 'cm-pico8-api'}),
  callback: Decoration.mark({class: 'cm-pico8-callback'}),
  function: Decoration.mark({class: 'cm-cart-function'}),
};

function buildSemanticDecorations(state) {
  const source = state.doc.toString();
  const spans = semanticHighlightSpans(
    source,
    languageService.apiItems.map(item => item.label),
    lifecycleCallbacks,
  );
  return Decoration.set(spans.map(span => semanticMarks[span.kind].range(span.from, span.to)), true);
}

const pico8SemanticHighlighting = ViewPlugin.fromClass(class {
  constructor(view) {
    this.generation = semanticGeneration;
    this.decorations = buildSemanticDecorations(view.state);
  }
  update(update) {
    if (update.docChanged || this.generation !== semanticGeneration) {
      this.generation = semanticGeneration;
      this.decorations = buildSemanticDecorations(update.state);
    }
  }
}, {decorations: plugin => plugin.decorations});

const editorTheme = EditorView.theme({
  '&': {
    height: '100%',
    backgroundColor: '#0B0E14',
    color: '#F1F3F5',
  },
  '&.cm-focused': {outline: 'none'},
  '.cm-scroller': {
    fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace',
    fontSize: '14px',
    lineHeight: '1.5',
    overflow: 'auto',
    overscrollBehavior: 'contain',
  },
  '.cm-content': {
    caretColor: '#C7CEE4',
    padding: '12px 0 max(24px, var(--editor-bottom-inset, 24px))',
  },
  '.cm-line': {padding: '0 12px 0 4px'},
  '.cm-cursor, .cm-dropCursor': {borderLeftColor: '#C7CEE4', borderLeftWidth: '2px'},
  '.cm-gutters': {
    backgroundColor: '#0B0E14',
    color: '#596170',
    border: 'none',
    minWidth: '0',
  },
  '.cm-lineNumbers .cm-gutterElement': {minWidth: '24px', padding: '0 4px'},
  '.cm-gutter-lint': {width: '10px'},
  '.cm-gutter-lint .cm-gutterElement': {padding: '0'},
  '.cm-indent-markers': {isolation: 'isolate'},
  '.cm-indent-markers::before': {left: '4px'},
  '.cm-activeLine': {backgroundColor: 'rgba(89,106,165,.10)'},
  '.cm-activeLineGutter': {backgroundColor: 'rgba(89,106,165,.08)', color: '#A7AFBD'},
  '.cm-selectionBackground, .cm-content ::selection': {backgroundColor: 'rgba(89,106,165,.35) !important'},
  '.cm-matchingBracket': {backgroundColor: 'rgba(117,101,143,.28)', outline: '1px solid #596AA5'},
  '.cm-searchMatch': {backgroundColor: 'rgba(235,170,67,.18)', outline: '1px solid rgba(235,170,67,.45)'},
  '.cm-searchMatch.cm-searchMatch-selected': {backgroundColor: 'rgba(89,106,165,.35)'},
  '.cm-panels': {backgroundColor: '#151A24', color: '#F1F3F5'},
  '.cm-panels.cm-panels-top': {borderBottom: '1px solid #242B36'},
  '.cm-panel.cm-search': {padding: '8px', display: 'flex', flexWrap: 'wrap', gap: '6px'},
  '.cm-panel.cm-search input, .cm-panel.cm-search button': {
    minHeight: '40px',
    border: '1px solid #343D4C',
    borderRadius: '10px',
    backgroundColor: '#1A202B',
    color: '#F1F3F5',
  },
  '.cm-tooltip': {
    overflow: 'hidden',
    backgroundColor: '#151A24',
    color: '#F1F3F5',
    border: '1px solid #343D4C',
    borderRadius: '14px',
    boxShadow: '0 12px 28px rgba(0,0,0,.34)',
  },
  '.cm-tooltip-autocomplete': {
    maxWidth: 'min(92vw, 520px)',
    maxHeight: 'min(38vh, 300px)',
  },
  '.cm-tooltip-autocomplete > ul': {maxHeight: 'inherit', fontFamily: 'system-ui, sans-serif'},
  '.cm-tooltip-autocomplete > ul > li': {
    minHeight: '48px',
    padding: '8px 12px',
    display: 'flex',
    alignItems: 'center',
  },
  '.cm-tooltip-autocomplete > ul > li[aria-selected]': {backgroundColor: '#252D4B', color: '#F1F3F5'},
  '.cm-completionLabel': {fontFamily: 'ui-monospace, monospace'},
  '.cm-completionDetail': {marginLeft: '10px', color: '#A7AFBD', fontStyle: 'normal'},
  '.cm-completionIcon': {color: '#8190C5'},
  '& .cm-pico8-api, & .cm-pico8-api *': {color: '#67D4CC !important', fontWeight: '600'},
  '& .cm-pico8-callback, & .cm-pico8-callback *': {color: '#82AAFF !important', fontWeight: '600'},
  '& .cm-cart-function, & .cm-cart-function *': {color: '#A9C7FF !important'},
  '.cm-tooltip.cm-completionInfo': {maxWidth: 'min(76vw, 360px)', padding: '10px 12px', lineHeight: '1.45'},
  '.cm-tooltip.cm-tooltip-hover': {
    maxWidth: 'min(calc(100vw - 24px), 390px)',
    maxHeight: 'min(42vh, 340px)',
    overflow: 'auto',
    padding: '12px 14px',
    lineHeight: '1.45',
  },
  '.cm-pico8-docs': {minWidth: '210px', whiteSpace: 'normal'},
  '.cm-pico8-doc-signature': {display: 'block', color: '#F1F3F5', fontFamily: 'ui-monospace, monospace'},
  '.cm-pico8-doc-body': {marginTop: '6px', color: '#A7AFBD'},
  '.cm-pico8-doc-params': {marginTop: '10px', paddingTop: '9px', borderTop: '1px solid #343D4C'},
  '.cm-pico8-doc-params-title': {marginBottom: '6px', color: '#D7DEE9', fontSize: '12px', fontWeight: '600'},
  '.cm-pico8-doc-param': {
    display: 'grid',
    gridTemplateColumns: 'minmax(64px, auto) 1fr',
    gap: '10px',
    padding: '3px 0',
    alignItems: 'start',
  },
  '.cm-pico8-doc-param code': {color: '#67D4CC', fontFamily: 'ui-monospace, monospace'},
  '.cm-pico8-doc-param span': {color: '#A7AFBD'},
  '.cm-diagnosticText': {lineHeight: '1.4'},
  '.cm-lintRange-error': {backgroundImage: 'none', textDecoration: 'underline wavy #ED6170'},
  '.cm-lintRange-warning': {backgroundImage: 'none', textDecoration: 'underline wavy #EBAA43'},
  '.cm-lint-marker-error': {content: '""', background: '#ED6170', width: '7px', height: '7px', borderRadius: '999px'},
  '.cm-lint-marker-warning': {content: '""', background: '#EBAA43', width: '7px', height: '7px', borderRadius: '999px'},
}, {dark: true});

function completionSource(context) {
  const word = context.matchBefore(/[A-Za-z_]\w*/);
  if (!context.explicit && (!word || !word.text)) return null;
  const source = context.state.doc.toString();
  const items = languageService.getCompletions(source, word?.text || '').map(toCompletion);
  return {from: word ? word.from : context.pos, options: items, validFor: /^[A-Za-z_]\w*$/};
}

function toCompletion(item) {
  const base = {
    label: item.label,
    type: item.type,
    detail: item.detail || item.signature,
    boost: item.detail?.includes('current cart') ? 10 : 0,
  };
  // CodeMirror renders completion info as a second tooltip beside the candidate
  // list. On phone-sized viewports that pane overlaps the list (especially with
  // the IME visible), so keep the signature in the row and reserve the full
  // documentation pane for layouts that can actually fit both surfaces.
  if (window.innerWidth >= 720 && window.innerHeight >= 560) {
    base.info = () => completionInfo(item);
  }
  if (item.snippet) return snippetCompletion(item.snippet, base);
  return {...base, apply: item.apply || item.label};
}

function completionInfo(item) {
  const dom = document.createElement('div');
  dom.className = 'cm-pico8-docs';
  const signature = document.createElement('strong');
  signature.className = 'cm-pico8-doc-signature';
  signature.textContent = item.signature || item.label;
  const docs = document.createElement('div');
  docs.className = 'cm-pico8-doc-body';
  docs.textContent = item.documentation || item.detail || '';
  dom.append(signature, docs);
  if (item.parameters?.length) {
    const parameters = document.createElement('div');
    parameters.className = 'cm-pico8-doc-params';
    const title = document.createElement('div');
    title.className = 'cm-pico8-doc-params-title';
    title.textContent = 'Parameters';
    parameters.append(title);
    for (const parameter of item.parameters) {
      const row = document.createElement('div');
      row.className = 'cm-pico8-doc-param';
      const name = document.createElement('code');
      name.textContent = parameter.display || parameter.name;
      const description = document.createElement('span');
      description.textContent = parameter.documentation;
      row.append(name, description);
      parameters.append(row);
    }
    dom.append(parameters);
  }
  return {dom};
}

const picoHover = hoverTooltip((view, position, side) => {
  const completion = completionStatus(view.state);
  if (completion === 'active' || completion === 'pending') return null;
  const line = view.state.doc.lineAt(position);
  let start = position;
  let end = position;
  while (start > line.from && /[\w_]/.test(view.state.sliceDoc(start - 1, start))) start--;
  while (end < line.to && /[\w_]/.test(view.state.sliceDoc(end, end + 1))) end++;
  if ((start === position && side < 0) || (end === position && side > 0)) return null;
  const item = languageService.getHoverInfo(view.state.sliceDoc(start, end));
  if (!item) return null;
  return {pos: start, end, above: false, strictSide: true, create: () => completionInfo(item)};
}, {
  hideOn: transaction => {
    const completion = completionStatus(transaction.state);
    return completion === 'active' || completion === 'pending';
  },
  hideOnChange: 'touch',
});

window.createPixtridgeEditor = function createPixtridgeEditor(host, initial, callbacks = {}) {
  let suppressChange = false;
  let diagnosticTimer = 0;
  let internalDiagnostics = [];
  let externalDiagnostics = [];
  let lastCompletionStatus = null;
  let baseBottomInset = 24;
  let imeVisible = false;
  let imeRevealFrame = 0;

  const notifyState = state => {
    const selection = state.selection.main;
    const line = state.doc.lineAt(selection.head);
    callbacks.onState?.({
      selection: {from: selection.from, to: selection.to},
      line: line.number,
      column: selection.head - line.from + 1,
      scrollTop: Math.round(view.scrollDOM.scrollTop),
      focused: view.hasFocus,
      canUndo: undoDepth(state) > 0,
      canRedo: redoDepth(state) > 0,
    });
  };

  const updateListener = EditorView.updateListener.of(update => {
    if (update.docChanged && !suppressChange) {
      const value = update.state.doc.toString();
      callbacks.onChange?.(value);
      callbacks.onTokenStats?.(codeStats(value));
      clearTimeout(diagnosticTimer);
      diagnosticTimer = window.setTimeout(() => refreshDiagnostics(), 260);
    }
    if (update.selectionSet || update.docChanged || update.geometryChanged) notifyState(update.state);
    const status = completionStatus(update.state);
    if (status !== lastCompletionStatus) {
      lastCompletionStatus = status;
      callbacks.onCompletion?.({visible: status === 'active' || status === 'pending'});
    }
  });

  const view = new EditorView({
    parent: host,
    state: EditorState.create({
      doc: String(initial || ''),
      extensions: [
        lineNumbers(),
        highlightActiveLineGutter(),
        highlightSpecialChars(),
        history(),
        drawSelection(),
        dropCursor(),
        EditorState.allowMultipleSelections.of(true),
        EditorState.tabSize.of(2),
        indentOnInput(),
        indentUnit.of('  '),
        bracketMatching(),
        closeBrackets(),
        autocompletion({override: [completionSource], activateOnTyping: true, maxRenderedOptions: 40}),
        highlightActiveLine(),
        highlightSelectionMatches(),
        luaLanguage,
        syntaxHighlighting(syntaxColors),
        pico8SemanticHighlighting,
        indentationMarkers({
          highlightActiveBlock: false,
          markerType: 'fullScope',
          thickness: 1,
          colors: {dark: 'rgba(151, 158, 168, .30)'},
        }),
        lintGutter(),
        picoHover,
        keymap.of([
          {key: 'Tab', run: acceptCompletion},
          indentWithTab,
          ...closeBracketsKeymap,
          ...completionKeymap,
          ...searchKeymap,
          ...historyKeymap,
          ...defaultKeymap,
        ]),
        EditorView.contentAttributes.of({
          autocapitalize: 'off',
          autocomplete: 'off',
          autocorrect: 'off',
          spellcheck: 'false',
          'data-gramm': 'false',
        }),
        EditorView.domEventHandlers({
          focus: () => { callbacks.onFocus?.({focused: true}); notifyState(view.state); },
          blur: () => callbacks.onFocus?.({focused: false}),
        }),
        editorTheme,
        updateListener,
      ],
    }),
  });

  function refreshDiagnostics() {
    internalDiagnostics = languageService.getDiagnostics(view.state.doc.toString());
    const combined = normalizeDiagnostics(internalDiagnostics.concat(externalDiagnostics), view.state.doc.length);
    view.dispatch(setCodeMirrorDiagnostics(view.state, combined));
    callbacks.onDiagnostics?.(combined.map(item => ({...item, line: view.state.doc.lineAt(item.from).number, column: item.from - view.state.doc.lineAt(item.from).from + 1})));
  }

  function set(value, savedState = null) {
    const text = String(value || '');
    suppressChange = true;
    const selection = savedState?.selection;
    const safeAnchor = Math.max(0, Math.min(text.length, selection?.from ?? 0));
    const safeHead = Math.max(0, Math.min(text.length, selection?.to ?? safeAnchor));
    view.dispatch({changes: {from: 0, to: view.state.doc.length, insert: text}, selection: {anchor: safeAnchor, head: safeHead}});
    suppressChange = false;
    if (Number.isFinite(savedState?.scrollTop)) view.scrollDOM.scrollTop = Math.max(0, savedState.scrollTop);
    callbacks.onTokenStats?.(codeStats(text));
    refreshDiagnostics();
    notifyState(view.state);
  }

  function insert(text, cursorOffset = null) {
    const selection = view.state.selection.main;
    const value = String(text || '');
    const target = cursorOffset == null ? value.length : Math.max(0, Math.min(value.length, Number(cursorOffset) || 0));
    view.dispatch({changes: {from: selection.from, to: selection.to, insert: value}, selection: {anchor: selection.from + target}, scrollIntoView: true});
    view.focus();
  }

  function wrap(prefix, suffix) {
    const selection = view.state.selection.main;
    const result = wrapSelectionText(view.state.doc.toString(), selection.from, selection.to, prefix, suffix);
    const insertedLength = String(prefix || '').length + (selection.to - selection.from) + String(suffix || '').length;
    view.dispatch({
      changes: {from: selection.from, to: selection.to, insert: result.document.slice(selection.from, selection.from + insertedLength)},
      selection: {anchor: result.selection.from, head: result.selection.to},
      scrollIntoView: true,
    });
    view.focus();
  }

  function scrollToLine(line, column = 1) {
    const targetLine = view.state.doc.line(Math.max(1, Math.min(view.state.doc.lines, Number(line) || 1)));
    const position = Math.min(targetLine.to, targetLine.from + Math.max(0, (Number(column) || 1) - 1));
    view.dispatch({selection: {anchor: position}, effects: EditorView.scrollIntoView(position, {y: 'center'}), userEvent: 'select'});
    view.focus();
  }

  function state() {
    const selection = view.state.selection.main;
    const line = view.state.doc.lineAt(selection.head);
    return {
      document: view.state.doc.toString(),
      selection: {from: selection.from, to: selection.to},
      line: line.number,
      column: selection.head - line.from + 1,
      scrollTop: Math.round(view.scrollDOM.scrollTop),
      focused: view.hasFocus,
      tokens: codeStats(view.state.doc.toString()),
      diagnostics: internalDiagnostics.concat(externalDiagnostics),
    };
  }

  function formatDocument() {
    const changes = indentRange(view.state, 0, view.state.doc.length);
    if (!changes.empty) view.dispatch({changes, scrollIntoView: true, userEvent: 'input.format'});
    return true;
  }

  function command(name) {
    return ({undo, redo, find: openSearchPanel, goto: gotoLine, indent: indentMore, format: formatDocument}[name]?.(view)) || false;
  }

  function setExternalDiagnostics(items) {
    externalDiagnostics = Array.isArray(items) ? items : [];
    refreshDiagnostics();
  }

  function updateBottomInset() {
    // A resized editor still needs enough trailing scroll space to lift the
    // last lines away from the landscape keyboard edge.
    const imeReserve = imeVisible ? Math.max(72, Math.round(view.scrollDOM.clientHeight * .52)) : 24;
    host.style.setProperty('--editor-bottom-inset', `${Math.max(baseBottomInset, imeReserve)}px`);
    view.requestMeasure();
  }

  function scheduleImeReveal() {
    if (!imeVisible) return;
    window.cancelAnimationFrame(imeRevealFrame);
    imeRevealFrame = window.requestAnimationFrame(() => {
      imeRevealFrame = window.requestAnimationFrame(() => {
        imeRevealFrame = 0;
        updateBottomInset();
        const head = view.state.selection.main.head;
        view.dispatch({effects: EditorView.scrollIntoView(head, {y: 'center', yMargin: 24})});
      });
    });
  }

  function setBottomInset(value) {
    baseBottomInset = Math.max(24, Number(value) || 24);
    updateBottomInset();
    const head = view.state.selection.main.head;
    view.dispatch({effects: EditorView.scrollIntoView(head, {y: 'nearest'})});
  }

  function setImeVisible(value) {
    imeVisible = !!value;
    if (imeVisible) scheduleImeReveal();
    else {
      window.cancelAnimationFrame(imeRevealFrame);
      imeRevealFrame = 0;
      updateBottomInset();
      const head = view.state.selection.main.head;
      view.dispatch({effects: EditorView.scrollIntoView(head, {y: 'nearest'})});
    }
  }

  const onViewportResize = () => scheduleImeReveal();
  window.addEventListener('resize', onViewportResize);
  window.visualViewport?.addEventListener('resize', onViewportResize);

  function restoreState(savedState) {
    const from = Math.max(0, Math.min(view.state.doc.length, Number(savedState?.from) || 0));
    const to = Math.max(from, Math.min(view.state.doc.length, Number(savedState?.to) || from));
    view.dispatch({selection: {anchor: from, head: to}, effects: EditorView.scrollIntoView(to, {y: 'nearest'})});
    if (Number.isFinite(savedState?.scrollTop)) view.scrollDOM.scrollTop = Math.max(0, savedState.scrollTop);
  }

  function setTarget(target) {
    editorTarget = target === 'tic80' ? 'tic80' : 'pico8-compatible';
    languageService = editorTarget === 'tic80'
      ? new Tic80LanguageService() : new Pico8LanguageService();
    lifecycleCallbacks = editorTarget === 'tic80' ? TIC80_CALLBACKS : PICO8_CALLBACKS;
    semanticGeneration++;
    view.dispatch({selection: view.state.selection});
    callbacks.onTokenStats?.(codeStats(view.state.doc.toString()));
    refreshDiagnostics();
  }

  callbacks.onTokenStats?.(codeStats(String(initial || '')));
  window.setTimeout(refreshDiagnostics, 0);

  return {
    get: () => view.state.doc.toString(),
    set,
    setTarget,
    focus: () => view.focus(),
    insert,
    wrap,
    command,
    scrollToLine,
    setDiagnostics: setExternalDiagnostics,
    setBottomInset,
    setImeVisible,
    restoreState,
    state,
    selection: () => ({start: view.state.selection.main.from, end: view.state.selection.main.to}),
    select: (start, end = start) => view.dispatch({selection: {anchor: start, head: end}, scrollIntoView: true}),
    replace: (text, start, end) => view.dispatch({changes: {from: start, to: end, insert: text}, selection: {anchor: start + String(text).length}, scrollIntoView: true}),
    move: delta => {
      const next = Math.max(0, Math.min(view.state.doc.length, view.state.selection.main.head + delta));
      view.dispatch({selection: {anchor: next}, scrollIntoView: true});
      view.focus();
    },
    destroy: () => {
      clearTimeout(diagnosticTimer);
      window.cancelAnimationFrame(imeRevealFrame);
      window.removeEventListener('resize', onViewportResize);
      window.visualViewport?.removeEventListener('resize', onViewportResize);
      view.destroy();
    },
  };
};

function normalizeDiagnostics(items, length) {
  return items.map(item => ({
    from: Math.max(0, Math.min(length, Number(item.from) || 0)),
    to: Math.max(0, Math.min(length, Number(item.to) || Number(item.from) || 0)),
    severity: item.severity === 'error' ? 'error' : item.severity === 'info' ? 'info' : 'warning',
    message: String(item.message || 'Problem'),
    source: String(item.source || 'pico8'),
  }));
}
