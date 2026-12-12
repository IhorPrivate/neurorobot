import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { RewardChart } from './RewardChart';

describe('RewardChart', () => {
  // Red when an empty curve draws a chart instead of the text.
  it('T60d RewardChart shows «Обучение ещё не началось» for no points; with points it draws two lines and the latest values', () => {
    const empty = render(<RewardChart points={[]} title="Обучение" />);
    expect(screen.getByText(UI_TEXTS.CHART.NO_DATA)).toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    empty.unmount();

    const points = [
      { toEpisode: 5, meanReward: -0.4, successRate: 0.2 },
      { toEpisode: 10, meanReward: 1.25, successRate: 0.75 },
    ];
    const { container } = render(<RewardChart points={points} title="Обучение" size={{ width: 200, height: 100 }} />);

    expect(screen.getByRole('img', { name: 'Обучение' })).toBeInTheDocument();
    expect(container.querySelectorAll('polyline')).toHaveLength(2);
    expect(screen.getByText(`${UI_TEXTS.CHART.MEAN_REWARD}: +1,25`)).toBeInTheDocument();
    expect(screen.getByText(`${UI_TEXTS.CHART.SUCCESS_RATE}: 75 %`)).toBeInTheDocument();
    expect(screen.getByText(`${UI_TEXTS.CHART.EPISODE} 10`)).toBeInTheDocument();
  });
});
