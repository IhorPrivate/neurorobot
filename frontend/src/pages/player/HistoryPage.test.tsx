import { screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { STAGE_TITLES } from '@/constants/playerTexts';
import { AttemptHistoryList } from '@/components/player/attempts/AttemptHistoryList';
import { listAttempts } from '@/services/attemptService';
import { anAttempt, renderWithPlayer } from '@/test/playerBuilders';

import { HistoryPage } from './HistoryPage';

vi.mock('@/services/attemptService');

const ALL = [anAttempt({ id: 'a-1', stageNo: 1, attemptNo: 1 }), anAttempt({ id: 'b-1', stageNo: 2, attemptNo: 1, combinedScore: 55 })];

beforeEach(() => {
  vi.mocked(listAttempts).mockImplementation((stage) => Promise.resolve({ items: ALL.filter((a) => stage === undefined || a.stageNo === stage) }));
});

describe('HistoryPage', () => {
  // Red when only stage 1 is requested: the stage 2 row disappears.
  it('T61 HistoryPage: both stages listed under their stage titles; empty state text', async () => {
    const full = renderWithPlayer(<HistoryPage />, { path: '/player/history' });

    expect(await screen.findByText(`${STAGE_TITLES[1]}: ${T.ATTEMPT.NUMBER(1)}`)).toBeVisible();
    expect(screen.getByText(`${STAGE_TITLES[2]}: ${T.ATTEMPT.NUMBER(1)}`)).toBeVisible();
    expect(screen.getByRole('link', { name: T.HISTORY.BACK_TO_GAME })).toHaveAttribute('href', '/player/play');
    expect(listAttempts).toHaveBeenCalledWith(undefined);
    full.unmount();

    vi.mocked(listAttempts).mockResolvedValue({ items: [] });
    renderWithPlayer(<HistoryPage />, { path: '/player/history' });

    expect(await screen.findByText(T.HISTORY.EMPTY)).toBeVisible();
  });

  // Red when the hook asks for stage 1 whatever stage it was given, or a row of levels 3 to 5 has no name.
  it('C07 the list of stage 5 asks for stage 5; the page names rows of stages 3, 4 and 5 by their level', async () => {
    const list = renderWithPlayer(<AttemptHistoryList stage={5} />);
    expect(await screen.findByText(T.HISTORY.EMPTY)).toBeVisible();
    expect(listAttempts).toHaveBeenCalledWith(5);
    list.unmount();

    vi.mocked(listAttempts).mockResolvedValue({ items: [3, 4, 5].map((stageNo) => anAttempt({ id: `l-${String(stageNo)}`, stageNo, attemptNo: 1 })) });
    renderWithPlayer(<HistoryPage />, { path: '/player/history' });

    for (const stageNo of [3, 4, 5] as const) {
      expect(await screen.findByText(`${STAGE_TITLES[stageNo]}: ${T.ATTEMPT.NUMBER(1)}`)).toBeVisible();
    }
  });
});
