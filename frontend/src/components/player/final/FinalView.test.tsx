import { screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { SHELL_TEXTS, STAGE_TITLES } from '@/constants/playerTexts';
import { playAbortedFinish } from '@/test/abortedFinish';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aLevelsSnapshot } from '@/test/levelsFixtures';
import { aPlayerSnapshot, aStageProgress, aTrainingJob, renderWithPlayer } from '@/test/playerBuilders';
import { aSession } from '@/test/uiKitBuilders';

import { FinalView } from './FinalView';

vi.mock('@/services/participantService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const T = SHELL_TEXTS.FINAL;

/** The row that holds a place label and its value. */
function placeOf(label: string): HTMLElement {
  const row = screen.getByText(label).closest('div');
  if (row === null) throw new Error(`no row for ${label}`);
  return row;
}

describe('FinalView', () => {
  // Red when a null place is shown as `0 з N`: the pupil would read a place that does not exist.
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
    const first = screen.getByRole('heading', { name: T.STAGE_SCORE('Архітектор') }).closest('li');
    const second = screen.getByRole('heading', { name: T.STAGE_SCORE('Тренер') }).closest('li');
    if (first === null || second === null) throw new Error('stage rows missing');
    expect(within(first).getByText('70,0')).toBeVisible();
    expect(within(first).getByText('80,0')).toBeVisible();
    expect(within(first).getByText('60,0')).toBeVisible();
    expect(within(second).getAllByText('—')).toHaveLength(3);

    expect(placeOf(T.PLACE_OVERALL)).toHaveTextContent('3 з 12');
    expect(placeOf(T.PLACE_QUALITY)).toHaveTextContent('—');
    expect(placeOf(T.PLACE_QUALITY)).not.toHaveTextContent('0 з');
    expect(placeOf(T.PLACE_SPEED)).toHaveTextContent('5 з 12');
    const cta = screen.getByRole('link', { name: 'Ще роботів' });
    expect(cta).toHaveAttribute('href', 'https://example.org/robots');
    expect(screen.getByRole('link', { name: T.HISTORY_LINK })).toHaveAttribute('href', '/player/history');
    view.unmount();

    renderWithPlayer(<FinalView />, { snapshot: { ...finished, session: { ...finished.session, status: 'CANCELLED' } } });
    expect(screen.getByRole('heading', { name: T.CANCELLED })).toBeVisible();
    expect(screen.getByText(T.CANCELLED_HINT)).toBeVisible();
    expect(screen.queryByText(T.OVERALL)).not.toBeInTheDocument();
  });

  // Red when the old rule returns (the three places for a pupil without a success): `3 з 20` would be shown, or the percent row would be missing.
  it('F05 FT-13 a shared third place with a zero score and no success shows the percent row, no "3 з 20", no medal or winner wording', () => {
    const snapshot = aPlayerSnapshot({
      stage: 3,
      session: { ...aSession(9), status: 'FINISHED', stage: 3 },
      lastTraining: aTrainingJob({ status: 'COMPLETED', summary: { meanReward: 0.5, successRate: 0.4, firstQuarterSuccessRate: 0.2, lastQuarterSuccessRate: 0.6, meanSteps: 10 } }),
      scores: { stages: [], overallScore: 0, finalStanding: { participantCount: 20, overallPosition: 3, qualityPosition: 3, speedPosition: 3 } },
    });
    renderWithPlayer(<FinalView />, { snapshot });

    expect(placeOf(T.PERCENT_LABEL)).toHaveTextContent(T.PERCENT(40));
    expect(screen.queryByText(T.PLACE_OVERALL)).not.toBeInTheDocument();
    expect(document.body).not.toHaveTextContent('3 з 20');
    expect(document.body).not.toHaveTextContent(/медал|переможц|переможе|призер|вітаєм|🥉|🏆/i);
  });

  // Red when the percent line falls back to a number (`PERCENT(noSuccessPercent ?? 0)`): a pupil who never trained would read "0 %".
  it('F04 no success and no training: the row reads PERCENT(null) without a digit, and no "з 20" appears', () => {
    const snapshot = aPlayerSnapshot({
      stage: 3,
      session: { ...aSession(9), status: 'FINISHED', stage: 3 },
      lastTraining: null,
      scores: { stages: [], overallScore: 0, finalStanding: { participantCount: 20, overallPosition: 3, qualityPosition: 3, speedPosition: 3 } },
    });
    renderWithPlayer(<FinalView />, { snapshot });

    const row = placeOf(T.PERCENT_LABEL);
    expect(row).toHaveTextContent(T.PERCENT(null));
    expect(row.querySelector('dd')?.textContent ?? '').not.toMatch(/\d/);
    expect(document.body).not.toHaveTextContent('з 20');
  });

  // Red when any url is accepted as a call to action: a `javascript:` link would reach a pupil.
  it('T99 without standing, training or CTA (or without a snapshot, or with a non-http CTA url) those sections are absent and scores show "—"', () => {
    const bare = aPlayerSnapshot({
      stage: 3,
      session: { ...aSession(9), status: 'FINISHED', stage: 3 },
      world: { ...aPlayerSnapshot().world, cta: { title: 'Небезпечне посилання', text: 'x', url: 'javascript:alert(1)' } },
    });
    const view = renderWithPlayer(<FinalView />, { snapshot: bare });

    expect(screen.queryByRole('link', { name: 'Небезпечне посилання' })).not.toBeInTheDocument();
    expect(screen.queryByText(T.PLACE_OVERALL)).not.toBeInTheDocument();
    expect(screen.queryByText(T.LEARNED)).not.toBeInTheDocument();
    expect(screen.queryByText(T.NEXT)).not.toBeInTheDocument();
    expect(screen.getAllByText('—').length).toBeGreaterThanOrEqual(6);
    view.unmount();

    renderWithPlayer(<FinalView />, { snapshot: null });
    expect(screen.getByRole('heading', { name: T.HEADING })).toBeVisible();
    expect(screen.getByText(T.OVERALL).previousElementSibling).toHaveTextContent('—');
  });

  // Red when the abort payload of the finish overwrites the refetched snapshot: the runner would see no «Успіхи на тренуванні» line.
  it('F06 an aborted runner sees «Успіхи на тренуванні» after session.finished, the buffered attempt.finished and the refetch', async () => {
    resetFakeRealtime();

    await playAbortedFinish(<FinalView />);

    expect(placeOf(T.PERCENT_LABEL)).toHaveTextContent(T.PERCENT(null));
  });

  // Red when every row is titled as level 1, or the scores of a level land in another row.
  it('C02 finished after five levels: five headings in order and the scores of level 5 in its own row', () => {
    const base = aLevelsSnapshot(5);
    renderWithPlayer(<FinalView />, {
      snapshot: {
        ...base,
        stage: 6,
        session: { ...base.session, status: 'FINISHED', stage: 6 },
        scores: { stages: [{ stageNo: 5, attemptId: 'a5', attemptNo: 1, quality: 91, speed: 81, combined: 86, simulatedTicks: 16 }], overallScore: 17, finalStanding: null },
      },
    });

    const titles = [STAGE_TITLES[1], STAGE_TITLES[2], STAGE_TITLES[3], STAGE_TITLES[4], STAGE_TITLES[5]].map((name) => T.STAGE_SCORE(name));
    const headings = screen.getAllByRole('heading', { level: 3 }).map((h) => h.textContent).filter((text) => titles.includes(text));
    expect(headings).toEqual(titles);
    const fifth = screen.getByRole('heading', { name: T.STAGE_SCORE(STAGE_TITLES[5]) }).closest('li');
    if (fifth === null) throw new Error('no row of level 5');
    expect(within(fifth).getByText('86,0')).toBeVisible();
    expect(within(fifth).getByText('91,0')).toBeVisible();
    expect(within(fifth).getByText('81,0')).toBeVisible();
  });
});
