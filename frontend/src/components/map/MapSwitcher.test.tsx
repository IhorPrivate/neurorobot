import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { MapSwitcher } from './MapSwitcher';

const OPTIONS = [
  { no: 0, label: UI_TEXTS.MAP.SCORED_MAP, selected: false },
  { no: 1, label: UI_TEXTS.MAP.PRACTICE_MAP(1), selected: true },
  { no: 2, label: UI_TEXTS.MAP.PRACTICE_MAP(2), selected: false },
];

describe('MapSwitcher', () => {
  // Red when no button is pressed, a click reports another number, or `disabled` leaves a button usable.
  it('C10 a named group of one button per option; only the selected one is pressed; a click reports the number; disabled locks all', async () => {
    const user = userEvent.setup();
    const onSelect = vi.fn();
    const view = render(<MapSwitcher options={OPTIONS} disabled={false} onSelect={onSelect} />);

    const buttons = within(screen.getByRole('group', { name: UI_TEXTS.MAP.MAPS })).getAllByRole('button');
    expect(buttons.map((b) => b.textContent)).toEqual(OPTIONS.map((o) => o.label));
    expect(buttons.map((b) => b.getAttribute('aria-pressed'))).toEqual(['false', 'true', 'false']);
    await user.click(screen.getByRole('button', { name: UI_TEXTS.MAP.PRACTICE_MAP(2) }));
    expect(onSelect).toHaveBeenCalledExactlyOnceWith(2);

    view.rerender(<MapSwitcher options={OPTIONS} disabled onSelect={onSelect} />);
    for (const button of screen.getAllByRole('button')) expect(button).toBeDisabled();
  });
});
