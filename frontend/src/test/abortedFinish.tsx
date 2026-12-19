import { act, render, screen, waitFor } from '@testing-library/react';
import type { ReactElement } from 'react';
import { MemoryRouter } from 'react-router';
import { expect, vi } from 'vitest';

import { PlayerProvider } from '@/context/PlayerContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { getPlayerSnapshot } from '@/services/participantService';
import { PLAYER_QUEUE } from '@/services/realtimeClient';
import { lastFakeClient } from '@/test/fakes/fakeRealtime';
import { aPlayerSnapshot, anAttempt, aStageProgress } from '@/test/playerBuilders';
import { aSession, aState, anEvent } from '@/test/uiKitBuilders';

/** The final standing of the pupil whose run the finish aborted. */
export const ABORTED_STANDING = { participantCount: 4, overallPosition: 4, qualityPosition: 4, speedPosition: 4 };

/** Shows whether the snapshot sync is running; the helper waits on it to know the buffered events were judged. */
function SyncProbe(): ReactElement {
  const { syncing } = useConnectionStatus();
  return <output data-testid="abort-sync">{syncing ? 'running' : 'idle'}</output>;
}

/**
 * Plays the interleaving of A46-1 under the real `PlayerProvider`: a pupil with a run in progress; `session.finished` (3);
 * while the refetch is pending, `attempt.finished` (stateVersion 9, `finalStanding: null`, read before the freeze) arrives;
 * the refetch answers version 9 with the final standing. The caller mocks `participantService` and `realtimeClient` (fake client).
 *
 * @param ui - what to render inside the provider
 */
export async function playAbortedFinish(ui: ReactElement): Promise<void> {
  const running = aPlayerSnapshot({
    version: 8,
    session: aSession(2),
    activeAttempt: { id: 'a1', stageNo: 1, attemptNo: 1, modelId: 'm1', stepNo: 0, state: aState({}, 0) },
  });
  const finished = aPlayerSnapshot({
    version: 9,
    stage: 3,
    session: { ...aSession(3), status: 'FINISHED', stage: 3 },
    stages: [],
    scores: { stages: [], overallScore: 0, finalStanding: ABORTED_STANDING },
  });
  let answer: (value: typeof finished) => void = () => undefined;
  vi.mocked(getPlayerSnapshot)
    .mockReset()
    .mockResolvedValueOnce(running)
    .mockResolvedValueOnce(running)
    .mockImplementationOnce(() => new Promise((resolve) => { answer = resolve; }));

  render(
    <MemoryRouter initialEntries={['/player/play']}>
      <PlayerProvider>
        {ui}
        <SyncProbe />
      </PlayerProvider>
    </MemoryRouter>,
  );
  await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
  const client = lastFakeClient();
  act(() => { client.setStatus('online'); });
  await waitFor(() => { expect(getPlayerSnapshot).toHaveBeenCalledTimes(2); });

  act(() => {
    client.emit(`/topic/session.${running.sessionId}`, anEvent('session.finished', 3, { session: finished.session, outcome: 'FINISHED' }));
  });
  await waitFor(() => { expect(getPlayerSnapshot).toHaveBeenCalledTimes(3); });
  act(() => {
    client.emit(
      PLAYER_QUEUE,
      anEvent('attempt.finished', 3, {
        participantId: running.participantId,
        stateVersion: 9,
        attempt: anAttempt({ id: 'a1', status: 'ABORTED' }),
        newBest: false,
        coinsEarned: 0,
        walletBalance: 100,
        stages: [aStageProgress(1, { attemptsUsed: 1 }), aStageProgress(2)],
        scores: { stages: [], overallScore: 0, finalStanding: null },
      }),
    );
  });
  // The sync judges the buffered `attempt.finished` right after the fetch answers and only then ends (`syncing` false).
  expect(screen.getByTestId('abort-sync')).toHaveTextContent('running');
  await act(() => {
    answer(finished);
    return Promise.resolve();
  });
  await waitFor(() => { expect(screen.getByTestId('abort-sync')).toHaveTextContent('idle'); });
}
