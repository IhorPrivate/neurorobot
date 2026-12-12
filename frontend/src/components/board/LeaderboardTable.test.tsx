import { render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';
import { aBoard } from '@/test/uiKitBuilders';

import { LeaderboardTable } from './LeaderboardTable';

const bodyRows = (): HTMLElement[] => {
  const body = screen.getAllByRole('rowgroup').at(1);
  if (body === undefined) throw new Error('table has no body');
  return within(body).getAllByRole('row');
};

describe('LeaderboardTable', () => {
  // Red when the rows are ordered by alias instead of by place.
  it('T60a LeaderboardTable: rows by position per table, «Предварительно»/«Итог», the highlighted row has aria-current, empty text', () => {
    const preliminary = render(<LeaderboardTable board={aBoard()} table="overall" highlightParticipantId="p-Anna" />);
    expect(bodyRows().map((row) => within(row).getAllByRole('cell')[1]?.textContent)).toEqual(['Zoya', 'Anna', 'Boris']);
    expect(within(bodyRows()[0] ?? document.body).getAllByRole('cell')[3]).toHaveTextContent('80,0');
    expect(screen.getByRole('table')).toHaveAccessibleName(new RegExp(UI_TEXTS.BOARD.OVERALL));
    expect(screen.getByText(UI_TEXTS.BOARD.PRELIMINARY)).toBeInTheDocument();
    expect(bodyRows().filter((row) => row.getAttribute('aria-current') === 'true')).toEqual([bodyRows()[1]]);
    preliminary.unmount();

    const quality = render(<LeaderboardTable board={aBoard({ preliminary: false, final: true })} table="quality" />);
    expect(bodyRows().map((row) => within(row).getAllByRole('cell')[1]?.textContent)).toEqual(['Zoya', 'Anna']);
    expect(screen.getByRole('table')).toHaveAccessibleName(new RegExp(UI_TEXTS.BOARD.QUALITY));
    expect(screen.getByText(UI_TEXTS.BOARD.FINAL)).toBeInTheDocument();
    expect(screen.queryByText(UI_TEXTS.BOARD.PRELIMINARY)).not.toBeInTheDocument();
    quality.unmount();

    render(<LeaderboardTable board={aBoard({ overall: [], preliminary: false, final: false })} table="overall" />);
    expect(screen.getByText(UI_TEXTS.BOARD.EMPTY)).toBeInTheDocument();
    expect(screen.queryByText(UI_TEXTS.BOARD.PRELIMINARY)).not.toBeInTheDocument();
    expect(screen.queryByText(UI_TEXTS.BOARD.FINAL)).not.toBeInTheDocument();
  });

  // Red when `limit` is ignored or a speed table is read from the quality list.
  it('T60a2 limit shows only the first rows; the speed table reads its own list', () => {
    const limited = render(<LeaderboardTable board={aBoard()} table="overall" limit={2} variant="projector" />);
    expect(bodyRows()).toHaveLength(2);
    limited.unmount();

    render(<LeaderboardTable board={aBoard()} table="speed" />);
    expect(bodyRows().map((row) => within(row).getAllByRole('cell')[1]?.textContent)).toEqual(['Boris', 'Zoya']);
    expect(screen.getByRole('table')).toHaveAccessibleName(new RegExp(UI_TEXTS.BOARD.SPEED));
  });
});
