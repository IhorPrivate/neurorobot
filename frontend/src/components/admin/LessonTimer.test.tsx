import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { TimerView } from '@/hooks/useSessionPanel';

import { LessonTimer } from './LessonTimer';

const T = ADMIN_TEXTS.TIMER;
const view = (overrides: Partial<TimerView> = {}): TimerView => ({ elapsed: '12:05', remaining: '17:55', overtime: false, warning: false, phase: 'Вступ', paused: false, ...overrides });

describe('LessonTimer', () => {
  // Red when elapsed is shown as the remaining time.
  it('T51 shows elapsed and remaining as given, and the phase', () => {
    render(<LessonTimer {...view()} />);

    const region = screen.getByRole('region', { name: T.GROUP });
    expect(region).toHaveTextContent(`${T.ELAPSED} 12:05`);
    expect(region).toHaveTextContent(`${T.REMAINING} 17:55`);
    expect(region).toHaveTextContent(`${T.PHASE} Вступ`);
    expect(screen.queryByText(T.WARNING)).not.toBeInTheDocument();
  });

  it('T51b the warning and the over-time text replace the numbers as text; no phase shows nothing', () => {
    const { rerender } = render(<LessonTimer {...view({ warning: true, remaining: '2:30' })} />);
    expect(screen.getByText(T.WARNING)).toBeInTheDocument();
    expect(screen.getByRole('region')).toHaveTextContent('2:30');

    rerender(<LessonTimer {...view({ overtime: true, remaining: '0:00', phase: null })} />);
    expect(screen.getByRole('region')).toHaveTextContent(T.OVER);
    expect(screen.queryByText(T.PHASE)).not.toBeInTheDocument();
  });

  // Red when a missing total is drawn as an empty remaining line.
  it('C03b remaining null draws no remaining line', () => {
    render(<LessonTimer {...view({ remaining: null, phase: null })} />);

    const region = screen.getByRole('region', { name: T.GROUP });
    expect(region).toHaveTextContent(`${T.ELAPSED} 12:05`);
    expect(region).not.toHaveTextContent(T.REMAINING);
  });
});
