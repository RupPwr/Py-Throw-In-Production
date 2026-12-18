import { useEffect, useImperativeHandle, useRef, forwardRef } from 'react';
import { Compartment, EditorState } from '@codemirror/state';
import {
  EditorView,
  drawSelection,
  highlightActiveLine,
  highlightActiveLineGutter,
  keymap,
  lineNumbers,
} from '@codemirror/view';
import {
  defaultKeymap,
  history,
  historyKeymap,
  indentWithTab,
  redo,
  redoDepth,
  undo,
  undoDepth,
} from '@codemirror/commands';
import {
  HighlightStyle,
  bracketMatching,
  indentOnInput,
  indentUnit,
  syntaxHighlighting,
} from '@codemirror/language';
import {
  autocompletion,
  closeBrackets,
  closeBracketsKeymap,
  completeFromList,
  type Completion,
} from '@codemirror/autocomplete';
import { python } from '@codemirror/lang-python';
import { tags } from '@lezer/highlight';
import { type EditorSettings } from '../types';
import { getCssFontFamily } from '../utils/preferences';

export const PYTHON_KEYWORDS = [
  'False', 'None', 'True', 'and', 'as', 'assert', 'async', 'await',
  'break', 'class', 'continue', 'def', 'del', 'elif', 'else', 'except',
  'finally', 'for', 'from', 'global', 'if', 'import', 'in', 'is',
  'lambda', 'nonlocal', 'not', 'or', 'pass', 'raise', 'return',
  'try', 'while', 'with', 'yield',
  'abs', 'all', 'any', 'ascii', 'bin', 'bool', 'breakpoint', 'bytearray',
  'bytes', 'callable', 'chr', 'classmethod', 'compile', 'complex',
  'delattr', 'dict', 'dir', 'divmod', 'enumerate', 'eval', 'exec',
  'filter', 'float', 'format', 'frozenset', 'getattr', 'globals',
  'hasattr', 'hash', 'help', 'hex', 'id', 'input', 'int', 'isinstance',
  'issubclass', 'iter', 'len', 'list', 'locals', 'map', 'max',
  'memoryview', 'min', 'next', 'object', 'oct', 'open', 'ord', 'pow',
  'print', 'property', 'range', 'repr', 'reversed', 'round', 'set',
  'setattr', 'slice', 'sorted', 'staticmethod', 'str', 'sum', 'super',
  'tuple', 'type', 'vars', 'zip', '__import__',
  'self', 'cls', '__init__', '__str__', '__repr__', '__name__',
  '__main__', '__doc__', '__file__', '__dict__', '__len__', '__getitem__',
  '__setitem__', '__enter__', '__exit__', '__call__', '__iter__', '__next__',
  'BaseException', 'Exception', 'ArithmeticError', 'AssertionError',
  'AttributeError', 'BufferError', 'EOFError', 'FileNotFoundError',
  'FloatingPointError', 'GeneratorExit', 'ImportError', 'IndexError',
  'KeyError', 'KeyboardInterrupt', 'MemoryError', 'NameError',
  'NotImplementedError', 'OSError', 'OverflowError', 'RecursionError',
  'ReferenceError', 'RuntimeError', 'StopIteration', 'SyntaxError',
  'SystemError', 'SystemExit', 'TabError', 'TimeoutError', 'TypeError',
  'UnboundLocalError', 'UnicodeError', 'ValueError', 'ZeroDivisionError',
];

const PYTHON_COMPLETIONS: Completion[] = PYTHON_KEYWORDS.map((kw) => ({
  label: kw,
  type: /^[A-Z]/.test(kw) ? 'class' : kw.startsWith('__') ? 'property' : 'keyword',
}));

