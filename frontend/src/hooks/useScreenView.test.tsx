import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ScreenProvider } from '@/context/ScreenContext';
import { getLeaderboard, getScreenSession, openScreenAccess } from '@/services/screenService';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { SCREEN_TEXTS } from '@/constants/screenTexts';
import { aLongBoard, aScreenSession, SESSION_ID, TOKEN } from '@/test/screenBuilders';
import type { SessionStatus } from '@/types';

import { useScreenView } from './useScreenView';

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

/** The view model of a session in `status` with a board of 20 rows. */
async function view(status: SessionStatus, stage?: number) {
  vi.mocked(getScreenSession).mockResolvedValue(aScreenSession(status, stage === undefined ? {} : { session: { stage } }));
  vi.mocked(getLeaderboard).mockResolvedValue(aLongBoard(20, { final: status === 'FINISHED', preliminary: status !== 'FINISHED' }));
  const rendered = renderHook(useScreenView, { wrapper });
  await waitFor(() => { expect(fakeClients).toHaveLength(1); });
  act(() => { lastFakeClient().setStatus('online'); });
  await waitFor(() => { expect(rendered.result.current.phase).not.toBe('connecting'); });
  return rendered;
}

const positions = (board: ReturnType<typeof useScreenView>['board']) => board?.overall.map((row) => row.position);

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  resetFakeRealtime();
  vi.mocked(openScreenAccess).mockResolvedValue({} as never);
});
afterEach(() => {
  vi.useRealTimers();
});

describe('useScreenView', () => {
  // Red when the final view pages by 10 (pageSize not 5), or when the header code is set outside ACTIVE.
  it('T47 pages of 5 while finished, of 10 while active; headerJoinCode only while active', async () => {
    const finished = await view('FINISHED');
    expect(positions(finished.result.current.board)).toEqual([1, 2, 3, 4, 5]);
    expect(finished.result.current.pageLabel).toBe('Сторінка 1 з 4');
    expect(finished.result.current.headerJoinCode).toBeNull();
    await act(() => vi.advanceTimersByTimeAsync(10_500));
    expect(positions(finished.result.current.board)).toEqual([6, 7, 8, 9, 10]);
    finished.unmount();
    resetFakeRealtime();

    const active = await view('ACTIVE');
    expect(positions(active.result.current.board)).toHaveLength(10);
    expect(active.result.current.pageLabel).toBe('Сторінка 1 з 2');
    expect(active.result.current.headerJoinCode).toBe('ABC234');
    active.unmount();
    resetFakeRealtime();

    const lobby = await view('LOBBY');
    expect(lobby.result.current.headerJoinCode).toBeNull();
    expect(lobby.result.current.joinCode).toBe('ABC234');
  });

  // Red when the hook passes the server URL on (`joinUrl: shown.joinUrl`) or shows it outside the lobby.
  it('J04 joinUrl is the server URL with lang=uk in the lobby and null otherwise', async () => {
    const lobby = await view('LOBBY');
    expect(lobby.result.current.joinUrl).toBe(`${aScreenSession('LOBBY').joinUrl}&lang=uk`);
    lobby.unmount();
    resetFakeRealtime();

    const active = await view('ACTIVE');
    expect(active.result.current.joinUrl).toBeNull();
  });

  // Red when the hook passes 'ACTIVE' as the status.
  it('C08 the header label follows the status: the level while active or cancelled, the final label with the levels run', async () => {
    const active = await view('ACTIVE', 5);
    expect(active.result.current.stageLabel).toBe(SCREEN_TEXTS.STAGES[5]);
    active.unmount();
    resetFakeRealtime();

    const finished = await view('FINISHED', 4);
    expect(finished.result.current.stageLabel).toBe(SCREEN_TEXTS.FINAL(3));
    finished.unmount();
    resetFakeRealtime();

    const cancelled = await view('CANCELLED', 2);
    expect(cancelled.result.current.stageLabel).toBe(SCREEN_TEXTS.STAGES[2]);
    expect(cancelled.result.current.notice).toBe(SCREEN_TEXTS.CANCELLED);
  });
});
