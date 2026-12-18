const KEY_ACCUMULATED_TIME = 'pythrow_rating_accumulated_ms';
const KEY_HAS_RATED = 'pythrow_rating_has_submitted';
const KEY_LAST_PROMPT = 'pythrow_rating_last_prompt_ms';
const KEY_FEEDBACK_LIST = 'pythrow_rating_feedback_list';

// 15 minutes threshold & cooldown matching RatingFeedbackManager.kt
export const USAGE_THRESHOLD_MS = 15 * 60 * 1000;
export const COOLDOWN_THRESHOLD_MS = 15 * 60 * 1000;

let sessionStartMs = 0;

export function startUsageSession(): void {
  if (sessionStartMs === 0) {
    sessionStartMs = Date.now();
  }
}

export function flushUsageSession(): void {
  if (sessionStartMs > 0) {
    const delta = Date.now() - sessionStartMs;
    if (delta > 0) {
      const current = Number(localStorage.getItem(KEY_ACCUMULATED_TIME) || '0');
      localStorage.setItem(KEY_ACCUMULATED_TIME, String(current + delta));
    }
    sessionStartMs = 0;
  }
}

export function getAccumulatedUsageMs(): number {
  let total = Number(localStorage.getItem(KEY_ACCUMULATED_TIME) || '0');
  if (sessionStartMs > 0) {
    total += Date.now() - sessionStartMs;
  }
  return total;
}

export function shouldShowRatingDialog(): boolean {
  try {
    if (localStorage.getItem(KEY_HAS_RATED) === 'true') return false;
    const total = getAccumulatedUsageMs();
    if (total < USAGE_THRESHOLD_MS) return false;
    const lastPrompt = Number(localStorage.getItem(KEY_LAST_PROMPT) || '0');
    if (lastPrompt > 0 && Date.now() - lastPrompt < COOLDOWN_THRESHOLD_MS) {
      return false;
    }
    return true;
  } catch {
    return false;
  }
}

export function markPromptShown(): void {
  localStorage.setItem(KEY_LAST_PROMPT, String(Date.now()));
}

export function saveFeedbackLocally(rating: number, comment: string): void {
  try {
    const existingRaw = localStorage.getItem(KEY_FEEDBACK_LIST) || '[]';
    const list = JSON.parse(existingRaw) as Array<{ rating: number; comment: string; timestamp: number }>;
    list.push({ rating, comment, timestamp: Date.now() });
    localStorage.setItem(KEY_FEEDBACK_LIST, JSON.stringify(list));
    localStorage.setItem(KEY_HAS_RATED, 'true');
  } catch {
    // ignore
  }
}
