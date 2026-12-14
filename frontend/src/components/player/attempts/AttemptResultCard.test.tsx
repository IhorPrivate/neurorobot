import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { anAttempt } from '@/test/playerBuilders';
import { resultView } from '@/utils/attemptView';

import { AttemptResultCard } from './AttemptResultCard';

describe('AttemptResultCard', () => {
  // Red when a failed run shows a speed score, a non-zero combined score or a blaming headline.
  it('T56 AttemptResultCard: FAILURE shows the non-punitive text, combined 0, no speed', () => {
    const failed = anAttempt({
      status: 'FAILURE',
      endReason: 'TICK_LIMIT',
      qualityScore: null,
      speedScore: null,
      combinedScore: 0,
      best: false,
      coinsEarned: 5,
      collisions: 2,
      dangerousDecisions: 1,
      otherMistakes: 0,
    });

    render(<AttemptResultCard view={resultView(failed)} />);

    const card = screen.getByRole('region', { name: T.ATTEMPT.NUMBER(1) });
    expect(card).toHaveAttribute('data-outcome', 'failure');
    expect(card).toHaveTextContent(T.RESULT.HEADLINE.failure);
    expect(card).toHaveTextContent(T.END_REASONS.TICK_LIMIT);
    expect(card).toHaveTextContent(`0,0${T.RESULT.SCORE}`);
    expect(screen.queryByText(T.RESULT.SPEED)).not.toBeInTheDocument();
    expect(screen.queryByText(T.RESULT.QUALITY)).not.toBeInTheDocument();
    expect(screen.queryByText(T.RESULT.NEW_BEST)).not.toBeInTheDocument();
    expect(screen.getByText(`${T.RESULT.COLLISIONS}: 2`)).toBeVisible();
    expect(screen.getByText(`${T.RESULT.DANGEROUS}: 1`)).toBeVisible();
    expect(screen.getByText(T.RESULT.COINS(5))).toBeVisible();
  });
});
