import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react';
import { BrowserRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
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
/** The deck's length, for the position text `n / N`. */
const DECK_LENGTH = String(LESSON_GUIDE_SLIDES.length);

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

const overallTable = () => screen.getByRole('table', { name: /Загальний рейтинг/ });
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

    expect(await screen.findByRole('img', { name: 'QR-код для входу в гру' })).toBeInTheDocument();
    expect(screen.getByText('ABC234')).toBeInTheDocument();
    expect(screen.getByText('Підключилися: 3')).toBeInTheDocument();
    expect(screen.getByText('Робот-лабіринт')).toBeInTheDocument();
    expect(screen.getByText('Чекаємо на початок заняття')).toBeInTheDocument();
    expect(screen.getByText('https://neurorobot.example/player/join?code=ABC234&lang=uk')).toBeInTheDocument();
    expect(screen.queryAllByRole('button')).toHaveLength(0);
  });

  // Red when the whole board is passed to the overall table.
  it('T31 active: three tables, 10 overall rows per page, paging every 10 s, nominations cut to 5', async () => {
    await mount(aScreenSession('ACTIVE'), aLongBoard(25));

    expect(await screen.findByText('Сторінка 1 з 3')).toBeInTheDocument();
    expect(screen.getByRole('table', { name: /Якість/ })).toBeInTheDocument();
    expect(screen.getByRole('table', { name: /Швидкість/ })).toBeInTheDocument();
    expect(screen.getAllByText('Попередньо')).toHaveLength(3);
    expect(screen.getByText('Етап 1 — Архітектор')).toBeInTheDocument();
    expect(aliases(overallTable())).toEqual(Array.from({ length: 10 }, (_v, i) => `P${String(i + 1)}`));
    expect(bodyRows(screen.getByRole('table', { name: /Якість/ })).length).toBeLessThanOrEqual(5);

    await act(() => vi.advanceTimersByTimeAsync(10_500));

    expect(await screen.findByText('Сторінка 2 з 3')).toBeInTheDocument();
    expect(aliases(overallTable())).toEqual(Array.from({ length: 10 }, (_v, i) => `P${String(i + 11)}`));
  });

  // Red when the banner stays after the resume, or the message is rendered as HTML.
  it('T32 pause shows the banner with the literal message; resume removes it and keeps the board', async () => {
    await mount(aScreenSession('ACTIVE'), aLongBoard(3));
    await screen.findByRole('table', { name: /Загальний рейтинг/ });
    const topic = `/topic/session.${SESSION_ID}`;

    server.screen = aScreenSession('ACTIVE', { session: { version: 6, paused: true, pauseMessage: '<b>Дивимось</b>' } });
    act(() => { lastFakeClient().emit(topic, anEvent('session.paused', 6, { session: server.screen.session })); });
    expect(await screen.findByText('Пауза')).toBeInTheDocument();
    expect(screen.getByText('<b>Дивимось</b>')).toBeInTheDocument();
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

    const podium = (await screen.findByRole('heading', { name: 'Переможці' })).closest('section') ?? document.body;
    expect(within(podium).getByText('Anna')).toBeInTheDocument();
    expect(within(podium).getByText('Boris')).toBeInTheDocument();
    expect(within(podium).getByText('Cleo')).toBeInTheDocument();
    expect(screen.getAllByText('Підсумок').length).toBeGreaterThan(0);
    expect(screen.queryByText('Підбиваємо підсумки…')).not.toBeInTheDocument();
    expect(within(podium).getByRole('img', { name: 'Robot Anna: Вийшло!' })).toBeInTheDocument();
    expect(within(podium).queryByText('Чекає')).not.toBeInTheDocument();
  });

  // Red when `completedStages > 0` is dropped (0.000 pupils on the podium) or the section renders for an empty podium.
  it('FT-11 finished: no successful pupil shows no podium', async () => {
    const none = Array.from({ length: 5 }, (_v, i) => ({ ...aBoardRow(1, `Z${String(i)}`, 0), completedStages: 0 }));
    await mount(aScreenSession('FINISHED'), aLongBoard(5, { overall: none, final: true, preliminary: false }));
    expect((await screen.findAllByText('Підсумок')).length).toBeGreaterThan(0);
    expect(screen.queryByRole('heading', { name: 'Переможці' })).not.toBeInTheDocument();
  });

  it('FT-11b one successful pupil gives one podium card with that alias', async () => {
    const overall = [aBoardRow(1, 'Anna', 90), ...Array.from({ length: 4 }, (_v, i) => ({ ...aBoardRow(2, `Z${String(i)}`, 0), completedStages: 0 }))];
    await mount(aScreenSession('FINISHED'), aLongBoard(5, { overall, final: true, preliminary: false }));

    const podium = (await screen.findByRole('heading', { name: 'Переможці' })).closest('section') ?? document.body;
    expect(within(podium).getAllByRole('listitem')).toHaveLength(1);
    expect(within(podium).getByText('Anna')).toBeInTheDocument();
  });

  it('T33 finished with a non-final board shows Підбиваємо підсумки… and no podium', async () => {
    await mount(aScreenSession('FINISHED'), aLongBoard(3));

    expect(await screen.findByText('Підбиваємо підсумки…')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Переможці' })).not.toBeInTheDocument();
  });

  // Red when the final pages hold 10 rows (an alias is never seen) or the podium sits outside the left column.
  it('T48 final with 20 rows: pages of 5, every alias seen in 40 s, podium before the overall table before the nominations', async () => {
    await mount(aScreenSession('FINISHED'), aLongBoard(20, { final: true, preliminary: false }));
    const seen = new Set<string | null | undefined>();

    for (let page = 1; page <= 4; page += 1) {
      expect(await screen.findByText(`Сторінка ${String(page)} з 4`)).toBeInTheDocument();
      const rows = aliases(overallTable());
      expect(rows).toHaveLength(5);
      rows.forEach((alias) => seen.add(alias));
      await act(() => vi.advanceTimersByTimeAsync(10_000));
    }

    expect(seen.size).toBe(20);
    const podium = screen.getByRole('heading', { name: 'Переможці' });
    const before = (a: Node, b: Node): boolean => (a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0;
    expect(before(podium, overallTable())).toBe(true);
    expect(before(overallTable(), screen.getByRole('table', { name: /Якість/ }))).toBe(true);
    const column = overallTable().closest('div');
    expect(column).toContainElement(podium);
    expect(column).not.toContainElement(screen.getByRole('table', { name: /Якість/ }));
  });

  // Red when only the notice is rendered.
  it('T34 cancelled: the notice and the last board stay', async () => {
    await mount(aScreenSession('CANCELLED'), aLongBoard(3));

    expect(await screen.findByText('Вчитель скасував заняття')).toBeInTheDocument();
    expect(aliases(await screen.findByRole('table', { name: /Загальний рейтинг/ }))).toEqual(['P1', 'P2', 'P3']);
  });

  // Red when `{lead}` is dropped from the `board === null` branch of ScreenBoard: the notice is gone with the board.
  it('FC-02 cancelled with a failed leaderboard request still shows the notice and no table', async () => {
    await mount(aScreenSession('CANCELLED'), null);

    expect(await screen.findByText('Вчитель скасував заняття')).toBeInTheDocument();
    expect(await screen.findByText('Поки що немає результатів')).toBeInTheDocument();
    expect(screen.queryAllByRole('table')).toHaveLength(0);
  });

  // Red when the session id, the token or a participant id is printed.
  it.each([
    ['lobby', () => aScreenSession('LOBBY'), () => null],
    ['live', () => aScreenSession('ACTIVE'), () => aLongBoard(3)],
    ['final', () => aScreenSession('FINISHED'), () => aLongBoard(3, { final: true, preliminary: false })],
  ])('T35 %s shows no token, session id or participant id, and the URL has no fragment', async (name, session, board) => {
    await mount(session(), board());
    await screen.findByRole(name === 'lobby' ? 'img' : 'table', name === 'lobby' ? { name: /QR/ } : { name: /Загальний рейтинг/ });

    const text = document.body.textContent;
    expect(text).not.toContain(TOKEN);
    expect(text).not.toContain(SESSION_ID);
    expect(text).not.toContain('p-P');
    expect(window.location.hash).toBe('');
  });

  // Red when empty tables replace the notice.
  it('T42 active with a 501 leaderboard shows the empty-board notice and no table', async () => {
    await mount(aScreenSession('ACTIVE'), null);

    expect(await screen.findByText('Поки що немає результатів')).toBeInTheDocument();
    expect(screen.queryAllByRole('table')).toHaveLength(0);
  });

  // Red when an empty message element is rendered.
  it('T43 pause without a message shows the banner alone', async () => {
    await mount(aScreenSession('ACTIVE'), aLongBoard(3));
    await screen.findByRole('table', { name: /Загальний рейтинг/ });

    server.screen = aScreenSession('ACTIVE', { session: { version: 6, paused: true, pauseMessage: null } });
    act(() => { lastFakeClient().emit(`/topic/session.${SESSION_ID}`, anEvent('session.paused', 6, { session: server.screen.session })); });

    const banner = (await screen.findByText('Пауза')).closest('div');
    expect(banner?.children).toHaveLength(1);
  });

  // Red when the raw error message is rendered.
  it.each([
    ['SCREEN_TOKEN_INVALID', 401, 'Посилання для проєктора недійсне: вчитель міг видати нове. Відкрийте актуальне посилання в панелі вчителя.'],
    ['SESSION_NOT_FOUND', 404, 'Заняття не знайдено або вже видалено.'],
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

  // Red when the switch is added to `ScreenHeader`: the projector must show no controls.
  it('C04 the projector page has no language switch', async () => {
    await mount(aScreenSession('LOBBY'), null);

    await screen.findByText('ABC234');
    expect(screen.queryByTestId('language-switch')).not.toBeInTheDocument();
  });

  // Red when `deckIndex` is always null, the phase condition is dropped or the deck does not replace the board.
  it('F21 a lobby with a presentation shows the deck without the QR code; events move and switch it off; an active session shows the deck in place of the board', async () => {
    const topic = `/topic/screen.${SESSION_ID}`;
    await mount(aScreenSession('LOBBY', { presentation: { slideIndex: 2, version: 1 } }), null);

    expect(await screen.findByTestId('guide-deck', undefined, { timeout: 5000 })).toBeInTheDocument();
    expect(screen.getByTestId('screen-deck')).toHaveAttribute('data-slide-index', '2');
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`3 / ${DECK_LENGTH}`);
    expect(screen.queryByRole('img', { name: SCREEN_TEXTS.QR_LABEL })).not.toBeInTheDocument();

    act(() => { lastFakeClient().emit(topic, anEvent('presentation.updated', 5, { slideIndex: 4, version: 2 })); });
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`5 / ${DECK_LENGTH}`);

    act(() => { lastFakeClient().emit(topic, anEvent('presentation.updated', 5, { slideIndex: null, version: 3 })); });
    expect(await screen.findByRole('img', { name: SCREEN_TEXTS.QR_LABEL })).toBeInTheDocument();
    expect(screen.queryByTestId('screen-deck')).not.toBeInTheDocument();

    cleanup();
    resetFakeRealtime();
    await mount(aScreenSession('ACTIVE', { presentation: { slideIndex: 0, version: 1 } }), aLongBoard(3));
    expect(await screen.findByTestId('guide-deck', undefined, { timeout: 5000 })).toBeInTheDocument();
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`1 / ${DECK_LENGTH}`);
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  // Red when the phase condition is dropped: the deck would stay over the final or the cancelled view.
  it('F22 finished and cancelled sessions with a presentation still held show their own view and no deck', async () => {
    await mount(aScreenSession('FINISHED', { presentation: { slideIndex: 3, version: 2 } }), aLongBoard(3, { final: true, preliminary: false }));
    expect(await screen.findByText(SCREEN_TEXTS.WINNERS)).toBeInTheDocument();
    expect(screen.queryByTestId('screen-deck')).not.toBeInTheDocument();

    cleanup();
    resetFakeRealtime();
    await mount(aScreenSession('CANCELLED', { presentation: { slideIndex: 3, version: 2 } }), aLongBoard(3));
    expect(await screen.findByText(SCREEN_TEXTS.CANCELLED)).toBeInTheDocument();
    expect(screen.queryByTestId('screen-deck')).not.toBeInTheDocument();
  });

  // Red when the version comparison is removed: a late event would bring the deck back after the snapshot said off.
  it('F23 an event older than the snapshot leaves the lobby; a reconnect snapshot with a newer slide switches to the deck', async () => {
    await mount(aScreenSession('LOBBY', { presentation: { slideIndex: null, version: 5 } }), null);
    expect(await screen.findByRole('img', { name: SCREEN_TEXTS.QR_LABEL })).toBeInTheDocument();

    act(() => { lastFakeClient().emit(`/topic/screen.${SESSION_ID}`, anEvent('presentation.updated', 5, { slideIndex: 1, version: 4 })); });
    expect(screen.getByRole('img', { name: SCREEN_TEXTS.QR_LABEL })).toBeInTheDocument();
    expect(screen.queryByTestId('screen-deck')).not.toBeInTheDocument();

    server.screen = aScreenSession('LOBBY', { presentation: { slideIndex: 4, version: 6 } });
    act(() => { lastFakeClient().setStatus('reconnecting'); });
    act(() => { lastFakeClient().setStatus('online'); });
    expect(await screen.findByTestId('guide-deck', undefined, { timeout: 5000 })).toBeInTheDocument();
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`5 / ${DECK_LENGTH}`);
  });
});
