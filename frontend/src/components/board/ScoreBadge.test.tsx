import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { ScoreBadge } from './ScoreBadge';

describe('ScoreBadge', () => {
  // Red when a missing score is drawn as 0 or as nothing.
  it('T60b ScoreBadge shows the dash for null and the formatted score with its label otherwise', () => {
    const empty = render(<ScoreBadge value={null} label="Підсумок" />);
    expect(screen.getByText(UI_TEXTS.BOARD.NO_SCORE)).toBeInTheDocument();
    empty.unmount();

    render(<ScoreBadge value={72.5} label="Якість" size="l" />);
    expect(screen.getByText('72,5')).toBeInTheDocument();
    expect(screen.getByText('Якість')).toBeInTheDocument();
  });
});
