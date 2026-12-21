/** Interface language of the application: choice, storage, page language and switching (feature 19). */

/** A supported interface language. */
export type Language = 'uk' | 'en';

/** Supported languages in switch order. */
export const LANGUAGES: readonly Language[] = ['uk', 'en'];
/** Language used when nothing valid is chosen. */
export const DEFAULT_LANGUAGE: Language = 'uk';
/** Query parameter that chooses the language. */
export const LANGUAGE_PARAM = 'lang';
/** Key of the stored choice in `localStorage`. */
export const LANGUAGE_STORAGE_KEY = 'neurorobot.language';
/** Labels of the switch buttons; the same in both interfaces. */
export const LANGUAGE_LABELS: Readonly<Record<Language, { short: string; name: string }>> = {
  uk: { short: 'УКР', name: 'Українська' },
  en: { short: 'ENG', name: 'English' },
};
/** Decimal separator of every language. */
export const DECIMAL_SEPARATORS: Readonly<Record<Language, string>> = { uk: ',', en: '.' };

function isLanguage(value: string | null | undefined): value is Language {
  return value === 'uk' || value === 'en';
}

/** The language of a valid `?lang=` in `search`, else null. */
function languageOfSearch(search: string): Language | null {
  const value = new URLSearchParams(search).get(LANGUAGE_PARAM);
  return isLanguage(value) ? value : null;
}

/**
 * Chooses the language: a valid `?lang=` wins, else a valid stored value, else the default.
 *
 * @param search - the query string of the page, with or without `?`
 * @param stored - the stored value, or null
 */
export function resolveLanguage(search: string, stored: string | null): Language {
  const fromSearch = languageOfSearch(search);
  if (fromSearch !== null) return fromSearch;
  return isLanguage(stored) ? stored : DEFAULT_LANGUAGE;
}

/** `window.localStorage`; null when it is absent or access throws. */
export function browserStorage(): Storage | null {
  try {
    return typeof window === 'undefined' ? null : window.localStorage;
  } catch {
    return null;
  }
}

/**
 * Reads the stored language value.
 *
 * @param storage - the storage, or null
 * @returns the stored string; null for a null storage, a missing value or a throw
 */
export function readStoredLanguage(storage: Pick<Storage, 'getItem'> | null): string | null {
  if (storage === null) return null;
  try {
    return storage.getItem(LANGUAGE_STORAGE_KEY);
  } catch {
    return null;
  }
}

function currentSearch(): string {
  return typeof location === 'undefined' ? '' : location.search;
}

/** Interface language of this page load, resolved once at module evaluation. */
export const LANGUAGE: Language = resolveLanguage(currentSearch(), readStoredLanguage(browserStorage()));

/** Decimal separator of the interface language of this page load. */
export const DECIMAL_SEPARATOR: string = DECIMAL_SEPARATORS[LANGUAGE];

/**
 * Sets `<html lang>` and stores a valid `?lang=` choice; storage errors are ignored.
 *
 * @param language - the page language
 * @param search - the query string of the page
 * @param storage - where to store the choice, or null
 * @param root - the element that gets `lang`
 */
export function applyLanguage(
  language: Language = LANGUAGE,
  search: string = currentSearch(),
  storage: Pick<Storage, 'setItem'> | null = browserStorage(),
  root: HTMLElement = document.documentElement,
): void {
  root.lang = language;
  const chosen = languageOfSearch(search);
  if (chosen === null || storage === null) return;
  try {
    storage.setItem(LANGUAGE_STORAGE_KEY, chosen);
  } catch {
    // A blocked storage only loses the stored choice.
  }
}

/**
 * Returns an absolute URL with `?lang=` set; path, other parameters and the fragment are kept.
 *
 * @param url - an absolute or root-relative URL
 * @param language - the language to set
 */
export function withLanguage(url: string, language: Language): string {
  const parsed = new URL(url, globalThis.location.origin);
  parsed.searchParams.set(LANGUAGE_PARAM, language);
  return parsed.toString();
}

/** Page navigation seam; tests spy on it. `replace` keeps `history.state` (the router's state) over the reload. */
export const pageNavigation: { replace: (url: string) => void } = {
  replace: (url: string): void => {
    globalThis.history.replaceState(globalThis.history.state, '', url);
    globalThis.location.reload();
  },
};

/**
 * Switches the interface language: stores the choice and reloads the page with `?lang=`.
 *
 * @param next - the language to switch to; the current one does nothing
 * @param href - the page URL, default the current location
 * @param storage - where to store the choice, or null
 */
export function switchLanguage(
  next: Language,
  href?: string,
  storage: Pick<Storage, 'setItem'> | null = browserStorage(),
): void {
  if (next === LANGUAGE) return;
  if (storage !== null) {
    try {
      storage.setItem(LANGUAGE_STORAGE_KEY, next);
    } catch {
      // A blocked storage only loses the stored choice.
    }
  }
  pageNavigation.replace(withLanguage(href ?? globalThis.location.href, next));
}
