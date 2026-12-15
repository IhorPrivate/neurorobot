import { screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { getAdminMe } from '@/services/authService';
import { aProblem } from '@/test/adminBuilders';
import { renderAdmin } from '@/test/renderAdmin';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
vi.mock('@/services/authService', async (importOriginal) => ({
  ...(await importOriginal<Record<string, unknown>>()),
  getAdminMe: vi.fn(),
  adminLogin: vi.fn(),
  adminLogout: vi.fn(),
}));

beforeEach(() => {
  vi.mocked(getAdminMe).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
});

describe('AdminLoginPage in English', () => {
  // Red when the title or the button of the page is hard-coded in Ukrainian.
  it('P02e the title is «Teacher login», the button «Log in»; no Ukrainian letter outside the switch', async () => {
    renderAdmin('/admin/login');

    expect(await screen.findByRole('heading', { level: 1, name: 'Teacher login' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Log in' })).toBeInTheDocument();

    const page = screen.getByRole('main').cloneNode(true) as HTMLElement;
    within(page).getByTestId('language-switch').remove();
    expect(page.textContent).not.toMatch(/[а-яіїєґ]/i);
  });
});
