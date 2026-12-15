import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { getLeaderboard, getScreenSession } from '@/services/screenService';
import { aProblem, aLongBoard, aScreenSession, SESSION_ID } from '@/test/screenBuilders';
import { anEvent, aSession } from '@/test/uiKitBuilders';
import type { SnapshotVersions } from '@/hooks/useSnapshotSync';

import { useScreenBoard } from './useScreenBoard';

vi.mock('@/services/screenService');

const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
  <MemoryRouter initialEntries={[`/screen/${SESSION_ID}`]}>{children}</MemoryRouter>
);

/** Renders the hook with a valid cookie (the probe of the exchange answers 200) and returns it authorised. */
async function renderAuthorised() {
  const view = renderHook(() => useScreenBoard(SESSION_ID), { wrapper });
  await waitFor(() => { expect(view.result.current.authorised).toBe(true); });
  return view;
}

beforeEach(() => {
  vi.mocked(getScreenSession).mockResolvedValue(aScreenSession('ACTIVE', { session: { version: 5 } }));
  vi.mocked(getLeaderboard).mockResolvedValue(aLongBoard(3, { version: 4 }));
});

describe('useScreenBoard', () => {
  // Red when a failed leaderboard rejects the whole fetch.
  it('T19 fetchSnapshot stores both, returns the counters; a 501 leaderboard leaves the screen and a null board', async () => {
    const { result } = await renderAuthorised();
    let versions: SnapshotVersions | undefined;
    await act(async () => { versions = await result.current.sync.fetchSnapshot(); });
    expect(versions).toEqual({ sessionVersion: 5, stateVersion: null, leaderboardVersion: 4 });
    expect(result.current.screen?.session.version).toBe(5);
    expect(result.current.leaderboard?.version).toBe(4);

    const fresh = await renderAuthorised();
    vi.mocked(getLeaderboard).mockRejectedValue(aProblem(501, 'INTERNAL_ERROR'));
    await act(async () => { versions = await fresh.result.current.sync.fetchSnapshot(); });
    expect(versions).toEqual({ sessionVersion: 5, stateVersion: null, leaderboardVersion: null });
    expect(fresh.result.current.screen).not.toBeNull();
    expect(fresh.result.current.leaderboard).toBeNull();
  });

  // Red when the error is rethrown without being recorded.
  it.each([
    ['session GET 401', () => vi.mocked(getScreenSession), 401, 'UNAUTHENTICATED'],
    ['leaderboard GET 403', () => vi.mocked(getLeaderboard), 403, 'FORBIDDEN'],
  ] as const)('T20 %s: fetchSnapshot rejects and the access is lost', async (_name, target, status, code) => {
    const { result } = await renderAuthorised();
    target().mockRejectedValue(aProblem(status, code));

    await act(async () => {
      await expect(result.current.sync.fetchSnapshot()).rejects.toMatchObject({ status });
    });

    expect(result.current.authorised).toBe(false);
    expect(result.current.error?.status).toBe(status);
  });

  // Red when the screen topic is missing or session events do not reach the state.
  it('T21 applyEvent handles session.paused and leaderboard.updated; destinations and sync options', async () => {
    const { result } = await renderAuthorised();
    await act(async () => { await result.current.sync.fetchSnapshot(); });

    act(() => {
      result.current.sync.applyEvent(anEvent('session.paused', 6, { session: { ...aSession(6), paused: true, pauseMessage: 'Смотрим' } }));
    });
    expect(result.current.screen?.session).toMatchObject({ paused: true, pauseMessage: 'Смотрим' });

    const board = aLongBoard(2, { version: 9 });
    act(() => {
      result.current.sync.applyEvent(anEvent('leaderboard.updated', 6, board));
    });
    expect(result.current.leaderboard).toEqual(board);
    expect(result.current.destinations).toEqual([`/topic/session.${SESSION_ID}`, `/topic/screen.${SESSION_ID}`]);
    expect(result.current.sync.refetchOnSessionEvent).toBe(true);
  });

  // Red when every failure is recorded as a lost access.
  it('T44 a 503 on the session GET rejects the fetch, keeps the access and the held screen', async () => {
    const { result } = await renderAuthorised();
    await act(async () => { await result.current.sync.fetchSnapshot(); });
    const held = result.current.screen;
    vi.mocked(getScreenSession).mockRejectedValue(aProblem(503, 'INTERNAL_ERROR'));

    await act(async () => {
      await expect(result.current.sync.fetchSnapshot()).rejects.toMatchObject({ status: 503 });
    });

    expect(result.current.authorised).toBe(true);
    expect(result.current.error).toBeNull();
    expect(result.current.screen).toBe(held);
  });

  // Red when an event the projector does not use changes the state.
  it('T45 applyEvent ignores participant.status', async () => {
    const { result } = await renderAuthorised();
    await act(async () => { await result.current.sync.fetchSnapshot(); });
    const { screen, leaderboard } = result.current;

    act(() => {
      result.current.sync.applyEvent(anEvent('participant.status', 6));
    });

    expect(result.current.screen).toBe(screen);
    expect(result.current.leaderboard).toBe(leaderboard);
  });

  // Red when the refusal is decided without the REST read (a dead server would trip it), the threshold is 1 or 2,
  // the count is not reset by an open, or the REST read is remembered across an open.
  describe('CT-14 socket refused for authentication', () => {
    const fail = async (result: { current: { onFailedOpens: (n: number) => void } }, count: number): Promise<void> => {
      await act(async () => {
        result.current.onFailedOpens(count);
        await Promise.resolve();
      });
    };

    it('three failed opens with a REST read that answered make the access lost: UNAUTHENTICATED, not authorised', async () => {
      const { result } = await renderAuthorised();

      await fail(result, 1);
      await fail(result, 2);
      expect(result.current.authorised).toBe(true);
      await fail(result, 3);

      expect(result.current.authorised).toBe(false);
      expect(result.current.error?.code).toBe('UNAUTHENTICATED');
    });

    it('failed opens while the REST read fails too (server or network down) change nothing', async () => {
      const { result } = await renderAuthorised();
      vi.mocked(getScreenSession).mockRejectedValue(aProblem(503, 'INTERNAL_ERROR'));

      await fail(result, 1);
      await fail(result, 2);
      await fail(result, 3);
      await fail(result, 4);

      expect(result.current.authorised).toBe(true);
      expect(result.current.error).toBeNull();
    });

    it('two failures, an open, two failures: nothing changes; a read that answered before the open is not reused after it', async () => {
      const { result } = await renderAuthorised();

      await fail(result, 1);
      await fail(result, 2);
      await fail(result, 0);
      await fail(result, 1);
      await fail(result, 2);
      expect(result.current.authorised).toBe(true);

      await fail(result, 0);
      vi.mocked(getScreenSession).mockRejectedValue(aProblem(503, 'INTERNAL_ERROR'));
      await fail(result, 1);
      await fail(result, 2);
      await fail(result, 3);
      expect(result.current.authorised).toBe(true);
      expect(result.current.error).toBeNull();
    });

    it('a valid cookie: opens (count 0) leave the access untouched', async () => {
      const { result } = await renderAuthorised();

      await fail(result, 0);
      await fail(result, 0);

      expect(result.current.authorised).toBe(true);
      expect(result.current.error).toBeNull();
    });
  });
});
