import { type EditorSettings, type FontFamilyKey } from '../types';

const ONBOARDING_KEY = 'pythrow_onboarding_first_time';
const SETTINGS_KEY = 'pythrow_editor_settings';

export const DEFAULT_SETTINGS: EditorSettings = {
  syntaxHighlight: true,
  suggestKeywords: true,
  lineNumbers: true,
  autoIndent: true,
  wordWrap: false,
  fontFamily: 'monospace',
  fontBold: false,
  showExecutionTime: true,
  showQuickKeys: true,
};

export const DEFAULT_CODE = `import time


def display_detailed_time():
    # 1. Fetch the current epoch time and convert it to a local struct_time object
    current_epoch_time = time.time()
    local_time_structure = time.localtime(current_epoch_time)

    # 2. Extract individual components from the struct_time object
    year = local_time_structure.tm_year          # Year as a 4-digit integer
    month = local_time_structure.tm_mon          # Month as an integer (1-12)
    day = local_time_structure.tm_mday           # Day of the month (1-31)
    hour = local_time_structure.tm_hour          # Hour in 24-hour format (0-23)
    minute = local_time_structure.tm_min         # Minutes (0-59)
    second = local_time_structure.tm_sec         # Seconds (0-59)

    # 3. Format specific time elements using strftime
    day_name = time.strftime("%A", local_time_structure)      # Full weekday name (e.g., Wednesday)
    month_name = time.strftime("%B", local_time_structure)    # Full month name (e.g., August)
    am_pm_format = time.strftime("%I:%M:%S %p", local_time_structure) # 12-hour AM/PM string

    # 4. Display the formatted comprehensive time breakdown
    print("==========================================")
    print("           SYSTEM TIME REPORT        ")
    print("==========================================")
    print(f"Current Day     : {day_name}")
    print(f"Calendar Date   : {month_name} {day}, {year} ({day:02d}/{month:02d}/{year})")
    print(f"Standard Time   : {am_pm_format}")
    print(f"24-Hour Digital : {hour:02d}:{minute:02d}:{second:02d}")
    print("==========================================")


if __name__ == "__main__":
    display_detailed_time()
`;

export const QUICK_KEY_SYMBOLS = [
  '+', '-', '*', '/', '%', '=', '==', '!=', '<', '>', '<=', '>=',
  '&', '|', '^', '~', ':', ',', '.', ';', '(', ')', '[', ']',
  '{', '}', '#', '_', '\\', '"', "'", '@',
];

export function getFontDisplayName(fontFamily: FontFamilyKey): string {
  switch (fontFamily) {
    case 'jetbrains_mono':
      return 'JetBrains Mono';
    case 'source_code_pro':
      return 'Source Code Pro';
    default:
      return 'Default Monospace';
  }
}

export function getCssFontFamily(fontFamily: FontFamilyKey): string {
  switch (fontFamily) {
    case 'jetbrains_mono':
      return '"JetBrains Mono", ui-monospace, SFMono-Regular, Menlo, monospace';
    case 'source_code_pro':
      return '"Source Code Pro", ui-monospace, SFMono-Regular, Menlo, monospace';
    default:
      return 'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace';
  }
}

export function isFirstTimeUser(): boolean {
  try {
    const val = localStorage.getItem(ONBOARDING_KEY);
    return val === null ? true : val === 'true';
  } catch {
    return true;
  }
}

export function setFirstTimeComplete(): void {
  try {
    localStorage.setItem(ONBOARDING_KEY, 'false');
  } catch {
    // ignore storage errors
  }
}

export function loadEditorSettings(): EditorSettings {
  try {
    const raw = localStorage.getItem(SETTINGS_KEY);
    if (!raw) return { ...DEFAULT_SETTINGS };
    const parsed = JSON.parse(raw) as Partial<EditorSettings>;
    return {
      ...DEFAULT_SETTINGS,
      ...parsed,
    };
  } catch {
    return { ...DEFAULT_SETTINGS };
  }
}

export function saveEditorSettings(settings: EditorSettings): void {
  try {
    localStorage.setItem(SETTINGS_KEY, JSON.stringify(settings));
  } catch {
    // ignore storage errors
  }
}

export function resetEditorSettings(): EditorSettings {
  const fresh = { ...DEFAULT_SETTINGS };
  saveEditorSettings(fresh);
  return fresh;
}