const pyThrowHighlightStyle = HighlightStyle.define([
  { tag: tags.comment, color: '#7B889B', fontStyle: 'italic' },
  { tag: tags.docString, color: '#8FBA8F', fontStyle: 'italic' },
  { tag: tags.string, color: '#98D982' },
  { tag: [tags.keyword, tags.controlKeyword, tags.operatorKeyword], color: '#FF7B72', fontWeight: 'bold' },
  { tag: [tags.function(tags.variableName), tags.function(tags.propertyName)], color: '#D2A8FF' },
  { tag: [tags.className, tags.typeName], color: '#FFA657', fontWeight: 'bold' },
  { tag: tags.number, color: '#79C0FF' },
  { tag: [tags.bool, tags.null, tags.atom], color: '#79C0FF', fontWeight: 'bold' },
  { tag: tags.self, color: '#FF7B72', fontStyle: 'italic' },
  { tag: tags.meta, color: '#E3B341' },
  { tag: tags.operator, color: '#FF7B72' },
  { tag: tags.punctuation, color: '#C9D1D9' },
  { tag: tags.escape, color: '#A5D6FF' },
]);

function buildThemeExtension(settings: EditorSettings) {
  const fontFamily = getCssFontFamily(settings.fontFamily);
  const fontWeight = settings.fontBold ? '700' : '400';

  return EditorView.theme(
    {
      '&': {
        backgroundColor: '#171B21',
        color: '#F3F5F7',
        fontSize: '14px',
        fontFamily,
        fontWeight,
        height: '100%',
      },
      '.cm-content': {
        caretColor: '#66C8FF',
        fontFamily,
        fontWeight,
        padding: '12px 0',
      },
      '.cm-cursor, .cm-dropCursor': {
        borderLeftColor: '#66C8FF',
        borderLeftWidth: '2px',
      },
      '&.cm-focused .cm-selectionBackground, .cm-selectionBackground, .cm-content ::selection': {
        backgroundColor: '#23384F',
      },
      '.cm-activeLine': {
        backgroundColor: '#1E242C',
      },
      '.cm-gutters': {
        backgroundColor: '#171B21',
        color: '#65758B',
        border: 'none',
        paddingRight: '8px',
        fontFamily,
        fontWeight,
      },
      '.cm-activeLineGutter': {
        backgroundColor: '#1E242C',
        color: '#66C8FF',
      },
      '.cm-tooltip.cm-tooltip-autocomplete': {
        backgroundColor: '#1E242C',
        border: '1px solid #334050',
        borderRadius: '8px',
        color: '#F3F5F7',
      },
      '.cm-tooltip-autocomplete ul li[aria-selected]': {
        backgroundColor: '#23384F',
        color: '#F3F5F7',
      },
    },
    { dark: true }
  );
}

export interface CodeEditorHandle {
  undo: () => boolean;
  redo: () => boolean;
  insertSymbol: (symbol: string) => void;
  focus: () => void;
}

interface CodeEditorPaneProps {
  value: string;
  settings: EditorSettings;
  onChange: (value: string) => void;
  onHistoryChange: (canUndo: boolean, canRedo: boolean) => void;
}

