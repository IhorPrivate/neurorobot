import { act, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import type { ReactElement, ReactNode } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { ConnectionProvider, type ConnectionContextValue } from '@/context/ConnectionContext';
import { PlayerContext, type PlayerContextValue } from '@/context/PlayerContext';
import { WorldProvider } from '@/context/WorldContext';
import { STAGE_TITLES } from '@/constants/playerTexts';
import { listAttempts } from '@/services/attemptService';
import { aPlayerSnapshot, anAttempt, renderWithPlayer } from '@/test/playerBuilders';

import type { AttemptDto, PlayerSnapshot } from '@/types';

import { AttemptHistoryList } from './AttemptHistoryList';

vi.mock('@/services/attemptService');

/** All providers around the subject; a rerender with another snapshot changes the state version the hooks watch. */
function Versioned({ snapshot, children }: { snapshot: PlayerSnapshot; children: ReactNode }): ReactElement {
  const player: PlayerContextValue = { snapshot, liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: vi.fn(), refresh: () => Promise.resolve() };
  const connection: ConnectionContextValue = { status: 'online', syncing: false, lastSyncAt: null, resync: () => Promise.resolve(), noteVersions: vi.fn() };
  return (
    <MemoryRouter>
      <ConnectionProvider value={connection}>
        <PlayerContext value={player}>
          <WorldProvider world={snapshot.world}>{children}</WorldProvider>
        </PlayerContext>
      </ConnectionProvider>
    </MemoryRouter>
  );
}

const ROW = (n: number): string => `${STAGE_TITLES[1]}: ${T.ATTEMPT.NUMBER(n)}`;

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

  // Red when the loading text is missing, a failure leaves the list loading, a failed refetch drops the shown rows,
  // or the answer of the older version overwrites the newer one.
  it('T111 AttemptHistoryList: loading text, failed request shows the empty text, failed refetch keeps the rows, an older answer is ignored', async () => {
    let late: (value: { items: AttemptDto[] }) => void = () => undefined;
    vi.mocked(listAttempts)
      .mockImplementationOnce(() => new Promise((resolve) => { late = resolve; }))
      .mockResolvedValueOnce({ items: [anAttempt({ id: 'fresh', attemptNo: 2 })] })
      .mockRejectedValueOnce(new Error('offline'));
    const at = (version: number): ReactElement => (
      <Versioned snapshot={aPlayerSnapshot({ version })}>
        <AttemptHistoryList />
      </Versioned>
    );
    const view = render(at(7));
    expect(screen.getByText(T.HISTORY.LOADING)).toBeVisible();

    view.rerender(at(8));
    expect(await screen.findByText(ROW(2))).toBeVisible();
    await act(async () => {
      late({ items: [anAttempt({ id: 'stale', attemptNo: 1 })] });
      await Promise.resolve();
    });
    expect(screen.queryByText(ROW(1))).not.toBeInTheDocument();

    view.rerender(at(9));
    await vi.waitFor(() => {
      expect(listAttempts).toHaveBeenCalledTimes(3);
    });
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.getByText(ROW(2))).toBeVisible();
    view.unmount();

    vi.mocked(listAttempts).mockRejectedValue(new Error('offline'));
    renderWithPlayer(<AttemptHistoryList />);
    expect(await screen.findByText(T.HISTORY.EMPTY)).toBeVisible();
    expect(screen.queryByText(T.HISTORY.LOADING)).not.toBeInTheDocument();
  });
});
