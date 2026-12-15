import { describe, expect, it } from 'vitest';

import { aRow, aStageProgress, anAnalytics } from '@/test/adminBuilders';

import { hasActivity, liveAnalytics } from './adminAnalytics';

const score = (stageNo: number) => ({ stageNo, attemptId: 'a', attemptNo: 1, quality: 1, speed: 1, combined: 1, simulatedTicks: 1 });

describe('liveAnalytics', () => {
  // Red when the server's counts are returned instead of the counts of the rows.
  it('T17 presence, ready, waiting and stage-success counts come from the rows; totals from the server', () => {
    const participants = [
      aRow('A', { stageScores: [score(1)], stage: 2, stages: [aStageProgress(2, { status: 'WAITING' })] }),
      aRow('B', { stageScores: [score(1), score(2)] }),
      aRow('C', { participant: { ...aRow('C').participant, online: false, status: 'READY' } }),
    ];
    const server = anAnalytics({ participantCount: 99, onlineCount: 99, readyCount: 99, waitingCount: 99, stage1SuccessCount: 99, stage2SuccessCount: 99, attemptsTotal: 17, collisionsTotal: 4 });

    expect(liveAnalytics({ participants, analytics: server })).toMatchObject({
      participantCount: 3,
      onlineCount: 2,
      readyCount: 1,
      waitingCount: 1,
      stage1SuccessCount: 2,
      stage2SuccessCount: 1,
      attemptsTotal: 17,
      collisionsTotal: 4,
    });
  });

  it('T17b hasActivity is true for an attempt, a job or a strategy and false for none', () => {
    expect(hasActivity(anAnalytics())).toBe(false);
    expect(hasActivity(anAnalytics({ attemptsTotal: 1 }))).toBe(true);
    expect(hasActivity(anAnalytics({ trainingJobsCompleted: 1 }))).toBe(true);
    expect(hasActivity(anAnalytics({ strategyCounts: { EXPLORER: 0, CAUTIOUS: 1, REWARD_SEEKER: 0 } }))).toBe(true);
  });
});
