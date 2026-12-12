import { act, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { type RenderWithPlayerOptions, aPlayerSnapshot, aStageProgress, anAttempt, renderWithPlayer } from '@/test/playerBuilders';
import { aState } from '@/test/uiKitBuilders';
import * as attemptService from '@/services/attemptService';

import { type UseAttemptRunResult, useAttemptRun } from './useAttemptRun';

vi.mock('@/services/attemptService');

function renderRun(options?: RenderWithPlayerOptions): ReturnType<typeof renderWithPlayer> & { out: { current: UseAttemptRunResult | null } } {
  const out: { current: UseAttemptRunResult | null } = { current: null };
  function Probe(): null {
    out.current = useAttemptRun();
    return null;
  }
  return Object.assign(renderWithPlayer(<Probe />, options), { out });
}

describe('useAttemptRun', () => {
  // Red when the answer is not turned into `activeAttempt`, the envelope lacks the snapshot version,
  // or `attemptsLeft` reads the attempts of stage 1 whatever the current stage is.
  it('T50 useAttemptRun: start sends the command, patches activeAttempt from the answer; attemptsLeft from the current stage', async () => {
    const attempt = anAttempt({ id: 'att-2', stageNo: 2, attemptNo: 2, status: 'RUNNING', endReason: null });
    const initialState = aState({}, 0);
    vi.mocked(attemptService.startAttempt).mockResolvedValueOnce({ stateVersion: 8, attempt, initialState, tickIntervalMs: 400 });
    const snapshot = aPlayerSnapshot({
      stage: 2,
      attemptsUsed: 1,
      stages: [aStageProgress(1, { status: 'CLOSED', attemptsUsed: 3 }), aStageProgress(2, { status: 'OPEN', attemptsUsed: 1 })],
    });
    const view = renderRun({ snapshot });
    expect(view.out.current?.attemptsLeft).toBe(2);

    await act(async () => {
      await view.out.current?.start();
    });

    expect(attemptService.startAttempt).toHaveBeenCalledTimes(1);
    expect(attemptService.startAttempt).toHaveBeenCalledWith({ commandId: expect.stringMatching(/^[0-9a-f-]{36}$/) as unknown, expectedStateVersion: 7 });
    expect(view.dispatch).toHaveBeenCalledWith({
      type: 'state/patched',
      stateVersion: 8,
      patch: { activeAttempt: { id: 'att-2', stageNo: 2, attemptNo: 2, modelId: attempt.modelId, stepNo: 0, state: initialState } },
    });
    expect(view.noteVersions).toHaveBeenCalledWith({ stateVersion: 8 });
    await waitFor(() => {
      expect(view.resync).toHaveBeenCalledTimes(1);
      expect(view.out.current?.pending).toBe(false);
    });
  });
});
