import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { adminLogin, getAdminMe } from '@/services/authService';
import { listAdminSessions } from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aMe, aProblem, aWorldSummary } from '@/test/adminBuilders';
import { renderAdmin } from '@/test/renderAdmin';

vi.mock('@/services/authService', async (importOriginal) => ({
  ...(await importOriginal<Record<string, unknown>>()),
  getAdminMe: vi.fn(),
  adminLogin: vi.fn(),
  adminLogout: vi.fn(),
}));
vi.mock('@/services/sessionService', () => ({ listAdminSessions: vi.fn(), getAdminDashboard: vi.fn() }));
vi.mock('@/services/worldService', () => ({ listWorlds: vi.fn() }));

beforeEach(() => {
  vi.mocked(listWorlds).mockResolvedValue({ items: [aWorldSummary()] });
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
});

/** Logged out: the gate and the login page both get 401 until a login succeeds. */
async function openLogin(): Promise<ReturnType<typeof userEvent.setup>> {
  vi.mocked(getAdminMe).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
  const user = userEvent.setup();
  renderAdmin('/admin/login');
  await screen.findByRole('heading', { level: 1, name: ADMIN_TEXTS.LOGIN.TITLE });
  return user;
}

describe('AdminLoginPage', () => {
  it('T42 a valid submit goes to /admin; the password input has type password', async () => {
    const user = await openLogin();
    expect(screen.getByLabelText(ADMIN_TEXTS.LOGIN.PASSWORD)).toHaveAttribute('type', 'password');
    vi.mocked(adminLogin).mockImplementation(() => {
      vi.mocked(getAdminMe).mockResolvedValue(aMe());
      return Promise.resolve(aMe());
    });

    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.USERNAME), 'teacher');
    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.PASSWORD), 'long-enough-password');
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.LOGIN.SUBMIT }));

    expect(adminLogin).toHaveBeenCalledWith({ username: 'teacher', password: 'long-enough-password' });
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
  });

  // Red when the password value is kept after a failed login.
  it('T42b a wrong password shows the error text and leaves the password field empty', async () => {
    const user = await openLogin();
    vi.mocked(adminLogin).mockRejectedValue(aProblem('INVALID_CREDENTIALS', 401));

    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.USERNAME), 'teacher');
    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.PASSWORD), 'wrong-password');
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.LOGIN.SUBMIT }));

    expect(await screen.findByText(ADMIN_TEXTS.PROBLEM.INVALID_CREDENTIALS)).toBeInTheDocument();
    expect(screen.getByLabelText(ADMIN_TEXTS.LOGIN.PASSWORD)).toHaveValue('');
  });

  it('T42c a 429 names the seconds to wait; a short value is refused before sending', async () => {
    const user = await openLogin();
    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.USERNAME), 'te');
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.LOGIN.SUBMIT }));
    expect(screen.getByText(ADMIN_TEXTS.LOGIN.USERNAME_LENGTH)).toBeInTheDocument();
    expect(adminLogin).not.toHaveBeenCalled();

    vi.mocked(adminLogin).mockRejectedValue(aProblem('RATE_LIMITED', 429, { retryAfterSeconds: 42 }));
    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.USERNAME), 'acher');
    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.PASSWORD), 'long-enough-password');
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.LOGIN.SUBMIT }));
    expect(await screen.findByText(ADMIN_TEXTS.PROBLEM.RATE_LIMITED(42))).toBeInTheDocument();
  });

  // Red when the switch is removed from `AdminLoginPage`: a teacher could not change the language before logging in.
  it('C03 the switch is present on the login page', async () => {
    await openLogin();

    expect(screen.getByTestId('language-switch')).toBeVisible();
  });
});
