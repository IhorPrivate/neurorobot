import { afterEach, describe, expect, it, vi } from 'vitest';

import {
  applyLanguage,
  browserStorage,
  LANGUAGE,
  LANGUAGE_STORAGE_KEY,
  pageNavigation,
  readStoredLanguage,
  resolveLanguage,
  switchLanguage,
  withLanguage,
} from './language';

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  window.localStorage.clear();
  window.history.replaceState(null, '', '/');
  vi.resetModules();
});

describe('resolveLanguage', () => {
  // Red when the stored value is checked before the URL: `?lang=en` + stored uk would give uk.
  it('L01 resolveLanguage: a valid ?lang= wins, else a valid stored value, else uk; unknown and upper-case values are ignored', () => {
    expect(resolveLanguage('?lang=en', 'uk')).toBe('en');
    expect(resolveLanguage('?lang=uk', 'en')).toBe('uk');
    expect(resolveLanguage('', 'en')).toBe('en');
    expect(resolveLanguage('', null)).toBe('uk');
    expect(resolveLanguage('?lang=ru', null)).toBe('uk');
    expect(resolveLanguage('?lang=ru', 'en')).toBe('en');
    expect(resolveLanguage('?lang=EN', null)).toBe('uk');
    expect(resolveLanguage('', 'ru')).toBe('uk');
    expect(resolveLanguage('?code=X&lang=en', null)).toBe('en');
  });
});

describe('storage access', () => {
  // Red when the try/catch is removed: a blocked storage (private mode) would throw while the page starts.
  it('L02 readStoredLanguage: null storage -> null; a throwing getItem -> null; the value as is; browserStorage() is null when the localStorage getter throws', () => {
    expect(readStoredLanguage(null)).toBeNull();
    expect(readStoredLanguage({ getItem: () => { throw new Error('blocked'); } })).toBeNull();
    expect(readStoredLanguage({ getItem: (key) => (key === LANGUAGE_STORAGE_KEY ? 'en' : null) })).toBe('en');
    expect(readStoredLanguage({ getItem: () => 'whatever' })).toBe('whatever');
    expect(browserStorage()).toBe(window.localStorage);

    vi.spyOn(window, 'localStorage', 'get').mockImplementation(() => { throw new Error('blocked'); });
    expect(browserStorage()).toBeNull();
    vi.restoreAllMocks();

    vi.stubGlobal('window', undefined);
    expect(browserStorage()).toBeNull();
    vi.unstubAllGlobals();
  });
});

describe('LANGUAGE at module evaluation', () => {
  // Red when `LANGUAGE` is a constant (`export const LANGUAGE = DEFAULT_LANGUAGE`): the choice would never be read.
  it('L03 LANGUAGE: stored en -> en; ?lang=uk with stored en -> uk; a throwing storage getter, or no window and no location -> uk', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'en');
    vi.resetModules();
    expect((await import('./language')).LANGUAGE).toBe('en');
    expect((await import('./language')).DECIMAL_SEPARATOR).toBe('.');

    window.history.replaceState(null, '', '/?lang=uk');
    vi.resetModules();
    expect((await import('./language')).LANGUAGE).toBe('uk');

    window.history.replaceState(null, '', '/');
    vi.spyOn(window, 'localStorage', 'get').mockImplementation(() => { throw new Error('blocked'); });
    vi.resetModules();
    expect((await import('./language')).LANGUAGE).toBe('uk');
    vi.restoreAllMocks();

    vi.stubGlobal('window', undefined);
    vi.stubGlobal('location', undefined);
    vi.resetModules();
    expect((await import('./language')).LANGUAGE).toBe('uk');
  });
});

