import { renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';
import { pageNavigation, withLanguage } from '@/utils/language';

import { useLanguageSwitch } from './useLanguageSwitch';

describe('useLanguageSwitch', () => {
  // Red when `current` is false for every option: the pressed state of the page language would be lost.
  it('W01 options are uk then en with labels УКР/ENG and names Українська/English; uk is current, en is not; the group label is UI_TEXTS.LANGUAGE.GROUP', () => {
    const { result } = renderHook(() => useLanguageSwitch());

    expect(result.current.groupLabel).toBe(UI_TEXTS.LANGUAGE.GROUP);
    expect(result.current.options.map((o) => [o.language, o.label, o.name, o.current])).toEqual([
      ['uk', 'УКР', 'Українська', true],
      ['en', 'ENG', 'English', false],
    ]);
  });

  // Red when the current-language check is dropped from the switch: choosing the page language would reload the page.
  it('W02 the en option replaces the location with lang=en and stores en; the uk option (current) does nothing', () => {
    const replace = vi.spyOn(pageNavigation, 'replace').mockImplementation(() => undefined);
    const { result } = renderHook(() => useLanguageSwitch());
    const [uk, en] = result.current.options;

    uk?.onSelect();
    expect(replace).not.toHaveBeenCalled();
    expect(window.localStorage.getItem('neurorobot.language')).toBeNull();

    en?.onSelect();
    expect(replace).toHaveBeenCalledExactlyOnceWith(withLanguage(window.location.href, 'en'));
    expect(window.localStorage.getItem('neurorobot.language')).toBe('en');
    window.localStorage.clear();
  });
});
