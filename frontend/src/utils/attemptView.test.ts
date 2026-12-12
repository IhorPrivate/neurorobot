import { describe, expect, it } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { aPlayerWorld, aStageProgress, anAttempt } from '@/test/playerBuilders';
import type { AttemptEndReason } from '@/types';

import { attemptRowViews, attemptsLeft, eventTitle, resultView, scoringRuleLines } from './attemptView';

const BLAME = /провал|ошибк|неудач|плох|виноват|проигр|глуп/i;
const REASONS: AttemptEndReason[] = ['GOAL', 'LOOP', 'TICK_LIMIT', 'STAGE_CLOSED', 'SESSION_FINISHED'];

describe('attemptView', () => {
  // Red when an end-reason text blames the pupil, a reason is missing from the card, or `max - used` loses its floor at 0.
  it('T48 attemptView: end-reason texts (GOAL, LOOP, TICK_LIMIT, STAGE_CLOSED, SESSION_FINISHED) are non-punitive; attemptsLeft never negative', () => {
    for (const reason of REASONS) {
      expect(T.END_REASONS[reason]).not.toMatch(BLAME);
      const failed = resultView(anAttempt({ status: 'FAILURE', endReason: reason, qualityScore: null, speedScore: null, combinedScore: 0 }));
      expect(failed.reason).toBe(T.END_REASONS[reason]);
    }
    expect(T.RESULT.HEADLINE.failure).not.toMatch(BLAME);
    expect(T.RESULT.HEADLINE.aborted).not.toMatch(BLAME);

    expect(attemptsLeft(aStageProgress(1, { maxAttempts: 3, attemptsUsed: 1 }))).toBe(2);
    expect(attemptsLeft(aStageProgress(1, { maxAttempts: 3, attemptsUsed: 3 }))).toBe(0);
    expect(attemptsLeft(aStageProgress(1, { maxAttempts: 3, attemptsUsed: 5 }))).toBe(0);
    expect(attemptsLeft(undefined)).toBe(0);
  });

  // Red when running or aborted runs are told as finished, a running run gets a replay link, or an unknown event key vanishes.
  it('T119 attemptView: running and aborted outcomes, unknown event key falls back to the key, non-integer penalties keep one decimal', () => {
    const running = anAttempt({ id: 'r', status: 'RUNNING', endReason: null, qualityScore: null, speedScore: null, combinedScore: null });
    const aborted = anAttempt({ id: 'x', status: 'ABORTED', endReason: 'STAGE_CLOSED', qualityScore: null, speedScore: null, combinedScore: null });
    expect(resultView(running)).toMatchObject({ outcome: 'running', headline: T.RESULT.HEADLINE.running, reason: null, showParts: false });
    expect(resultView(aborted)).toMatchObject({ outcome: 'aborted', headline: T.RESULT.HEADLINE.aborted, reason: T.END_REASONS.STAGE_CLOSED });

    const rows = attemptRowViews([running, aborted, anAttempt({ id: 'ok' })], { 1: 'Архитектор' }, true, (id) => `/p/${id}`);
    expect(rows.map((r) => [r.statusText, r.replayPath, r.score])).toEqual([
      [T.HISTORY.STATUS_RUNNING, null, '—'],
      [T.HISTORY.STATUS_ABORTED, '/p/x', '—'],
      [T.HISTORY.STATUS_SUCCESS, '/p/ok', '70,0'],
    ]);
    expect(rows[0]?.stageTitle).toBe('Архитектор');
    expect(attemptRowViews([anAttempt({ stageNo: 2 })], {}, true, String)[0]?.stageTitle).toBeNull();

    expect(eventTitle('COLLISION')).toBe(T.EVENTS.COLLISION);
    expect(eventTitle('MYSTERY')).toBe('MYSTERY');

    const world = aPlayerWorld();
    const level = world.levels[0];
    if (level === undefined) throw new Error('no level');
    const lines = scoringRuleLines({ collisionPenalty: 2.5, dangerPenalty: 5, otherPenalty: 1, qualityWeight: 0.6, speedWeight: 0.4 }, level);
    expect(lines).toContain(T.RULES.QUALITY('2,5', '5', '1'));
    expect(lines).toContain(T.RULES.COMBINED('60', '40'));
  });
});
