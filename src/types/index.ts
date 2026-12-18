export type ScreenId =
  | 'splash'
  | 'onboarding'
  | 'editor'
  | 'output'
  | 'files'
  | 'examples'
  | 'settings'
  | 'privacy'
  | 'terms';

export type FontFamilyKey = 'monospace' | 'jetbrains_mono' | 'source_code_pro';

export interface EditorSettings {
  syntaxHighlight: boolean;
  suggestKeywords: boolean;
  lineNumbers: boolean;
  autoIndent: boolean;
  wordWrap: boolean;
  fontFamily: FontFamilyKey;
  fontBold: boolean;
  showExecutionTime: boolean;
  showQuickKeys: boolean;
}

export interface PythonFile {
  id: string;
  name: string;
  content: string;
  lastModified: number;
  sizeBytes: number;
}

export interface Example {
  id: number;
  title: string;
  category: string;
  level: 'Beginner' | 'Intermediate' | 'Advanced';
  description: string;
  code: string;
  tags: string[];
}

export type ExecutionStatus =
  | 'idle'
  | 'running'
  | 'waiting_input'
  | 'completed'
  | 'stopped'
  | 'timeout'
  | 'error'
  | 'validation_error';

export interface ToastMessage {
  id: number;
  text: string;
}
