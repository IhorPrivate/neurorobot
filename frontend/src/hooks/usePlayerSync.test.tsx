import { renderHook, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { type PlayerContextValue, usePlayerContext } from '@/context/PlayerContext';
import { getAttemptReplay } from '@/services/attemptService';
import { getModel } from '@/services/modelService';
import { getPlayerSnapshot } from '@/services/participantService';
import { ABORTED_STANDING, playAbortedFinish } from '@/test/abortedFinish';
import { aModel, aPlayerSnapshot } from '@/test/playerBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aScene, aSession, aState, aStep, anEvent } from '@/test/uiKitBuilders';
import type { AttemptReplay } from '@/types';

import { usePlayerSync } from './usePlayerSync';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/participantService');
vi.mock('@/services/modelService');
vi.mock('@/services/attemptService');

const dispatch = vi.fn<PlayerContextValue['dispatch']>();

/** The value of `usePlayerSnapshot` that the hook under test reads. */
function player(snapshot: PlayerContextValue['snapshot'], liveAttempt: PlayerContextValue['liveAttempt'] = null): PlayerContextValue {
  return { snapshot, liveAttempt, liveTraining: null, loading: false, error: null, dispatch, refresh: () => Promise.resolve() };
}

/** A replay of `count` steps of attempt `id`. */
function replayOf(id: string, count: number): AttemptReplay {
  const model = aModel();
  return {
    attempt: { ...aPlayerSnapshot().scores, id, stageNo: 1, attemptNo: 2 } as unknown as AttemptReplay['attempt'],
    model,
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    environmentSeed: 1,
    environmentDigest: 'd',
    tickIntervalMs: 400,
    theoreticalMinTicks: 8,
    scene: { ...aScene() },
    initialState: aState(),
    steps: Array.from({ length: count }, (_v, i) => aStep({ stepNo: i + 1 })),
  };
}

beforeEach(() => {
  resetFakeRealtime();
  dispatch.mockReset();
});

describe('usePlayerSync', () => {
  // Red when the destinations array is rebuilt on every render: the socket would resubscribe each time.
  it('T19 has no role before a snapshot; then role player, the destinations /topic/session.{id} and /user/queue/player, the same array identity across renders', () => {
    const snapshot = aPlayerSnapshot();
    const { result, rerender } = renderHook(({ value }) => usePlayerSync(value), { initialProps: { value: player(null) } });
    expect(result.current.role).toBeUndefined();
    expect(result.current.destinations).toEqual([]);
    expect(result.current.sync).toBeUndefined();

    rerender({ value: player(snapshot) });
    const first = result.current;
    expect(first.role).toBe('player');
    expect(first.destinations).toEqual([`/topic/session.${snapshot.sessionId}`, '/user/queue/player']);
    expect(first.sync).toBeDefined();

    rerender({ value: player({ ...snapshot, walletBalance: 5 }) });
    expect(result.current.destinations).toBe(first.destinations);
    expect(result.current.sync).toBe(first.sync);
  });

  // Red when `fetchSnapshot` reports `stateVersion: null`: the gap rule then never judges the player's own commands.
  it('T20 fetchSnapshot dispatches the snapshot and returns the three versions; applyEvent dispatches the mapped action', async () => {
    const fetched = aPlayerSnapshot({ version: 12, session: { ...aSession(9), stage: 1 } });
    vi.mocked(getPlayerSnapshot).mockResolvedValue(fetched);
    const { result } = renderHook(() => usePlayerSync(player(aPlayerSnapshot())));

    const versions = await result.current.sync?.fetchSnapshot();

    expect(versions).toEqual({ sessionVersion: 9, stateVersion: 12, leaderboardVersion: null });
    expect(dispatch).toHaveBeenCalledWith({ type: 'snapshot/loaded', snapshot: fetched });

    const paused = { ...aSession(10), paused: true };
    result.current.sync?.applyEvent(anEvent('session.paused', 10, { session: paused }));
    expect(dispatch).toHaveBeenLastCalledWith({ type: 'session/changed', session: paused });
  });

  // Red when the id comparison is skipped: every model.updated would cost a GET /player/model, even for our own edit.
  it('T21 model.updated with a new modelId fetches getModel() and patches currentModel; the same id fetches nothing', async () => {
    const snapshot = aPlayerSnapshot();
    const fresh = aModel({ id: 'new-model', revision: 2 });
    vi.mocked(getModel).mockResolvedValue(fresh);
    const { result } = renderHook(() => usePlayerSync(player(snapshot)));

    result.current.sync?.applyEvent(anEvent('model.updated', 6, { modelId: 'new-model', stateVersion: 9 }));
    await waitFor(() => {
      expect(dispatch).toHaveBeenCalledWith({ type: 'state/patched', stateVersion: 9, patch: { currentModel: fresh } });
    });
    expect(getModel).toHaveBeenCalledTimes(1);

    vi.mocked(getModel).mockClear();
    dispatch.mockClear();
    result.current.sync?.applyEvent(anEvent('model.updated', 7, { modelId: snapshot.currentModel.id, stateVersion: 10 }));
    await waitFor(() => {
      expect(dispatch).toHaveBeenCalledWith({ type: 'state/patched', stateVersion: 10, patch: {} });
    });
    expect(getModel).not.toHaveBeenCalled();
  });

  // Red when only the last step is dispatched: the map would jump and the step line would miss steps 1 and 2.
  it('T22 a snapshot with activeAttempt.stepNo 3 and no live steps loads the replay and dispatches steps 1-3; onStepGap(id) does the same', async () => {
    const running = aPlayerSnapshot({ activeAttempt: { id: 'a7', stageNo: 1, attemptNo: 2, modelId: 'm1', stepNo: 3, state: aState({}, 3) } });
    vi.mocked(getPlayerSnapshot).mockResolvedValue(running);
    vi.mocked(getAttemptReplay).mockResolvedValue(replayOf('a7', 3));
    const { result } = renderHook(() => usePlayerSync(player(aPlayerSnapshot())));
    const stepNumbers = (): number[] =>
      dispatch.mock.calls.flatMap(([action]) => (action.type === 'attempt/step' ? [action.data.step.stepNo] : []));

    await result.current.sync?.fetchSnapshot();

    expect(getAttemptReplay).toHaveBeenCalledWith('a7');
    expect(stepNumbers()).toEqual([1, 2, 3]);
    expect(dispatch.mock.calls.map(([action]) => action).find((action) => action.type === 'attempt/step')).toMatchObject({ type: 'attempt/step', data: { attemptId: 'a7', stageNo: 1, attemptNo: 2 } });

    dispatch.mockClear();
    result.current.sync?.onStepGap?.('a7');
    await waitFor(() => {
      expect(stepNumbers()).toEqual([1, 2, 3]);
    });
  });

  // Red when a failed replay or model read rejects: the sync (or an unhandled rejection) would fail the whole page.
  it('T88 an attempt.step beyond the live steps loads the replay, one in order does not; a failed replay or model read never fails the sync or the event', async () => {
    const live = { attemptId: 'a7', stageNo: 1, attemptNo: 1, tickIntervalMs: 400, steps: [aStep({ stepNo: 1 })], state: aState(), result: null };
    vi.mocked(getAttemptReplay).mockResolvedValue(replayOf('a7', 4));
    const { result } = renderHook(() => usePlayerSync(player(aPlayerSnapshot(), live)));
    const stepEvent = (stepNo: number) => anEvent('attempt.step', 6, { attemptId: 'a7', step: aStep({ stepNo }) });

    result.current.sync?.applyEvent(stepEvent(2));
    expect(getAttemptReplay).not.toHaveBeenCalled();
    expect(dispatch).toHaveBeenCalledTimes(1);
    result.current.sync?.applyEvent(stepEvent(4));
    await waitFor(() => {
      expect(getAttemptReplay).toHaveBeenCalledWith('a7');
    });
    const other = renderHook(() => usePlayerSync(player(aPlayerSnapshot(), live)));
    other.result.current.sync?.applyEvent(anEvent('attempt.step', 6, { attemptId: 'another', step: aStep({ stepNo: 3 }) }));
    await waitFor(() => {
      expect(getAttemptReplay).toHaveBeenCalledWith('another');
    });

    vi.mocked(getAttemptReplay).mockRejectedValue(new Error('Network Error'));
    vi.mocked(getModel).mockRejectedValue(new Error('Network Error'));
    vi.mocked(getPlayerSnapshot).mockResolvedValue(aPlayerSnapshot({ version: 12, activeAttempt: { id: 'a7', stageNo: 1, attemptNo: 1, modelId: 'm', stepNo: 3, state: aState() } }));
    const plain = renderHook(() => usePlayerSync(player(aPlayerSnapshot())));
    await expect(plain.result.current.sync?.fetchSnapshot()).resolves.toMatchObject({ stateVersion: 12 });
    plain.result.current.sync?.onStepGap?.('a7');
    plain.result.current.sync?.applyEvent(anEvent('model.updated', 6, { modelId: 'newer', stateVersion: 13 }));
    await waitFor(() => {
      expect(getModel).toHaveBeenCalled();
    });
    expect(dispatch).not.toHaveBeenCalledWith(expect.objectContaining({ type: 'state/patched' }));
  });

  // Red when a null action is dispatched for an event that is not for a player.
  it('T89 participant.status and leaderboard.updated dispatch nothing; a step gap without a snapshot dispatches nothing', async () => {
    const { result } = renderHook(() => usePlayerSync(player(aPlayerSnapshot())));

    result.current.sync?.applyEvent(anEvent('participant.status', 6));
    result.current.sync?.applyEvent(anEvent('leaderboard.updated', 6));
    expect(dispatch).not.toHaveBeenCalled();

    vi.mocked(getAttemptReplay).mockResolvedValue(replayOf('a7', 2));
    const early = renderHook(() => usePlayerSync({ ...player(null), snapshot: null }));
    // the sync object exists only with a session; take the one of a loaded player, then lose the snapshot
    const loaded = renderHook(({ value }) => usePlayerSync(value), { initialProps: { value: player(aPlayerSnapshot()) } });
    const sync = loaded.result.current.sync;
    loaded.rerender({ value: player(null) });
    sync?.onStepGap?.('a7');
    await waitFor(() => {
      expect(getAttemptReplay).toHaveBeenCalledWith('a7');
    });
    await Promise.resolve();
    expect(early.result.current.sync).toBeUndefined();
    expect(dispatch).not.toHaveBeenCalled();
  });

  // Red when `onFinished` lays the abort payload (read before the final freeze) over the refetched snapshot of the same version.
  it('S-A46 session.finished, then attempt.finished buffered during the refetch, then the snapshot with the final standing: the context keeps finalStanding', async () => {
    function Probe(): null {
      probed.current = usePlayerContext().snapshot;
      return null;
    }
    const probed: { current: PlayerContextValue['snapshot'] } = { current: null };

    await playAbortedFinish(<Probe />);

    expect(probed.current).not.toBeNull();
    expect(probed.current?.version).toBe(9);
    expect(probed.current?.scores.finalStanding).toEqual(ABORTED_STANDING);
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
