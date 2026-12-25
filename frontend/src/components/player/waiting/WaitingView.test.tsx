import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { SHELL_TEXTS, STAGE_TITLES } from '@/constants/playerTexts';
import { aLevelsSnapshot } from '@/test/levelsFixtures';
import { aPlayerSnapshot, aStageProgress, renderWithPlayer } from '@/test/playerBuilders';
import { aSession } from '@/test/uiKitBuilders';

import { WaitingView } from './WaitingView';

const T = SHELL_TEXTS.WAITING;
const score = (stageNo: number, combined: number) => ({ stageNo, attemptId: `a${String(stageNo)}`, attemptNo: 1, quality: combined, speed: combined, combined, simulatedTicks: 10 });

describe('WaitingView', () => {
  // Red when the best result of stage 1 is shown at stage 2 (the pupil would read the wrong level's score).
  it('T101 stage 2 shows its title and best, a pupil without a scored attempt sees the "no results yet" text, and without a model no graph is drawn', () => {
    const stage2 = aPlayerSnapshot({
      stage: 2,
      session: { ...aSession(6), stage: 2 },
      stages: [aStageProgress(1, { status: 'CLOSED' }), aStageProgress(2, { status: 'WAITING' })],
      scores: { stages: [score(1, 41), score(2, 88)], overallScore: 64.5, finalStanding: null },
    });
    const first = renderWithPlayer(<WaitingView />, { snapshot: stage2 });
    expect(screen.getByRole('heading', { name: `${T.BEST}: Тренер` })).toBeVisible();
    expect(screen.getAllByText('88,0')).toHaveLength(3);
    expect(screen.queryByText('41,0')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: T.NETWORK })).toBeVisible();
    first.unmount();

    const none = renderWithPlayer(<WaitingView />, { snapshot: { ...stage2, scores: { stages: [score(1, 41)], overallScore: 20, finalStanding: null } } });
    expect(screen.getByText(T.NO_BEST)).toBeVisible();
    none.unmount();

    renderWithPlayer(<WaitingView />, { snapshot: null });
    expect(screen.queryByRole('heading', { name: T.NETWORK })).not.toBeInTheDocument();
    expect(screen.getByText(T.NO_BEST)).toBeVisible();
  });

  // Red when the waiting view keeps the stage only for 1 and 2: no title and no best at level 4.
  it('C03 stage 4 shows the title of level 4 and its best, not that of level 2', () => {
    const base = aLevelsSnapshot(4);
    renderWithPlayer(<WaitingView />, {
      snapshot: {
        ...base,
        stages: base.stages.map((row) => (row.stageNo === 4 ? { ...row, status: 'WAITING' as const } : row)),
        scores: { stages: [score(2, 41), score(4, 77)], overallScore: 30, finalStanding: null },
      },
    });

    expect(screen.getByRole('heading', { name: `${T.BEST}: ${STAGE_TITLES[4]}` })).toBeVisible();
    expect(screen.getAllByText('77,0')).toHaveLength(3);
    expect(screen.queryByText('41,0')).not.toBeInTheDocument();
  });
});
