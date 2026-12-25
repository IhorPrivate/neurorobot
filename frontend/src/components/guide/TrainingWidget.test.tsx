import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { GUIDE_TEXTS } from '@/constants/guideTexts';

import { TrainingWidget } from './TrainingWidget';

const { TRAIN, RESET, EPISODES, SUCCESS, CHART } = GUIDE_TEXTS.TRAINING;

describe('TrainingWidget', () => {
  // Red when `onTrain` is not bound to the button: pressing «Почати навчання» would change nothing.
  it('D22 Почати навчання changes the episodes and success texts, the chart keeps its name, the fifth press is disabled, Спочатку resets', async () => {
    const user = userEvent.setup();
    render(<TrainingWidget />);
    expect(screen.getByTestId('guide-training-episodes')).toHaveTextContent(EPISODES(0));
    expect(screen.getByTestId('guide-training-success')).toHaveTextContent(SUCCESS(10));
    expect(screen.getByRole('button', { name: RESET })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: TRAIN }));
    expect(screen.getByTestId('guide-training-episodes')).toHaveTextContent(EPISODES(30));
    expect(screen.getByTestId('guide-training-success')).toHaveTextContent(SUCCESS(35));
    expect(screen.getByRole('img', { name: CHART })).toBeInTheDocument();

    for (let press = 0; press < 3; press += 1) await user.click(screen.getByRole('button', { name: TRAIN }));
    expect(screen.getByTestId('guide-training-episodes')).toHaveTextContent(EPISODES(120));
    expect(screen.getByTestId('guide-training-success')).toHaveTextContent(SUCCESS(85));
    expect(screen.getByRole('button', { name: TRAIN })).toBeDisabled();
    expect(screen.getByRole('img', { name: CHART })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: RESET }));
    expect(screen.getByTestId('guide-training-episodes')).toHaveTextContent(EPISODES(0));
    expect(screen.getByRole('button', { name: TRAIN })).toBeEnabled();
  });
});
