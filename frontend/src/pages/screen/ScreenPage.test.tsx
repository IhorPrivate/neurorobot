import { act, render, screen, waitFor, within } from '@testing-library/react';
import { BrowserRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { SCREEN_TEXTS } from '@/constants/screenTexts';
import { ScreenProvider } from '@/context/ScreenContext';
import { getLeaderboard, getScreenSession, openScreenAccess } from '@/services/screenService';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aLongBoard, aProblem, aScreenSession, SESSION_ID, TOKEN } from '@/test/screenBuilders';
import { aBoardRow, anEvent } from '@/test/uiKitBuilders';
import type { LeaderboardView, ScreenSessionResponse } from '@/types';

import { ScreenPage } from './ScreenPage';

vi.mock('@/services/screenService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

/** What the backend answers; a test changes it before it emits the event that goes with the change. */
const server: { screen: ScreenSessionResponse; board: LeaderboardView | null } = { screen: aScreenSession('LOBBY'), board: null };

/** Opens the page as the teacher's link does and brings the socket online. */
async function mount(screenSession: ScreenSessionResponse, board: LeaderboardView | null): Promise<void> {
  server.screen = screenSession;
  server.board = board;
  window.history.replaceState(null, '', `/screen/${SESSION_ID}#token=${TOKEN}`);
  render(
    <BrowserRouter>
      <ScreenProvider sessionId={SESSION_ID}>
        <ScreenPage />
      </ScreenProvider>
    </BrowserRouter>,
  );
  await waitFor(() => { expect(fakeClients).toHaveLength(1); });
  act(() => { lastFakeClient().setStatus('online'); });
}

const overallTable = () => screen.getByRole('table', { name: /Общий рейтинг/ });
const bodyRows = (table: HTMLElement) => within(table).getAllByRole('row').slice(1);
const aliases = (table: HTMLElement) => bodyRows(table).map((row) => within(row).getAllByRole('cell')[1]?.textContent);

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  resetFakeRealtime();
  vi.mocked(openScreenAccess).mockResolvedValue({} as never);
  vi.mocked(getScreenSession).mockImplementation(() => Promise.resolve(server.screen));
  vi.mocked(getLeaderboard).mockImplementation(() =>
    server.board === null ? Promise.reject(aProblem(501, 'INTERNAL_ERROR')) : Promise.resolve(server.board),
  );
});
afterEach(() => {
  vi.useRealTimers();
  window.history.replaceState(null, '', '/');
});

