import { act, renderHook, waitFor } from '@testing-library/react';
import { type ReactElement, type ReactNode, useCallback, useMemo, useState } from 'react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { AdminContext, type AdminAction, type AdminContextValue } from '@/context/AdminContext';
import { AdminScopeContext } from '@/context/AdminScopeContext';
import { ConnectionProvider } from '@/context/ConnectionContext';
import { getAdminMe } from '@/services/authService';
import { aMe } from '@/test/adminBuilders';
import { aConnection, anAdminContext, aScope, deferred } from '@/test/renderAdmin';
import { SOCKET_FALLBACK_MS } from '@/constants/admin';
import { aProblem } from '@/test/adminBuilders';
import type { ConnectionStatus } from '@/types/network';

import { useAdminFrame } from './useAdminFrame';

vi.mock('@/services/authService');

/** The status the connection reports; the test changes it and re-renders. */
let status: ConnectionStatus = 'online';
const logout = vi.fn(() => Promise.resolve());

/** Real handling of `me/loaded`, as the reducer of the admin tree does it: the other actions are not needed here. */
function Wrapper({ children }: { children: ReactNode }): ReactElement {
  const [admin, setAdmin] = useState<AdminContextValue['admin']>(aMe());
  const dispatch = useCallback((action: AdminAction): void => {
    if (action.type === 'me/loaded') setAdmin(action.admin);
  }, []);
  const context = useMemo(() => anAdminContext({ admin, dispatch }), [admin, dispatch]);
  const scope = useMemo(() => aScope().value, []);
  return (
    <MemoryRouter>
      <AdminContext value={context}>
        <AdminScopeContext value={scope}>
          <ConnectionProvider value={aConnection({ status })}>{children}</ConnectionProvider>
        </AdminScopeContext>
      </AdminContext>
    </MemoryRouter>
  );
}

beforeEach(() => {
  status = 'online';
  vi.mocked(getAdminMe).mockResolvedValue(aMe());
});

describe('useAdminFrame, the check of the teacher after a refused socket', () => {
  // Red when the effect is removed (nothing asks the server), or runs on every render while reconnecting.
  it('CT-11 turning to reconnecting calls getAdminMe once; more renders while reconnecting call nothing more', async () => {
    const view = renderHook(() => useAdminFrame(logout), { wrapper: Wrapper });
    expect(getAdminMe).not.toHaveBeenCalled();

    status = 'reconnecting';
    view.rerender();
    await waitFor(() => { expect(getAdminMe).toHaveBeenCalledTimes(1); });
    view.rerender();
    view.rerender();

    expect(getAdminMe).toHaveBeenCalledTimes(1);
    expect(view.result.current.unauthorised).toBe(false);
  });

  // Red when a 401 is not turned into `me/loaded` null (the teacher stays on a dead page), or any failure signs out.
  it('CT-11 a 401 answer signs the teacher out; a 200 answer or a network error leaves the teacher signed in', async () => {
    vi.mocked(getAdminMe).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    const refused = renderHook(() => useAdminFrame(logout), { wrapper: Wrapper });
    status = 'reconnecting';
    refused.rerender();
    await waitFor(() => { expect(refused.result.current.unauthorised).toBe(true); });

    vi.mocked(getAdminMe).mockRejectedValue(new Error('Network Error'));
    const offline = renderHook(() => useAdminFrame(logout), { wrapper: Wrapper });
    await waitFor(() => { expect(getAdminMe).toHaveBeenCalledTimes(2); });
    await act(async () => { await Promise.resolve(); });
    expect(offline.result.current.unauthorised).toBe(false);

    vi.mocked(getAdminMe).mockResolvedValue(aMe());
    const fine = renderHook(() => useAdminFrame(logout), { wrapper: Wrapper });
    await waitFor(() => { expect(getAdminMe).toHaveBeenCalledTimes(3); });
    await act(async () => { await Promise.resolve(); });
    expect(fine.result.current.unauthorised).toBe(false);
  });

  // Red when the effect runs for a status other than reconnecting.
  it.each(['connecting', 'online', 'offline', 'idle'] as const)('CT-11 the status %s calls nothing', async (next) => {
    status = next;
    const view = renderHook(() => useAdminFrame(logout), { wrapper: Wrapper });
    view.rerender();
    await act(async () => { await Promise.resolve(); });

    expect(getAdminMe).not.toHaveBeenCalled();
  });
});

