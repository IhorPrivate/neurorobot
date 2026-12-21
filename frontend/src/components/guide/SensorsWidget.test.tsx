import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { SHELL_TEXTS } from '@/constants/playerTexts';

import { SensorsWidget } from './SensorsWidget';

const { SENSOR, ACTION, CHOSEN } = GUIDE_TEXTS.SENSORS;
/** The nine weights of the demo as the widget writes them, with the number of cells that show each one. */
const WEIGHTS: ReadonlyArray<readonly [string, number]> = [['−1,0', 1], ['−0,2', 2], ['+0,4', 1], ['+0,9', 2], ['−0,3', 1], ['+0,3', 1], ['−0,4', 1]];

describe('SensorsWidget', () => {
  // Red when the weights are rendered always: the plain widget would show nine numbers it should hide.
  it('D21 three toggles with aria-pressed; Стіна попереду makes the status read the choice of Ліворуч; weights show only with showWeights', async () => {
    const user = userEvent.setup();
    render(<SensorsWidget />);

    for (const label of Object.values(SENSOR)) expect(screen.getByRole('button', { name: label })).toHaveAttribute('aria-pressed', 'false');
    expect(screen.getByTestId('guide-sensors-result')).toHaveTextContent(CHOSEN(ACTION.forward));
    for (const [text] of WEIGHTS) expect(screen.queryByText(text)).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: SENSOR.wall_ahead }));

    expect(screen.getByRole('button', { name: SENSOR.wall_ahead })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByTestId('guide-sensors-result')).toHaveTextContent(CHOSEN(ACTION.left));
  });

  it('D21 showWeights shows nine signed weights as text', () => {
    render(<SensorsWidget showWeights />);

    let cells = 0;
    for (const [text, count] of WEIGHTS) {
      expect(screen.getAllByText(text), text).toHaveLength(count);
      cells += count;
    }
    expect(cells).toBe(9);
  });

  // Red when the hidden sensor name and state are dropped from the weight cell: a screen reader would read bare numbers.
  it('D40 each weight cell starts with the sensor name and its state, and the state follows the toggle', async () => {
    const user = userEvent.setup();
    render(<SensorsWidget showWeights />);
    const off = SHELL_TEXTS.STATIC_CHECK.SENSOR_OFF;
    const on = SHELL_TEXTS.STATIC_CHECK.SENSOR_ON;
    /** The weight cells of an action row, in the order of the sensors. */
    const cellsOf = (action: string): NodeListOf<HTMLElement> => {
      const row = screen.getByText(action).closest('li');
      if (row === null) throw new Error('no row');
      return row.querySelectorAll<HTMLElement>('[data-active]');
    };

    // `forward`, wall_ahead weight −1,0: the first cell of the row.
    expect(cellsOf(ACTION.forward)[0]).toHaveTextContent(`${SENSOR.wall_ahead} (${off}): −1,0`);
    expect(cellsOf(ACTION.left)[1]).toHaveTextContent(`${SENSOR.goal_left} (${off}): +0,9`);

    await user.click(screen.getByRole('button', { name: SENSOR.wall_ahead }));

    expect(cellsOf(ACTION.forward)[0]).toHaveTextContent(`${SENSOR.wall_ahead} (${on}): −1,0`);
    expect(cellsOf(ACTION.left)[1]).toHaveTextContent(`${SENSOR.goal_left} (${off}): +0,9`);
  });
});
