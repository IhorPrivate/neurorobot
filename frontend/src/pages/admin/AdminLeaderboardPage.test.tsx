import { act, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';
import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { getAdminMe } from '@/services/authService';
import { listAdminSessions } from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aDashboard, aMe, aSessionOf } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { openAdmin, renderAdmin } from '@/test/renderAdmin';
import { aBoard, anEvent } from '@/test/uiKitBuilders';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/authService', async (importOriginal) => ({ ...(await importOriginal<Record<string, unknown>>()), getAdminMe: vi.fn(), adminLogin: vi.fn(), adminLogout: vi.fn() }));
vi.mock('@/services/sessionService', () => ({ listAdminSessions: vi.fn(), getAdminDashboard: vi.fn() }));
vi.mock('@/services/worldService', () => ({ listWorlds: vi.fn() }));

const B = UI_TEXTS.BOARD;
const PATH = '/admin/leaderboard';

beforeEach(() => {
  resetFakeRealtime();
});

describe('AdminLeaderboardPage', () => {
  // Red when `leaderboard/changed` is dropped: the final label would never appear.
  it('T58 shows three captions and the preliminary label; after session.finished and a final leaderboard.updated the final label', async () => {
    const board = aBoard({ version: 3, final: false, preliminary: true });
    const { client, serve } = await openAdmin(aDashboard({ session: aSessionOf(5), leaderboard: board }), PATH);

    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_BOARD_TEXTS.LEADERBOARD.TITLE })).toBeInTheDocument();
    for (const caption of [B.OVERALL, B.QUALITY, B.SPEED]) {
      expect(screen.getByRole('table', { name: new RegExp(caption) })).toBeInTheDocument();
    }
    expect(screen.getAllByText(B.PRELIMINARY)).toHaveLength(3);

    const finished = aSessionOf(6, { status: 'FINISHED', endedAt: '2026-12-10T09:30:00Z', stage: 3 });
    // The server already holds the finished session (the refetch after a session event reads it), but the old board.
    serve(aDashboard({ session: finished, leaderboard: board }));
    act(() => { client.emit('/topic/session.s1', anEvent('session.finished', 6, { session: finished })); });
    act(() => { client.emit('/topic/admin.s1', anEvent('leaderboard.updated', 7, { ...aBoard({ version: 4, final: true, preliminary: false }) })); });

    expect(await screen.findAllByText(B.FINAL)).toHaveLength(3);
    expect(screen.queryByText(B.PRELIMINARY)).not.toBeInTheDocument();
  });

  // Red when the page drops `LeaderboardChart`, or `LeaderboardCongrats` ignores `final`.
  it('T58e the chart shows a bar per participant in place order; the congratulations appear only once the board is final', async () => {
    const board = aBoard({ version: 3, final: false, preliminary: true });
    const { client, serve } = await openAdmin(aDashboard({ session: aSessionOf(5), leaderboard: board }), PATH);

    const chart = await screen.findByRole('figure', { name: ADMIN_BOARD_TEXTS.LEADERBOARD.CHART_TITLE });
    expect(within(chart).getAllByRole('listitem').map((item) => item.textContent)).toEqual(['1Zoya80,0', '2Anna60,0', '3Boris40,0']);
    expect(screen.queryByRole('status', { name: ADMIN_BOARD_TEXTS.LEADERBOARD.CONGRATS_TITLE })).not.toBeInTheDocument();

    const finished = aSessionOf(6, { status: 'FINISHED', endedAt: '2026-12-10T09:30:00Z', stage: 3 });
    serve(aDashboard({ session: finished, leaderboard: board }));
    act(() => { client.emit('/topic/session.s1', anEvent('session.finished', 6, { session: finished })); });
    act(() => { client.emit('/topic/admin.s1', anEvent('leaderboard.updated', 7, { ...aBoard({ version: 4, final: true, preliminary: false }) })); });

    const congrats = await screen.findByRole('status', { name: ADMIN_BOARD_TEXTS.LEADERBOARD.CONGRATS_TITLE });
    expect(within(congrats).getByRole('heading', { level: 2, name: ADMIN_BOARD_TEXTS.LEADERBOARD.CONGRATS_TITLE })).toBeInTheDocument();
    expect(within(congrats).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      `${ADMIN_BOARD_TEXTS.LEADERBOARD.PLACE(1)}ZoyaRobot Zoya`,
      `${ADMIN_BOARD_TEXTS.LEADERBOARD.PLACE(2)}AnnaRobot Anna`,
      `${ADMIN_BOARD_TEXTS.LEADERBOARD.PLACE(3)}BorisRobot Boris`,
    ]);
  });

  it('T58b an empty board shows the empty text in each table', async () => {
    await openAdmin(aDashboard({ session: aSessionOf(5), leaderboard: aBoard({ overall: [], quality: [], speed: [] }) }), PATH);
    await screen.findByRole('heading', { level: 1, name: ADMIN_BOARD_TEXTS.LEADERBOARD.TITLE });
    const tables = screen.getAllByRole('table');
    expect(tables).toHaveLength(3);
    tables.forEach((table) => { expect(within(table).getByText(B.EMPTY)).toBeInTheDocument(); });
  });

  it('T58c without a session it says so and links to the home page', async () => {
    vi.mocked(getAdminMe).mockResolvedValue(aMe());
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
    vi.mocked(listWorlds).mockResolvedValue({ items: [] });
    renderAdmin(PATH);
    expect(await screen.findByText(ADMIN_BOARD_TEXTS.LEADERBOARD.NO_SESSION)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: ADMIN_BOARD_TEXTS.LEADERBOARD.HOME })).toHaveAttribute('href', '/admin');
  });

  it('T58d while the dashboard loads it shows the loading text', async () => {
    const { getAdminDashboard } = await import('@/services/sessionService');
    vi.mocked(getAdminMe).mockResolvedValue(aMe());
    vi.mocked(listWorlds).mockResolvedValue({ items: [] });
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [{ session: aSessionOf(5), worldTitle: 'x', createdAt: '2026-12-10T08:00:00Z' }] });
    vi.mocked(getAdminDashboard).mockReturnValue(new Promise(() => undefined));
    renderAdmin(PATH);
    const { lastFakeClient } = await import('@/test/fakes/fakeRealtime');
    await vi.waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });
    expect(await screen.findByText(ADMIN_BOARD_TEXTS.LEADERBOARD.LOADING)).toBeInTheDocument();
  });
});
