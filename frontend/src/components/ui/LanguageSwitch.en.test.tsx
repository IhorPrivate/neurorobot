import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { pageNavigation } from '@/utils/language';

import { LanguageSwitch } from './LanguageSwitch';

// `switchLanguage` compares with the real module's LANGUAGE, which the mock below does not change: the page is opened as ?lang=en first.
vi.hoisted(() => { window.history.replaceState(null, '', '/?lang=en'); });
vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

describe('LanguageSwitch in English', () => {
  // Red when the group label is hard-coded in Ukrainian: the English page would announce «Мова інтерфейсу».
  it('C02 the group is named «Interface language», ENG is pressed, clicking Українська replaces the location with lang=uk', async () => {
    const user = userEvent.setup();
    const replace = vi.spyOn(pageNavigation, 'replace').mockImplementation(() => undefined);
    render(<LanguageSwitch />);

    expect(screen.getByTestId('language-switch')).toHaveAccessibleName('Interface language');
    expect(screen.getByRole('button', { name: 'English' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('button', { name: 'Українська' })).toHaveAttribute('aria-pressed', 'false');

    await user.click(screen.getByRole('button', { name: 'Українська' }));
    expect(replace).toHaveBeenCalledOnce();
    expect(String(replace.mock.calls[0]?.[0])).toContain('lang=uk');
    window.localStorage.clear();
    window.history.replaceState(null, '', '/');
  });
});
