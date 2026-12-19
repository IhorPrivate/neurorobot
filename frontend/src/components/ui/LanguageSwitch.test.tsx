import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { pageNavigation, withLanguage } from '@/utils/language';

import { LanguageSwitch } from './LanguageSwitch';

describe('LanguageSwitch', () => {
  // Red when `aria-pressed` is removed from the buttons: a screen reader would not tell the current language.
  it('C01 the group «Мова інтерфейсу» has two buttons with aria-pressed true/false, lang uk/en and text УКР/ENG; clicking English replaces the location once', async () => {
    const user = userEvent.setup();
    const replace = vi.spyOn(pageNavigation, 'replace').mockImplementation(() => undefined);
    render(<LanguageSwitch />);

    const group = screen.getByTestId('language-switch');
    expect(group).toHaveAccessibleName('Мова інтерфейсу');
    expect(group).toHaveAttribute('role', 'group');
    const buttons = within(group).getAllByRole('button');
    expect(buttons.map((b) => [b.textContent, b.getAttribute('lang'), b.getAttribute('aria-pressed'), b.getAttribute('aria-label')])).toEqual([
      ['УКР', 'uk', 'true', 'Українська'],
      ['ENG', 'en', 'false', 'English'],
    ]);

    await user.click(screen.getByRole('button', { name: 'English' }));
    expect(replace).toHaveBeenCalledExactlyOnceWith(withLanguage(window.location.href, 'en'));
    window.localStorage.clear();
  });
});