describe('ScreenPage', () => {
  // Red when the head count is omitted.
  it('T30 lobby: QR code, code, head count, world title, waiting text, join URL; no buttons', async () => {
    await mount(aScreenSession('LOBBY'), null);

    expect(await screen.findByRole('img', { name: 'QR-код для входа в игру' })).toBeInTheDocument();
    expect(screen.getByText('ABC234')).toBeInTheDocument();
    expect(screen.getByText('Подключились: 3')).toBeInTheDocument();
    expect(screen.getByText('Робот-лабиринт')).toBeInTheDocument();
    expect(screen.getByText('Ждём начала занятия')).toBeInTheDocument();
    expect(screen.getByText('https://neurorobot.example/player/join?code=ABC234')).toBeInTheDocument();
    expect(screen.queryAllByRole('button')).toHaveLength(0);
  });

  // Red when the whole board is passed to the overall table.
  it('T31 active: three tables, 10 overall rows per page, paging every 10 s, nominations cut to 5', async () => {
    await mount(aScreenSession('ACTIVE'), aLongBoard(25));

    expect(await screen.findByText('Страница 1 из 3')).toBeInTheDocument();
    expect(screen.getByRole('table', { name: /Качество/ })).toBeInTheDocument();
    expect(screen.getByRole('table', { name: /Скорость/ })).toBeInTheDocument();
    expect(screen.getAllByText('Предварительно')).toHaveLength(3);
    expect(screen.getByText('Этап 1 — Архитектор')).toBeInTheDocument();
    expect(aliases(overallTable())).toEqual(Array.from({ length: 10 }, (_v, i) => `P${String(i + 1)}`));
    expect(bodyRows(screen.getByRole('table', { name: /Качество/ })).length).toBeLessThanOrEqual(5);

    await act(() => vi.advanceTimersByTimeAsync(10_500));

    expect(await screen.findByText('Страница 2 из 3')).toBeInTheDocument();
    expect(aliases(overallTable())).toEqual(Array.from({ length: 10 }, (_v, i) => `P${String(i + 11)}`));
  });

  // Red when the banner stays after the resume, or the message is rendered as HTML.
  it('T32 pause shows the banner with the literal message; resume removes it and keeps the board', async () => {
    await mount(aScreenSession('ACTIVE'), aLongBoard(3));
    await screen.findByRole('table', { name: /Общий рейтинг/ });
    const topic = `/topic/session.${SESSION_ID}`;

    server.screen = aScreenSession('ACTIVE', { session: { version: 6, paused: true, pauseMessage: '<b>Смотрим</b>' } });
    act(() => { lastFakeClient().emit(topic, anEvent('session.paused', 6, { session: server.screen.session })); });
    expect(await screen.findByText('Пауза')).toBeInTheDocument();
    expect(screen.getByText('<b>Смотрим</b>')).toBeInTheDocument();
    expect(document.querySelector('b')).toBeNull();

    server.screen = aScreenSession('ACTIVE', { session: { version: 7 } });
    act(() => { lastFakeClient().emit(topic, anEvent('session.resumed', 7, { session: server.screen.session })); });
    await waitFor(() => { expect(screen.queryByText('Пауза')).not.toBeInTheDocument(); });
    expect(overallTable()).toBeInTheDocument();
  });

  // Red when winners are shown while the board is not final, or the podium avatar is not in the SUCCESS state.
  it('T33 finished: winners with ties and the final label; a non-final board shows the pending text', async () => {
    const overall = [aBoardRow(1, 'Anna', 90), aBoardRow(1, 'Boris', 90), aBoardRow(3, 'Cleo', 70)];
    await mount(aScreenSession('FINISHED'), aLongBoard(3, { overall, final: true, preliminary: false }));

    const podium = (await screen.findByRole('heading', { name: 'Победители' })).closest('section') ?? document.body;
    expect(within(podium).getByText('Anna')).toBeInTheDocument();
    expect(within(podium).getByText('Boris')).toBeInTheDocument();
    expect(within(podium).getByText('Cleo')).toBeInTheDocument();
    expect(screen.getAllByText('Итог').length).toBeGreaterThan(0);
    expect(screen.queryByText('Подводим итоги…')).not.toBeInTheDocument();
    expect(within(podium).getByRole('img', { name: 'Robot Anna: Получилось!' })).toBeInTheDocument();
    expect(within(podium).queryByText('Ждёт')).not.toBeInTheDocument();
  });

  // Red when `completedStages > 0` is dropped (0.000 pupils on the podium) or the section renders for an empty podium.
  it('FT-11 finished: no successful pupil shows no podium', async () => {
    const none = Array.from({ length: 5 }, (_v, i) => ({ ...aBoardRow(1, `Z${String(i)}`, 0), completedStages: 0 }));
    await mount(aScreenSession('FINISHED'), aLongBoard(5, { overall: none, final: true, preliminary: false }));
    expect((await screen.findAllByText('Итог')).length).toBeGreaterThan(0);
    expect(screen.queryByRole('heading', { name: 'Победители' })).not.toBeInTheDocument();
  });

  it('FT-11b one successful pupil gives one podium card with that alias', async () => {
    const overall = [aBoardRow(1, 'Anna', 90), ...Array.from({ length: 4 }, (_v, i) => ({ ...aBoardRow(2, `Z${String(i)}`, 0), completedStages: 0 }))];
    await mount(aScreenSession('FINISHED'), aLongBoard(5, { overall, final: true, preliminary: false }));

    const podium = (await screen.findByRole('heading', { name: 'Победители' })).closest('section') ?? document.body;
    expect(within(podium).getAllByRole('listitem')).toHaveLength(1);
    expect(within(podium).getByText('Anna')).toBeInTheDocument();
  });

  it('T33 finished with a non-final board shows Подводим итоги… and no podium', async () => {
    await mount(aScreenSession('FINISHED'), aLongBoard(3));

    expect(await screen.findByText('Подводим итоги…')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Победители' })).not.toBeInTheDocument();
  });

  // Red when the final pages hold 10 rows (an alias is never seen) or the podium sits outside the left column.
  it('T48 final with 20 rows: pages of 5, every alias seen in 40 s, podium before the overall table before the nominations', async () => {
    await mount(aScreenSession('FINISHED'), aLongBoard(20, { final: true, preliminary: false }));
    const seen = new Set<string | null | undefined>();

    for (let page = 1; page <= 4; page += 1) {
      expect(await screen.findByText(`Страница ${String(page)} из 4`)).toBeInTheDocument();
      const rows = aliases(overallTable());
      expect(rows).toHaveLength(5);
      rows.forEach((alias) => seen.add(alias));
      await act(() => vi.advanceTimersByTimeAsync(10_000));
    }

    expect(seen.size).toBe(20);
    const podium = screen.getByRole('heading', { name: 'Победители' });
    const before = (a: Node, b: Node): boolean => (a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0;
    expect(before(podium, overallTable())).toBe(true);
    expect(before(overallTable(), screen.getByRole('table', { name: /Качество/ }))).toBe(true);
    const column = overallTable().closest('div');
    expect(column).toContainElement(podium);
    expect(column).not.toContainElement(screen.getByRole('table', { name: /Качество/ }));
  });

  // Red when only the notice is rendered.
  it('T34 cancelled: the notice and the last board stay', async () => {
    await mount(aScreenSession('CANCELLED'), aLongBoard(3));

    expect(await screen.findByText('Занятие отменено учителем')).toBeInTheDocument();
    expect(aliases(await screen.findByRole('table', { name: /Общий рейтинг/ }))).toEqual(['P1', 'P2', 'P3']);
  });

  // Red when the session id, the token or a participant id is printed.
  it.each([
    ['lobby', () => aScreenSession('LOBBY'), () => null],
    ['live', () => aScreenSession('ACTIVE'), () => aLongBoard(3)],
    ['final', () => aScreenSession('FINISHED'), () => aLongBoard(3, { final: true, preliminary: false })],
  ])('T35 %s shows no token, session id or participant id, and the URL has no fragment', async (name, session, board) => {
    await mount(session(), board());
    await screen.findByRole(name === 'lobby' ? 'img' : 'table', name === 'lobby' ? { name: /QR/ } : { name: /Общий рейтинг/ });

    const text = document.body.textContent;
    expect(text).not.toContain(TOKEN);
    expect(text).not.toContain(SESSION_ID);
    expect(text).not.toContain('p-P');
    expect(window.location.hash).toBe('');
  });

  // Red when empty tables replace the notice.
  it('T42 active with a 501 leaderboard shows the empty-board notice and no table', async () => {
    await mount(aScreenSession('ACTIVE'), null);

    expect(await screen.findByText('Пока нет результатов')).toBeInTheDocument();
    expect(screen.queryAllByRole('table')).toHaveLength(0);
  });

  // Red when an empty message element is rendered.
  it('T43 pause without a message shows the banner alone', async () => {
    await mount(aScreenSession('ACTIVE'), aLongBoard(3));
    await screen.findByRole('table', { name: /Общий рейтинг/ });

    server.screen = aScreenSession('ACTIVE', { session: { version: 6, paused: true, pauseMessage: null } });
    act(() => { lastFakeClient().emit(`/topic/session.${SESSION_ID}`, anEvent('session.paused', 6, { session: server.screen.session })); });

    const banner = (await screen.findByText('Пауза')).closest('div');
    expect(banner?.children).toHaveLength(1);
  });

  // Red when the raw error message is rendered.
  it.each([
    ['SCREEN_TOKEN_INVALID', 401, 'Ссылка проектора недействительна: учитель мог выдать новую. Откройте актуальную ссылку в панели учителя.'],
    ['SESSION_NOT_FOUND', 404, 'Занятие не найдено или уже удалено.'],
  ] as const)('T36 denied %s shows its text, the title, no button', async (code, status, text) => {
    vi.mocked(openScreenAccess).mockRejectedValue(aProblem(status, code));
    window.history.replaceState(null, '', `/screen/${SESSION_ID}#token=${TOKEN}`);
    render(
      <BrowserRouter>
        <ScreenProvider sessionId={SESSION_ID}>
          <ScreenPage />
        </ScreenProvider>
      </BrowserRouter>,
    );

    expect(await screen.findByText(text)).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'NeuroRobot' })).toBeInTheDocument();
    expect(screen.queryAllByRole('button')).toHaveLength(0);
    expect(fakeClients).toHaveLength(0);
  });

  // Red when three failed opens with REST answering do not end in the text of a projector that is not connected.
  it('CT-14 a socket refused three times while REST answers shows SCREEN_TEXTS.NOT_CONNECTED', async () => {
    await mount(aScreenSession('LOBBY'), null);
    const report = lastFakeClient().onFailedOpens;

    await act(async () => { report?.(1); await Promise.resolve(); });
    await act(async () => { report?.(2); await Promise.resolve(); });
    await act(async () => { report?.(3); await Promise.resolve(); });

    expect(await screen.findByText(SCREEN_TEXTS.NOT_CONNECTED)).toBeInTheDocument();
  });
});