describe('applyLanguage', () => {
  // Red when `root.lang = language` is dropped: screen readers would keep reading the page in the wrong language.
  it('L04 applyLanguage: sets <html lang> and stores a valid ?lang=; an invalid or empty search stores nothing; a throwing setItem is ignored', () => {
    const root = document.createElement('html');
    const setItem = vi.fn();

    applyLanguage('en', '?lang=en', { setItem }, root);
    expect(root.lang).toBe('en');
    expect(setItem).toHaveBeenCalledExactlyOnceWith('neurorobot.language', 'en');

    setItem.mockClear();
    applyLanguage('uk', '?lang=xx', { setItem }, root);
    applyLanguage('uk', '', { setItem }, root);
    expect(setItem).not.toHaveBeenCalled();
    expect(root.lang).toBe('uk');

    expect(() => { applyLanguage('en', '?lang=en', { setItem: () => { throw new Error('blocked'); } }, root); }).not.toThrow();
    expect(root.lang).toBe('en');

    expect(() => { applyLanguage('en', '?lang=en', null, root); }).not.toThrow();

    // the defaults: the page language, the location and <html>
    window.history.replaceState(null, '', '/?lang=uk');
    applyLanguage();
    expect(document.documentElement.lang).toBe('uk');
    expect(window.localStorage.getItem('neurorobot.language')).toBe('uk');
  });
});

describe('withLanguage', () => {
  // Red when `?lang=` is appended to the end of the string: the fragment would swallow it and a second `lang` would remain.
  it('L05 withLanguage: sets lang before the fragment; keeps path and other parameters; replaces an old lang; a relative URL gets the jsdom origin', () => {
    expect(withLanguage('https://h/screen/s1#token=abc', 'en')).toBe('https://h/screen/s1?lang=en#token=abc');
    expect(withLanguage('/player/join?code=AB&lang=uk', 'en')).toBe('http://localhost:3000/player/join?code=AB&lang=en');
  });
});

describe('switchLanguage', () => {
  // Red when `replace` is called before the equality check returns: the current language would reload the page.
  it('L06 switchLanguage: stores en and replaces once; the current language does neither; a throwing storage still navigates', () => {
    const replace = vi.spyOn(pageNavigation, 'replace').mockImplementation(() => undefined);
    const setItem = vi.fn();
    expect(LANGUAGE).toBe('uk');

    switchLanguage('en', 'https://h/player/join?code=AB', { setItem });
    expect(setItem).toHaveBeenCalledExactlyOnceWith('neurorobot.language', 'en');
    expect(replace).toHaveBeenCalledExactlyOnceWith(withLanguage('https://h/player/join?code=AB', 'en'));

    setItem.mockClear();
    replace.mockClear();
    switchLanguage('uk', 'https://h/player/join', { setItem });
    expect(setItem).not.toHaveBeenCalled();
    expect(replace).not.toHaveBeenCalled();

    switchLanguage('en', 'https://h/x', { setItem: () => { throw new Error('blocked'); } });
    expect(replace).toHaveBeenCalledExactlyOnceWith('https://h/x?lang=en');

    replace.mockClear();
    switchLanguage('en', 'https://h/y', null);
    expect(replace).toHaveBeenCalledExactlyOnceWith('https://h/y?lang=en');
  });
});

describe('pageNavigation', () => {
  // Red when `replace` goes back to `location.replace(url)`: the new document starts with an empty `history.state`, and the guide loses its way back.
  it('P24 pageNavigation.replace keeps history.state, sets the URL and then reloads', () => {
    const state = { usr: { from: '/player/join?code=ABCD23' }, key: 'k', idx: 0 };
    window.history.replaceState(state, '', '/guide#2');
    const order: string[] = [];
    const replaceState = vi.spyOn(window.history, 'replaceState').mockImplementation(() => {
      order.push('replaceState');
    });
    const reload = vi.fn(() => {
      order.push('reload');
    });
    vi.stubGlobal('location', { reload });

    pageNavigation.replace('http://localhost:3000/guide?lang=en#2');

    expect(replaceState).toHaveBeenCalledExactlyOnceWith(state, '', 'http://localhost:3000/guide?lang=en#2');
    expect(reload).toHaveBeenCalledOnce();
    expect(order).toEqual(['replaceState', 'reload']);
  });
});
