import { type EditorThemeId } from '../types';

export interface EditorThemePalette {
  id: EditorThemeId;
  name: string;
  description: string;
  isDark: boolean;
  background: string;
  foreground: string;
  gutterBg: string;
  gutterFg: string;
  activeLine: string;
  activeGutterFg: string;
  selection: string;
  cursor: string;
  tooltipBg: string;
  tooltipBorder: string;
  tokens: {
    comment: string;
    docString: string;
    string: string;
    keyword: string;
    functionName: string;
    className: string;
    number: string;
    boolAtom: string;
    self: string;
    meta: string;
    operator: string;
    punctuation: string;
    escape: string;
  };
}

export const EDITOR_THEMES: Record<EditorThemeId, EditorThemePalette> = {
  pythrow_dark: {
    id: 'pythrow_dark',
    name: 'PyThrow Dark',
    description: 'Deep slate & sky blue',
    isDark: true,
    background: '#171B21',
    foreground: '#F3F5F7',
    gutterBg: '#171B21',
    gutterFg: '#65758B',
    activeLine: '#1E242C',
    activeGutterFg: '#66C8FF',
    selection: '#23384F',
    cursor: '#66C8FF',
    tooltipBg: '#1E242C',
    tooltipBorder: '#334050',
    tokens: {
      comment: '#7B889B',
      docString: '#8FBA8F',
      string: '#98D982',
      keyword: '#FF7B72',
      functionName: '#D2A8FF',
      className: '#FFA657',
      number: '#79C0FF',
      boolAtom: '#79C0FF',
      self: '#FF7B72',
      meta: '#E3B341',
      operator: '#FF7B72',
      punctuation: '#C9D1D9',
      escape: '#A5D6FF',
    },
  },
  dracula: {
    id: 'dracula',
    name: 'Dracula',
    description: 'Violet, cyan & magenta',
    isDark: true,
    background: '#21222C',
    foreground: '#F8F8F2',
    gutterBg: '#21222C',
    gutterFg: '#6272A4',
    activeLine: '#2B2D3A',
    activeGutterFg: '#F8F8F2',
    selection: '#44475A',
    cursor: '#F8F8F2',
    tooltipBg: '#282A36',
    tooltipBorder: '#44475A',
    tokens: {
      comment: '#7F8CB9',
      docString: '#F1FA8C',
      string: '#F1FA8C',
      keyword: '#FF79C6',
      functionName: '#50FA7B',
      className: '#8BE9FD',
      number: '#BD93F9',
      boolAtom: '#BD93F9',
      self: '#FFB86C',
      meta: '#50FA7B',
      operator: '#FF79C6',
      punctuation: '#F8F8F2',
      escape: '#8BE9FD',
    },
  },
  monokai_pro: {
    id: 'monokai_pro',
    name: 'Monokai Pro',
    description: 'Warm charcoal & amber',
    isDark: true,
    background: '#221F22',
    foreground: '#FCFCFA',
    gutterBg: '#221F22',
    gutterFg: '#727072',
    activeLine: '#2D2A2E',
    activeGutterFg: '#FFD866',
    selection: '#403E41',
    cursor: '#FFD866',
    tooltipBg: '#2D2A2E',
    tooltipBorder: '#403E41',
    tokens: {
      comment: '#7D7A7E',
      docString: '#FFD866',
      string: '#FFD866',
      keyword: '#FF6188',
      functionName: '#A9DC76',
      className: '#78DCE8',
      number: '#AB9DF2',
      boolAtom: '#AB9DF2',
      self: '#FC9867',
      meta: '#78DCE8',
      operator: '#FF6188',
      punctuation: '#C1C0C0',
      escape: '#AB9DF2',
    },
  },
  solarized_light: {
    id: 'solarized_light',
    name: 'Solarized Light',
    description: 'Warm daylight parchment',
    isDark: false,
    background: '#FDF6E3',
    foreground: '#073642',
    gutterBg: '#F5EEDB',
    gutterFg: '#657B83',
    activeLine: '#EEE8D5',
    activeGutterFg: '#073642',
    selection: '#D6D1C0',
    cursor: '#268BD2',
    tooltipBg: '#EEE8D5',
    tooltipBorder: '#D3CBB7',
    tokens: {
      comment: '#657B83',
      docString: '#2AA198',
      string: '#2AA198',
      keyword: '#859900',
      functionName: '#268BD2',
      className: '#B58900',
      number: '#D33682',
      boolAtom: '#D33682',
      self: '#CB4B16',
      meta: '#6C71C4',
      operator: '#586E75',
      punctuation: '#586E75',
      escape: '#CB4B16',
    },
  },
};

export const EDITOR_THEME_LIST: EditorThemePalette[] = [
  EDITOR_THEMES.pythrow_dark,
  EDITOR_THEMES.dracula,
  EDITOR_THEMES.monokai_pro,
  EDITOR_THEMES.solarized_light,
];

export function getEditorThemePalette(id: EditorThemeId): EditorThemePalette {
  return EDITOR_THEMES[id] ?? EDITOR_THEMES.pythrow_dark;
}
