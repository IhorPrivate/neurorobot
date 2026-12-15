import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { useScreenKeepAlive } from '@/hooks/useScreenKeepAlive';
import { getLeaderboard, getScreenSession, openScreenAccess } from '@/services/screenService';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aLongBoard, aProblem, aScreenSession, SESSION_ID, TOKEN } from '@/test/screenBuilders';
import { anEvent, aSession } from '@/test/uiKitBuilders';

import { ScreenProvider, useScreenContext } from './ScreenContext';

vi.mock('@/services/screenService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
  <MemoryRouter initialEntries={[`/screen/${SESSION_ID}#token=${TOKEN}`]}>
    <ScreenProvider sessionId={SESSION_ID}>{children}</ScreenProvider>
  </MemoryRouter>
);

/** What a page under the provider sees, with the keep-alive of the projector page. */
function useTree() {
  useScreenKeepAlive();
  return { ctx: useScreenContext(), conn: useConnectionStatus() };
}

const topics = [`/topic/session.${SESSION_ID}`, `/topic/screen.${SESSION_ID}`] as const;

/** Exchange accepted, socket online, first fetch done. */
async function goOnline() {
  const view = renderHook(useTree, { wrapper });
  await waitFor(() => { expect(fakeClients).toHaveLength(1); });
  act(() => { lastFakeClient().setStatus('online'); });
  await waitFor(() => { expect(view.result.current.ctx.screen).not.toBeNull(); });
  return view;
}

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  resetFakeRealtime();
  vi.mocked(openScreenAccess).mockResolvedValue({} as never);
  vi.mocked(getScreenSession).mockResolvedValue(aScreenSession('ACTIVE', { session: { version: 5 } }));
  vi.mocked(getLeaderboard).mockResolvedValue(aLongBoard(3, { version: 4 }));
});
afterEach(() => {
  vi.useRealTimers();
});

describe('ScreenContext', () => {
  // Red when the live ConnectionProvider is mounted unconditionally.
  it('T24 throws outside the provider; while the POST is pending: not authorised, no screen, no realtime client', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    expect(() => renderHook(() => useScreenContext())).toThrow('useScreenContext must be used inside ScreenProvider');

    vi.mocked(openScreenAccess).mockReturnValue(new Promise(() => undefined));
    const { result } = renderHook(() => useScreenContext(), { wrapper });

    expect(result.current).toMatchObject({ authorised: false, screen: null });
    expect(fakeClients).toHaveLength(0);
  });

  // Red when no destinations are passed to the live provider.
  it('T25 after the exchange one screen client is subscribed before online; going online fetches and publishes', async () => {
    const { result } = renderHook(useTree, { wrapper });
    await waitFor(() => { expect(fakeClients).toHaveLength(1); });
    const client = lastFakeClient();
    expect(client.role).toBe('screen');
    expect(client.destinations().toSorted()).toEqual([...topics].toSorted());
    expect(getScreenSession).not.toHaveBeenCalled();

    act(() => { client.setStatus('online'); });

    await waitFor(() => { expect(result.current.ctx.leaderboard?.version).toBe(4); });
    expect(getScreenSession).toHaveBeenCalledTimes(1);
    expect(result.current.ctx.screen?.session.version).toBe(5);
    expect(fakeClients).toHaveLength(1);
  });

  // Red when a new client is created on every status change.
  it('T26 a plain reconnect keeps the access and the board, fetches again on online, one client', async () => {
    const { result } = await goOnline();
    expect(getLeaderboard).toHaveBeenCalledTimes(1);

    act(() => { lastFakeClient().setStatus('reconnecting'); });
    await waitFor(() => { expect(getLeaderboard).toHaveBeenCalledTimes(2); });
    expect(result.current.ctx).toMatchObject({ authorised: true, error: null });
    expect(result.current.ctx.leaderboard?.version).toBe(4);

    act(() => { lastFakeClient().setStatus('online'); });
    await waitFor(() => { expect(getLeaderboard).toHaveBeenCalledTimes(3); });
    expect(fakeClients).toHaveLength(1);
    expect(result.current.ctx.authorised).toBe(true);
  });

  // Red when the role stays screen after a fatal error.
  it('T27 rotation: the probe answers 401, the screen is logged out, the socket closes, no storm', async () => {
    const { result } = await goOnline();
    const client = lastFakeClient();
    vi.mocked(getScreenSession).mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));

    act(() => { client.setStatus('reconnecting'); });
    await waitFor(() => { expect(result.current.ctx.authorised).toBe(false); });
    expect(result.current.ctx.error?.code).toBe('UNAUTHENTICATED');
    expect(client.disconnectCalls).toBeGreaterThan(0);

    const calls = vi.mocked(getScreenSession).mock.calls.length;
    await act(() => vi.advanceTimersByTimeAsync(600_000));
    expect(getScreenSession).toHaveBeenCalledTimes(calls);
    expect(openScreenAccess).toHaveBeenCalledTimes(1);
    expect(fakeClients).toHaveLength(1);
  });

  // Red when the gap event is applied before the refetch answers (the held session must stay until then).
  it('T28 a session event two versions ahead refetches both GETs and shows the refetched session, not the event', async () => {
    const { result } = await goOnline();
    let answerFetch: (value: ReturnType<typeof aScreenSession>) => void = () => undefined;
    vi.mocked(getScreenSession).mockReturnValue(new Promise((resolve) => { answerFetch = resolve; }));

    act(() => {
      lastFakeClient().emit(topics[0], anEvent('session.paused', 7, { session: { ...aSession(7), paused: true, pauseMessage: 'Смотрим' } }));
    });

    await waitFor(() => { expect(getScreenSession).toHaveBeenCalledTimes(2); });
    expect(result.current.ctx.screen?.session).toMatchObject({ version: 5, paused: false });
    await act(async () => { answerFetch(aScreenSession('ACTIVE', { session: { version: 7, paused: true, pauseMessage: 'Смотрим' } })); await Promise.resolve(); });
    await waitFor(() => { expect(result.current.ctx.screen?.session).toMatchObject({ version: 7, pauseMessage: 'Смотрим' }); });
    expect(getLeaderboard).toHaveBeenCalledTimes(2);
  });

  // Red when a leaderboard version jump triggers a refetch.
  it('T29 leaderboard.updated three versions ahead replaces the rows with no GET', async () => {
    const { result } = await goOnline();
    const board = aLongBoard(2, { version: 7 });

    act(() => {
      lastFakeClient().emit(topics[1], anEvent('leaderboard.updated', 5, board));
    });

    await waitFor(() => { expect(result.current.ctx.leaderboard).toEqual(board); });
    expect(getScreenSession).toHaveBeenCalledTimes(1);
    expect(getLeaderboard).toHaveBeenCalledTimes(1);
  });

  // Red when the context does not pass the failed-open counter to the socket, or trips without the REST read.
  it('CT-14 three failed opens of the socket with REST answering make the access lost; the socket is removed', async () => {
    const { result } = await goOnline();
    const report = lastFakeClient().onFailedOpens;

    await act(async () => { report?.(1); await Promise.resolve(); });
    await act(async () => { report?.(2); await Promise.resolve(); });
    expect(result.current.ctx.authorised).toBe(true);
    await act(async () => { report?.(3); await Promise.resolve(); });

    expect(result.current.ctx.authorised).toBe(false);
    expect(result.current.ctx.error?.code).toBe('UNAUTHENTICATED');
  });
});
