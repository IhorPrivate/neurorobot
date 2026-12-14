import { act, render, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { ConnectionProvider, type ConnectionContextValue } from '@/context/ConnectionContext';
import { PlayerContext, type PlayerContextValue } from '@/context/PlayerContext';
import { WorldProvider } from '@/context/WorldContext';
import { PROBLEM_TEXTS } from '@/constants/playerTexts';
import * as attemptService from '@/services/attemptService';
import { aPlayerSnapshot, aProblem, aStageProgress } from '@/test/playerBuilders';
import { aState } from '@/test/uiKitBuilders';
import type { PlayerSnapshot } from '@/types';
import type { LiveAttempt } from '@/utils/playerReducer';

import { type UseAttemptStartResult, useAttemptStart } from './useAttemptStart';

vi.mock('@/services/attemptService');

function renderStart(snapshot: PlayerSnapshot, liveAttempt: LiveAttempt | null = null): { out: { current: UseAttemptStartResult | null }; unmount: () => void } {
  const out: { current: UseAttemptStartResult | null } = { current: null };
  function Probe(): null {
    out.current = useAttemptStart();
    return null;
  }
  const player: PlayerContextValue = { snapshot, liveAttempt, liveTraining: null, loading: false, error: null, dispatch: vi.fn(), refresh: () => Promise.resolve() };
  const connection: ConnectionContextValue = { status: 'online', syncing: false, lastSyncAt: null, resync: () => Promise.resolve(), noteVersions: vi.fn() };
  const view = render(
    <MemoryRouter>
      <ConnectionProvider value={connection}>
        <PlayerContext value={player}>
          <WorldProvider world={snapshot.world}>
            <Probe />
          </WorldProvider>
        </PlayerContext>
      </ConnectionProvider>
    </MemoryRouter>,
  );
  return { out, unmount: view.unmount };
}

function live(stageNo: number, result: LiveAttempt['result']): LiveAttempt {
  return { attemptId: 'a1', stageNo, attemptNo: 1, tickIntervalMs: 400, steps: [], state: aState({}, 0), result };
}

describe('useAttemptStart', () => {
  // Red when the running check ignores the stage of the live attempt, or the label does not carry the attempts left.
  it('T138 useAttemptStart: label with the attempts left; RUNNING only for a live attempt of the current stage that has no result; a refusal lands in message', async () => {
    const snapshot = aPlayerSnapshot({ stage: 2, stages: [aStageProgress(1, { status: 'CLOSED', attemptsUsed: 3 }), aStageProgress(2, { status: 'OPEN', attemptsUsed: 1 })] });
    const idle = renderStart(snapshot);
    expect(idle.out.current?.label).toBe(T.ATTEMPT.START_LEFT(2));
    expect(idle.out.current?.disabledReason).toBeNull();
    idle.unmount();

    const running = renderStart(snapshot, live(2, null));
    expect(running.out.current?.disabledReason).toBe(T.ATTEMPT.RUNNING);
    running.unmount();

    const otherStage = renderStart(snapshot, live(1, null));
    expect(otherStage.out.current?.disabledReason).toBeNull();
    otherStage.unmount();

    vi.mocked(attemptService.startAttempt).mockRejectedValueOnce(aProblem(422, 'ATTEMPT_LIMIT_REACHED'));
    const refused = renderStart(snapshot);
    act(() => {
      refused.out.current?.onClick();
    });
    await waitFor(() => {
      expect(refused.out.current?.message).toBe(PROBLEM_TEXTS.ATTEMPT_LIMIT_REACHED);
    });
  });
});
