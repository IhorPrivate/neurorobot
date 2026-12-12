import { screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { STAGE_TITLES } from '@/constants/playerTexts';
import { listAttempts } from '@/services/attemptService';
import { anAttempt, renderWithPlayer } from '@/test/playerBuilders';

import { AttemptHistoryList } from './AttemptHistoryList';

vi.mock('@/services/attemptService');

beforeEach(() => {
  vi.mocked(listAttempts).mockResolvedValue({ items: [] });
});

describe('AttemptHistoryList', () => {
  // Red when the best attempt is told by colour only (no text), the order is changed, or a link points elsewhere.
  it('T57 AttemptHistoryList: ordered by stage and attempt, best marked in text, links to /player/history/{id}', async () => {
    vi.mocked(listAttempts).mockResolvedValue({
      items: [
        anAttempt({ id: 'a-1', stageNo: 1, attemptNo: 1, combinedScore: 40, best: false }),
        anAttempt({ id: 'a-2', stageNo: 1, attemptNo: 2, combinedScore: 70, best: true }),
        anAttempt({ id: 'b-1', stageNo: 2, attemptNo: 1, status: 'RUNNING', endReason: null, combinedScore: null, qualityScore: null, speedScore: null, best: false }),
      ],
    });

    renderWithPlayer(<AttemptHistoryList />);

    const rows = await screen.findAllByRole('listitem');
    expect(rows).toHaveLength(3);
    expect(rows[0]).toHaveTextContent(`${STAGE_TITLES[1]}: ${T.ATTEMPT.NUMBER(1)}`);
    expect(rows[1]).toHaveTextContent(`${STAGE_TITLES[1]}: ${T.ATTEMPT.NUMBER(2)}`);
    expect(rows[2]).toHaveTextContent(`${STAGE_TITLES[2]}: ${T.ATTEMPT.NUMBER(1)}`);
    expect(rows[1]).toHaveTextContent(T.HISTORY.BEST);
    expect(rows[0]).not.toHaveTextContent(T.HISTORY.BEST);
    expect(rows[1]).toHaveTextContent('70,0');
    expect(rows[1]).toHaveTextContent(T.HISTORY.STATUS_SUCCESS);
    expect(rows[2]).toHaveTextContent(T.HISTORY.STATUS_RUNNING);
    const links = screen.getAllByRole('link');
    expect(links.map((link) => link.getAttribute('href'))).toEqual(['/player/history/a-1', '/player/history/a-2']);
    expect(screen.getByRole('link', { name: T.HISTORY.OPEN_LABEL(T.ATTEMPT.NUMBER(2)) })).toHaveAttribute('href', '/player/history/a-2');
    expect(listAttempts).toHaveBeenCalledWith(undefined);
  });
});
