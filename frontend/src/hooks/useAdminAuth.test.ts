import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { adminLogin, adminLogout, getAdminMe } from '@/services/authService';
import { aMe, aProblem } from '@/test/adminBuilders';
import { deferred } from '@/test/renderAdmin';

import { useAdminAuth } from './useAdminAuth';

vi.mock('@/services/authService', async (importOriginal) => ({
  ...(await importOriginal<Record<string, unknown>>()),
  getAdminMe: vi.fn(),
  adminLogin: vi.fn(),
  adminLogout: vi.fn(),
}));

describe('useAdminAuth identity check', () => {
  // Red when a 401 is stored as an error.
  it('T18 is checking until getAdminMe answers; 200 gives the admin, 401 none and no error, 500 an error', async () => {
    const answer = deferred<ReturnType<typeof aMe>>();
    vi.mocked(getAdminMe).mockReturnValueOnce(answer.promise);
    const first = renderHook(() => useAdminAuth());
    expect(first.result.current.checking).toBe(true);
    answer.resolve(aMe());
    await waitFor(() => { expect(first.result.current.checking).toBe(false); });
    expect(first.result.current.admin).toEqual(aMe());

    vi.mocked(getAdminMe).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    const second = renderHook(() => useAdminAuth());
    await waitFor(() => { expect(second.result.current.checking).toBe(false); });
    expect(second.result.current).toMatchObject({ admin: null, error: null });

    vi.mocked(getAdminMe).mockRejectedValueOnce(aProblem('INTERNAL_ERROR', 500));
    const third = renderHook(() => useAdminAuth());
    await waitFor(() => { expect(third.result.current.checking).toBe(false); });
    expect(third.result.current.admin).toBeNull();
    expect(third.result.current.error?.status).toBe(500);

    vi.mocked(getAdminMe).mockRejectedValueOnce(new Error('Network Error'));
    const fourth = renderHook(() => useAdminAuth());
    await waitFor(() => { expect(fourth.result.current.error?.status).toBe(0); });
  });

  // Red when an answer arriving after unmount is still applied (no crash, but the promise handlers must not run).
  it('T18b ignores an answer that arrives after unmount', async () => {
    const answer = deferred<ReturnType<typeof aMe>>();
    vi.mocked(getAdminMe).mockReturnValueOnce(answer.promise);
    const { result, unmount } = renderHook(() => useAdminAuth());
    unmount();
    answer.resolve(aMe());
    await Promise.resolve();
    expect(result.current.admin).toBeNull();
    expect(result.current.checking).toBe(true);

    const failure = deferred<never>();
    vi.mocked(getAdminMe).mockReturnValueOnce(failure.promise);
    const second = renderHook(() => useAdminAuth());
    second.unmount();
    failure.reject(aProblem('INTERNAL_ERROR', 500));
    await Promise.resolve();
    expect(second.result.current.error).toBeNull();
  });
});

describe('useAdminAuth login and logout', () => {
  const mounted = async () => {
    vi.mocked(getAdminMe).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    const hook = renderHook(() => useAdminAuth());
    await waitFor(() => { expect(hook.result.current.checking).toBe(false); });
    return hook;
  };

  it('T19 login success sets the admin; INVALID_CREDENTIALS sets the error, keeps admin null and resolves', async () => {
    const { result } = await mounted();
    vi.mocked(adminLogin).mockRejectedValueOnce(aProblem('INVALID_CREDENTIALS', 401));
    await act(() => result.current.login('teacher', 'wrong-pass'));
    expect(result.current.error?.code).toBe('INVALID_CREDENTIALS');
    expect(result.current.admin).toBeNull();

    vi.mocked(adminLogin).mockResolvedValueOnce(aMe());
    await act(() => result.current.login('teacher', 'right-pass'));
    expect(vi.mocked(adminLogin)).toHaveBeenLastCalledWith({ username: 'teacher', password: 'right-pass' });
    expect(result.current.admin).toEqual(aMe());
    expect(result.current.error).toBeNull();
  });

  // Red when the admin is kept after logout.
  it('T19b logout clears the admin, also when the server answers 401; another failure keeps it with an error', async () => {
    vi.mocked(getAdminMe).mockResolvedValueOnce(aMe());
    const { result } = renderHook(() => useAdminAuth());
    await waitFor(() => { expect(result.current.admin).not.toBeNull(); });

    vi.mocked(adminLogout).mockRejectedValueOnce(aProblem('INTERNAL_ERROR', 500));
    await act(() => result.current.logout());
    expect(result.current.admin).not.toBeNull();
    expect(result.current.error?.status).toBe(500);

    vi.mocked(adminLogout).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    await act(() => result.current.logout());
    expect(result.current.admin).toBeNull();

    vi.mocked(getAdminMe).mockResolvedValueOnce(aMe());
    const second = renderHook(() => useAdminAuth());
    await waitFor(() => { expect(second.result.current.admin).not.toBeNull(); });
    vi.mocked(adminLogout).mockResolvedValueOnce(undefined);
    await act(() => second.result.current.logout());
    expect(second.result.current.admin).toBeNull();
  });
});
