import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { GUIDE_TEXTS } from '@/constants/guideTexts';

import { ScoreWidget } from './ScoreWidget';

const { COLLISIONS, MORE, LESS } = GUIDE_TEXTS.SCORE;

describe('ScoreWidget', () => {
  // Red when `onMore` is bound to `onLess`: «більше зіткнень» would raise the quality.
  it('D22 more collisions lower the quality and the total; fewer raise them back', async () => {
    const user = userEvent.setup();
    render(<ScoreWidget />);
    expect(screen.getByTestId('guide-score-quality')).toHaveTextContent('88,0');
    expect(screen.getByTestId('guide-score-speed')).toHaveTextContent('100,0');
    expect(screen.getByTestId('guide-score-total')).toHaveTextContent('94,0');

    await user.click(screen.getByRole('button', { name: MORE(COLLISIONS) }));

    expect(screen.getByTestId('guide-score-quality')).toHaveTextContent('76,0');
    expect(screen.getByTestId('guide-score-total')).toHaveTextContent('88,0');

    await user.click(screen.getByRole('button', { name: LESS(COLLISIONS) }));
    expect(screen.getByTestId('guide-score-quality')).toHaveTextContent('88,0');
  });
});
