import { act, renderHook, waitFor } from '@testing-library/react';
import type { ChangeEvent, ReactNode, SyntheticEvent } from 'react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { adminLogin, getAdminMe } from '@/services/authService';
import { aMe, aProblem } from '@/test/adminBuilders';

import { useAdminLoginPage } from './useAdminLoginPage';

vi.mock('@/services/authService', async (importOriginal) => ({
  ...(await importOriginal<Record<string, unknown>>()),
  getAdminMe: vi.fn(),
  adminLogin: vi.fn(),
  adminLogout: vi.fn(),
}));

const change = (value: string) => ({ target: { value } }) as unknown as ChangeEvent<HTMLInputElement>;
const submit = () => ({ preventDefault: vi.fn() }) as unknown as SyntheticEvent<HTMLFormElement>;

const mount = async (state?: unknown) => {
  vi.mocked(getAdminMe).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
  const wrapper = ({ children }: { children: ReactNode }) => (
    <MemoryRouter initialEntries={[{ pathname: '/admin/login', state: state ?? null }]}>{children}</MemoryRouter>
  );
  const hook = renderHook(() => useAdminLoginPage(), { wrapper });
  await waitFor(() => { expect(hook.result.current.checking).toBe(false); });
  return hook;
};

const fill = (hook: Awaited<ReturnType<typeof mount>>, username: string, password: string) => {
  act(() => { hook.result.current.form.onUsernameChange(change(username)); });
  act(() => { hook.result.current.form.onPasswordChange(change(password)); });
};

describe('useAdminLoginPage', () => {
  // Red when the length check is skipped: a request would be sent.
  it('T20 a short username or password gives a field message and sends nothing', async () => {
    const hook = await mount();
    fill(hook, 'ab', 'long-enough-password');
    act(() => { hook.result.current.form.onSubmit(submit()); });
    expect(hook.result.current.form.error).toBe(ADMIN_TEXTS.LOGIN.USERNAME_LENGTH);

    fill(hook, 'teacher', 'short');
    expect(hook.result.current.form.error).toBeNull();
    act(() => { hook.result.current.form.onSubmit(submit()); });
    expect(hook.result.current.form.error).toBe(ADMIN_TEXTS.LOGIN.PASSWORD_LENGTH);

    fill(hook, 'teacher', 'x'.repeat(201));
    act(() => { hook.result.current.form.onSubmit(submit()); });
    expect(hook.result.current.form.error).toBe(ADMIN_TEXTS.LOGIN.PASSWORD_LENGTH);
    expect(vi.mocked(adminLogin)).not.toHaveBeenCalled();
  });

  it('T20b redirects to state.from inside /admin once logged in, else to /admin; a server error becomes text', async () => {
    const hook = await mount({ from: '/admin/leaderboard' });
    expect(hook.result.current.redirectTo).toBeNull();
    vi.mocked(adminLogin).mockRejectedValueOnce(aProblem('INVALID_CREDENTIALS', 401));
    fill(hook, 'teacher', 'long-enough-password');
    await act(() => { hook.result.current.form.onSubmit(submit()); return Promise.resolve(); });
    await waitFor(() => { expect(hook.result.current.form.error).toBe(ADMIN_TEXTS.PROBLEM.INVALID_CREDENTIALS); });
    expect(hook.result.current.form.pending).toBe(false);

    vi.mocked(adminLogin).mockResolvedValueOnce(aMe());
    // The password is cleared after a failed login: it is typed again.
    expect(hook.result.current.form.password).toBe('');
    fill(hook, 'teacher', 'long-enough-password');
    await act(() => { hook.result.current.form.onSubmit(submit()); return Promise.resolve(); });
    await waitFor(() => { expect(hook.result.current.redirectTo).toBe('/admin/leaderboard'); });
  });

  it.each([
    ['no state', undefined],
    ['a path outside /admin', { from: '/player' }],
    ['the login page itself', { from: '/admin/login' }],
    ['a state that is no object', 'oops'],
    ['a non-string from', { from: 7 }],
  ])('T20c redirects to /admin for %s', async (_name, state) => {
    vi.mocked(getAdminMe).mockResolvedValueOnce(aMe());
    const wrapper = ({ children }: { children: ReactNode }) => (
      <MemoryRouter initialEntries={[{ pathname: '/admin/login', state: state ?? null }]}>{children}</MemoryRouter>
    );
    const { result } = renderHook(() => useAdminLoginPage(), { wrapper });
    await waitFor(() => { expect(result.current.redirectTo).toBe('/admin'); });
  });
});
