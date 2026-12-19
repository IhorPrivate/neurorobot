import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { PLAYER_TABS } from '@/constants/uiTexts';

import { TabBar } from './TabBar';

const tabs = PLAYER_TABS.map((tab) => ({ ...tab }));

describe('TabBar', () => {
  // Red when the arrow keys do not move the selection, or the selected tab is not marked.
  it('T58a TabBar is a tablist with aria-selected; ArrowRight and ArrowLeft move and call onSelect', async () => {
    const user = userEvent.setup();
    const onSelect = vi.fn();
    render(<TabBar tabs={tabs} activeId="map" onSelect={onSelect} label="Розділи" />);
    expect(screen.getByRole('tablist', { name: 'Розділи' })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Карта' })).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('tab', { name: 'Мозок' })).toHaveAttribute('aria-selected', 'false');

    screen.getByRole('tab', { name: 'Карта' }).focus();
    await user.keyboard('{ArrowRight}');
    expect(onSelect).toHaveBeenLastCalledWith('brain');
    expect(screen.getByRole('tab', { name: 'Мозок' })).toHaveFocus();
    await user.keyboard('{ArrowLeft}');
    expect(onSelect).toHaveBeenLastCalledWith('history');
    await user.click(screen.getByRole('tab', { name: 'Мозок' }));
    expect(onSelect).toHaveBeenLastCalledWith('brain');
  });

  // Red when Home and End or the other keys are handled wrongly, or a badge is lost.
  it('T58a2 Home and End select the first and the last tab, other keys do nothing, a badge is shown', async () => {
    const user = userEvent.setup();
    const onSelect = vi.fn<(id: string) => void>();
    render(<TabBar tabs={[...tabs.slice(0, 2), { id: 'history', label: 'Історія', badge: '3' }]} activeId="brain" onSelect={onSelect} label="Розділи" />);
    screen.getByRole('tab', { name: 'Мозок' }).focus();

    await user.keyboard('{Home}');
    await user.keyboard('{End}');
    await user.keyboard('a');
    await user.keyboard('{ArrowDown}{ArrowUp}');

    expect(onSelect.mock.calls.map(([id]) => id)).toEqual(['map', 'history', 'history', 'map']);
    expect(screen.getByRole('tab', { name: /Історія/ })).toHaveTextContent('3');
  });

  // Red when two tab bars on one page repeat the same DOM ids.
  it('T58h two TabBars with the same tab ids render distinct DOM ids', () => {
    const { container } = render(
      <>
        <TabBar tabs={tabs} activeId="map" onSelect={vi.fn()} label="Перший" />
        <TabBar tabs={tabs} activeId="map" onSelect={vi.fn()} label="Другий" />
      </>,
    );

    const ids = Array.from(container.querySelectorAll('[id]')).map((el) => el.id);
    expect(ids).toHaveLength(6);
    expect(new Set(ids).size).toBe(6);
  });
});
