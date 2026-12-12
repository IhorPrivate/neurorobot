import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { listAttempts } from '@/services/attemptService';
import { completeStage, getPlayerSnapshot } from '@/services/participantService';
import { aPlayerSnapshot, aStageProgress, renderPlayerApp, renderWithPlayer } from '@/test/playerBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import type { PlayerSnapshot } from '@/types';

import { StageCompleteControl } from './StageCompleteControl';

vi.mock('@/services/participantService');
vi.mock('@/services/attemptService');
vi.mock('@/services/modelService');
vi.mock('@/services/trainingService');
vi.mock('@/services/walletService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const T = SHELL_TEXTS.STAGE_COMPLETE;

/** Stage 1 OPEN with one scored attempt whose best is 70 (quality 80, speed 60). */
function attempted(): PlayerSnapshot {
  return aPlayerSnapshot({
    attemptsUsed: 1,
    stages: [aStageProgress(1, { attemptsUsed: 1 }), aStageProgress(2)],
    scores: { stages: [{ stageNo: 1, attemptId: 'a1', attemptNo: 1, quality: 80, speed: 60, combined: 70, simulatedTicks: 12 }], overallScore: 35, finalStanding: null },
  });
}

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(listAttempts).mockResolvedValue({ items: [] });
});

describe('StageCompleteControl', () => {
  // Red when the confirm step is skipped: one stray tap would end the level for good.
  it('T45 is hidden before the first attempt; asks to confirm, then completeStage({ stage: 1 }); after the refetch the waiting view with the best score shows', async () => {
    const user = userEvent.setup();
    const before = renderWithPlayer(<StageCompleteControl />);
    expect(screen.queryByRole('button', { name: T.ASK })).not.toBeInTheDocument();
    before.unmount();

    const waiting = aPlayerSnapshot({
      ...attempted(),
      version: 8,
      participant: { ...attempted().participant, status: 'WAITING' },
      stages: [aStageProgress(1, { status: 'WAITING', attemptsUsed: 1 }), aStageProgress(2)],
    });
    let server = attempted();
    vi.mocked(getPlayerSnapshot).mockImplementation(() => Promise.resolve(server));
    vi.mocked(completeStage).mockImplementation(() => {
      server = waiting;
      return Promise.resolve({ stateVersion: 8, participant: waiting.participant, stages: waiting.stages });
    });
    renderPlayerApp('/player/play');

    await user.click(await screen.findByRole('button', { name: T.ASK }));
    expect(screen.getByText(T.WARNING)).toBeVisible();
    expect(completeStage).not.toHaveBeenCalled();
    await user.click(screen.getByRole('button', { name: T.CONFIRM }));

    await waitFor(() => {
      expect(completeStage).toHaveBeenCalledTimes(1);
    });
    expect(vi.mocked(completeStage).mock.calls[0]?.[0]).toMatchObject({ stage: 1, expectedStateVersion: 7 });
    expect(await screen.findByRole('heading', { name: SHELL_TEXTS.WAITING.HEADING })).toBeVisible();
    expect(screen.getByText('70,0')).toBeVisible();
    expect(screen.queryByRole('button', { name: T.ASK })).not.toBeInTheDocument();
    await waitFor(() => {
      expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
    });
  });
});
