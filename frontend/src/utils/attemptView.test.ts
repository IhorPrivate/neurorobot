import { describe, expect, it } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { aStageProgress, anAttempt } from '@/test/playerBuilders';
import type { AttemptEndReason } from '@/types';

import { attemptsLeft, resultView } from './attemptView';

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
});