describe('useAdminFrame, the check is asked again while no answer comes (CT-15)', () => {
  const network = (): Error => new Error('Network Error');
  const wait = async (ms: number): Promise<void> => {
    await act(async () => {
      await vi.advanceTimersByTimeAsync(ms);
    });
  };
  const reconnecting = () => {
    status = 'reconnecting';
    return renderHook(() => useAdminFrame(logout), { wrapper: Wrapper });
  };

  beforeEach(() => {
    vi.useFakeTimers();
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  // Red when the repeat is dropped (one call only): the teacher whose first check got no answer is never signed out.
  it('CT-15 a call without an answer is asked again every SOCKET_FALLBACK_MS; a 401 on a repeat signs the teacher out', async () => {
    vi.mocked(getAdminMe).mockRejectedValueOnce(network()).mockRejectedValueOnce(network()).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    const view = reconnecting();
    await wait(0);
    expect(getAdminMe).toHaveBeenCalledTimes(1);

    await wait(SOCKET_FALLBACK_MS - 1);
    expect(getAdminMe).toHaveBeenCalledTimes(1);
    await wait(1);
    expect(getAdminMe).toHaveBeenCalledTimes(2);
    expect(view.result.current.unauthorised).toBe(false);
    await wait(SOCKET_FALLBACK_MS);

    expect(getAdminMe).toHaveBeenCalledTimes(3);
    expect(view.result.current.unauthorised).toBe(true);
    await wait(SOCKET_FALLBACK_MS * 3);
    expect(getAdminMe).toHaveBeenCalledTimes(3);
  });

  // Red when the repeat goes on after an answer (a 200 or any ApiProblem such as 503).
  it.each([
    ['a 200', () => vi.mocked(getAdminMe).mockResolvedValue(aMe())],
    ['a 503 problem', () => vi.mocked(getAdminMe).mockRejectedValue(aProblem('INTERNAL_ERROR', 503))],
  ])('CT-15 %s stops the repeats', async (_name, answer) => {
    vi.mocked(getAdminMe).mockRejectedValueOnce(network());
    answer();
    const view = reconnecting();
    await wait(SOCKET_FALLBACK_MS);
    expect(getAdminMe).toHaveBeenCalledTimes(2);

    await wait(SOCKET_FALLBACK_MS * 4);

    expect(getAdminMe).toHaveBeenCalledTimes(2);
    expect(view.result.current.unauthorised).toBe(false);
  });

  // Red when the pending repeat survives a change of status.
  it('CT-15 turning to online while a repeat waits sends no more calls', async () => {
    vi.mocked(getAdminMe).mockRejectedValue(network());
    const view = reconnecting();
    await wait(0);

    status = 'online';
    view.rerender();
    await wait(SOCKET_FALLBACK_MS * 3);

    expect(getAdminMe).toHaveBeenCalledTimes(1);
  });

  // Red when the pending repeat survives unmount, or a call that ends after unmount schedules the next one (`!stopped` dropped).
  it('CT-15 unmounting while a repeat waits, or while a call is in flight, sends no more calls', async () => {
    vi.mocked(getAdminMe).mockRejectedValue(network());
    reconnecting().unmount();
    expect(getAdminMe).toHaveBeenCalledTimes(1);
    await wait(SOCKET_FALLBACK_MS * 3);
    expect(getAdminMe).toHaveBeenCalledTimes(1);

    vi.mocked(getAdminMe).mockClear();
    const inFlight = deferred<never>();
    vi.mocked(getAdminMe).mockReturnValue(inFlight.promise);
    const view = reconnecting();
    view.unmount();
    inFlight.reject(network());
    await wait(SOCKET_FALLBACK_MS * 3);

    expect(getAdminMe).toHaveBeenCalledTimes(1);
  });
});