export const CodeEditorPane = forwardRef<CodeEditorHandle, CodeEditorPaneProps>(
  ({ value, settings, onChange, onHistoryChange }, ref) => {
    const hostRef = useRef<HTMLDivElement | null>(null);
    const viewRef = useRef<EditorView | null>(null);
    const onChangeRef = useRef(onChange);
    const onHistoryChangeRef = useRef(onHistoryChange);
    onChangeRef.current = onChange;
    onHistoryChangeRef.current = onHistoryChange;

    const compartmentsRef = useRef({
      syntax: new Compartment(),
      lineNumbers: new Compartment(),
      wordWrap: new Compartment(),
      autoIndent: new Compartment(),
      autocomplete: new Compartment(),
      theme: new Compartment(),
    });

    const isExternalSyncRef = useRef(false);

    useImperativeHandle(ref, () => ({
      undo: () => {
        const view = viewRef.current;
        if (!view) return false;
        const ok = undo(view);
        onHistoryChangeRef.current(undoDepth(view.state) > 0, redoDepth(view.state) > 0);
        return ok;
      },
      redo: () => {
        const view = viewRef.current;
        if (!view) return false;
        const ok = redo(view);
        onHistoryChangeRef.current(undoDepth(view.state) > 0, redoDepth(view.state) > 0);
        return ok;
      },
      insertSymbol: (symbol: string) => {
        const view = viewRef.current;
        if (!view) return;
        const { from, to } = view.state.selection.main;
        view.dispatch({
          changes: { from, to, insert: symbol },
          selection: { anchor: from + symbol.length },
        });
        view.focus();
      },
      focus: () => {
        viewRef.current?.focus();
      },
    }));

    useEffect(() => {
      if (!hostRef.current) return;
      const comps = compartmentsRef.current;

      const state = EditorState.create({
        doc: value,
        extensions: [
          history(),
          drawSelection(),
          highlightActiveLine(),
          highlightActiveLineGutter(),
          bracketMatching(),
          closeBrackets(),
          indentUnit.of('    '),
          keymap.of([
            ...closeBracketsKeymap,
            ...defaultKeymap,
            ...historyKeymap,
            indentWithTab,
          ]),
          comps.syntax.of(
            settings.syntaxHighlight
              ? [python(), syntaxHighlighting(pyThrowHighlightStyle)]
              : []
          ),
          comps.lineNumbers.of(settings.lineNumbers ? lineNumbers() : []),
          comps.wordWrap.of(settings.wordWrap ? EditorView.lineWrapping : []),
          comps.autoIndent.of(settings.autoIndent ? indentOnInput() : []),
          comps.autocomplete.of(
            settings.suggestKeywords
              ? autocompletion({
                  override: [completeFromList(PYTHON_COMPLETIONS)],
                })
              : []
          ),
          comps.theme.of(buildThemeExtension(settings)),
          EditorView.updateListener.of((update) => {
            if (update.docChanged && !isExternalSyncRef.current) {
              onChangeRef.current(update.state.doc.toString());
            }
            if (update.docChanged || update.transactions.length > 0) {
              onHistoryChangeRef.current(
                undoDepth(update.state) > 0,
                redoDepth(update.state) > 0
              );
            }
          }),
        ],
      });

      const view = new EditorView({
        state,
        parent: hostRef.current,
      });

      viewRef.current = view;
      onHistoryChangeRef.current(false, false);

      return () => {
        view.destroy();
        viewRef.current = null;
      };
      // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    // Sync external value changes (e.g., loading an example, opening a file, clearing editor)
    useEffect(() => {
      const view = viewRef.current;
      if (!view) return;
      const current = view.state.doc.toString();
      if (value !== current) {
        isExternalSyncRef.current = true;
        view.dispatch({
          changes: { from: 0, to: current.length, insert: value },
        });
        isExternalSyncRef.current = false;
        onHistoryChangeRef.current(
          undoDepth(view.state) > 0,
          redoDepth(view.state) > 0
        );
      }
    }, [value]);

    // Dynamically reconfigure compartments when settings change
    useEffect(() => {
      const view = viewRef.current;
      if (!view) return;
      const comps = compartmentsRef.current;

      view.dispatch({
        effects: [
          comps.syntax.reconfigure(
            settings.syntaxHighlight
              ? [python(), syntaxHighlighting(pyThrowHighlightStyle)]
              : []
          ),
          comps.lineNumbers.reconfigure(settings.lineNumbers ? lineNumbers() : []),
          comps.wordWrap.reconfigure(settings.wordWrap ? EditorView.lineWrapping : []),
          comps.autoIndent.reconfigure(settings.autoIndent ? indentOnInput() : []),
          comps.autocomplete.reconfigure(
            settings.suggestKeywords
              ? autocompletion({
                  override: [completeFromList(PYTHON_COMPLETIONS)],
                })
              : []
          ),
          comps.theme.reconfigure(buildThemeExtension(settings)),
        ],
      });
    }, [settings]);

    return (
      <div
        ref={hostRef}
        className="flex-1 min-h-0 w-full bg-[#171B21] overflow-hidden"
        aria-label="Code editor for writing Python code"
      />
    );
  }
);

CodeEditorPane.displayName = 'CodeEditorPane';
