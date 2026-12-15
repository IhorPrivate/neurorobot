import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { aPlayerSnapshot, aStageProgress, aTrainingJob, renderWithPlayer } from '@/test/playerBuilders';
import { aSession } from '@/test/uiKitBuilders';

import { FinalView } from './FinalView';

const T = SHELL_TEXTS.FINAL;

/** The row that holds a place label and its value. */
function placeOf(label: string): HTMLElement {
  const row = screen.getByText(label).closest('div');
  if (row === null) throw new Error(`no row for ${label}`);
  return row;
}

describe('FinalView', () => {
  // Red when a null place is shown as `0 из N`: the pupil would read a place that does not exist.
  it('T46 shows the stage scores, the overall, the places, "—" for a null place and the CTA link of the world; CANCELLED shows its own text', () => {
    const finished = aPlayerSnapshot({
      stage: 3,
      session: { ...aSession(9), status: 'FINISHED', stage: 3 },
      stages: [aStageProgress(1, { status: 'CLOSED', attemptsUsed: 2 }), aStageProgress(2, { status: 'CLOSED', attemptsUsed: 1 })],
      lastTraining: aTrainingJob({ status: 'COMPLETED', summary: { meanReward: 0.5, successRate: 0.4, firstQuarterSuccessRate: 0.2, lastQuarterSuccessRate: 0.6, meanSteps: 10 } }),
      scores: {
        stages: [{ stageNo: 1, attemptId: 'a1', attemptNo: 2, quality: 80, speed: 60, combined: 70, simulatedTicks: 12 }],
        overallScore: 35,
        finalStanding: { participantCount: 12, overallPosition: 3, qualityPosition: null, speedPosition: 5 },
      },
    });
    const view = renderWithPlayer(<FinalView />, { snapshot: finished });

    expect(screen.getByRole('heading', { name: T.HEADING })).toBeVisible();
    expect(screen.getByText(T.OVERALL).previousElementSibling).toHaveTextContent('35,0');
    const first = screen.getByRole('heading', { name: T.STAGE_SCORE('Архитектор') }).closest('li');
    const second = screen.getByRole('heading', { name: T.STAGE_SCORE('Тренер') }).closest('li');
    if (first === null || second === null) throw new Error('stage rows missing');
    expect(within(first).getByText('70,0')).toBeVisible();
    expect(within(first).getByText('80,0')).toBeVisible();
    expect(within(first).getByText('60,0')).toBeVisible();
    expect(within(second).getAllByText('—')).toHaveLength(3);

    expect(placeOf(T.PLACE_OVERALL)).toHaveTextContent('3 из 12');
    expect(placeOf(T.PLACE_QUALITY)).toHaveTextContent('—');
    expect(placeOf(T.PLACE_QUALITY)).not.toHaveTextContent('0 из');
    expect(placeOf(T.PLACE_SPEED)).toHaveTextContent('5 из 12');
    const cta = screen.getByRole('link', { name: 'Ещё роботов' });
    expect(cta).toHaveAttribute('href', 'https://example.org/robots');
    expect(screen.getByRole('link', { name: T.HISTORY_LINK })).toHaveAttribute('href', '/player/history');
    view.unmount();

    renderWithPlayer(<FinalView />, { snapshot: { ...finished, session: { ...finished.session, status: 'CANCELLED' } } });
    expect(screen.getByRole('heading', { name: T.CANCELLED })).toBeVisible();
    expect(screen.getByText(T.CANCELLED_HINT)).toBeVisible();
    expect(screen.queryByText(T.OVERALL)).not.toBeInTheDocument();
  });

  // Red when a medal or winner text is added for places 1 to 3: a pupil without a success would be told a prize place.
  it('FT-13 a shared third place with a zero score shows "3 из 20" and no medal or winner wording', () => {
    const snapshot = aPlayerSnapshot({
      stage: 3,
      session: { ...aSession(9), status: 'FINISHED', stage: 3 },
      scores: { stages: [], overallScore: 0, finalStanding: { participantCount: 20, overallPosition: 3, qualityPosition: 3, speedPosition: 3 } },
    });
    renderWithPlayer(<FinalView />, { snapshot });

    expect(placeOf(T.PLACE_OVERALL)).toHaveTextContent('3 из 20');
    expect(document.body).not.toHaveTextContent(/медал|победител|призёр|поздравля|🥉|🏆/i);
  });

  // Red when any url is accepted as a call to action: a `javascript:` link would reach a pupil.
  it('T99 without standing, training or CTA (or without a snapshot, or with a non-http CTA url) those sections are absent and scores show "—"', () => {
    const bare = aPlayerSnapshot({
      stage: 3,
      session: { ...aSession(9), status: 'FINISHED', stage: 3 },
      world: { ...aPlayerSnapshot().world, cta: { title: 'Опасная ссылка', text: 'x', url: 'javascript:alert(1)' } },
    });
    const view = renderWithPlayer(<FinalView />, { snapshot: bare });

    expect(screen.queryByRole('link', { name: 'Опасная ссылка' })).not.toBeInTheDocument();
    expect(screen.queryByText(T.PLACE_OVERALL)).not.toBeInTheDocument();
    expect(screen.queryByText(T.LEARNED)).not.toBeInTheDocument();
    expect(screen.queryByText(T.NEXT)).not.toBeInTheDocument();
    expect(screen.getAllByText('—').length).toBeGreaterThanOrEqual(6);
    view.unmount();

    renderWithPlayer(<FinalView />, { snapshot: null });
    expect(screen.getByRole('heading', { name: T.HEADING })).toBeVisible();
    expect(screen.getByText(T.OVERALL).previousElementSibling).toHaveTextContent('—');
  });
});
