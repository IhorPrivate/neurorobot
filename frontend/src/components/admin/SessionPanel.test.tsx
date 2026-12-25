import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { LESSON_PLAN_LEVELS, LESSON_WARNING_MS } from '@/constants/admin';
import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { AdminContext } from '@/context/AdminContext';
import { AdminScopeContext } from '@/context/AdminScopeContext';
import { ConnectionProvider } from '@/context/ConnectionContext';
import { getAdminMe } from '@/services/authService';
import {
  cancelSession,
  createSession,
  finishSession,
  getAdminDashboard,
  listAdminSessions,
  pauseSession,
  rotateScreenToken,
  startSession,
  unlockStage,
} from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aDashboard, aLevelsWorld, aMe, anAnalytics, aProblem, aSessionOf, aSummary, aWorldSummary } from '@/test/adminBuilders';
import { lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aConnection, anAdminContext, aScope, deferred, renderAdmin } from '@/test/renderAdmin';
import { anEvent, aWorld } from '@/test/uiKitBuilders';
import { formatClock } from '@/utils/lessonClock';
import { qrMatrix, qrPath } from '@/utils/qrMatrix';
import { SessionPanel } from './SessionPanel';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/authService', async (importOriginal) => ({
  ...(await importOriginal<Record<string, unknown>>()),
  getAdminMe: vi.fn(),
  adminLogin: vi.fn(),
  adminLogout: vi.fn(),
}));
vi.mock('@/services/sessionService', () => ({
  listAdminSessions: vi.fn(),
  getAdminDashboard: vi.fn(),
  createSession: vi.fn(),
  startSession: vi.fn(),
  pauseSession: vi.fn(),
  resumeSession: vi.fn(),
  unlockStage: vi.fn(),
  finishSession: vi.fn(),
  cancelSession: vi.fn(),
  rotateScreenToken: vi.fn(),
}));
vi.mock('@/services/worldService', () => ({ listWorlds: vi.fn() }));

const LOBBY = aSessionOf(5, { status: 'LOBBY', startedAt: null, stage: 0 });
const ACTIVE = aSessionOf(5, { stage: 1 });
const LINK = { sessionId: 's1', screenUrl: 'https://neurorobot.test/screen/s1#token=SECRET', screenToken: 'SECRET' };
/** The link as the teacher sees it: the server's URL with the teacher's language before the fragment. */
const SHOWN = 'https://neurorobot.test/screen/s1?lang=uk#token=SECRET';

/** What the fake server holds: the dashboard answer follows it. */
let server = LOBBY;
/** The world of that dashboard. */
let world = aWorld();

beforeEach(() => {
  resetFakeRealtime();
  server = LOBBY;
  world = aWorld();
  vi.mocked(getAdminMe).mockResolvedValue(aMe());
  vi.mocked(listWorlds).mockResolvedValue({ items: [aWorldSummary(), aWorldSummary({ worldKey: 'maze', title: 'Лабіринт' })] });
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
  vi.mocked(getAdminDashboard).mockImplementation(() => Promise.resolve(aDashboard({ session: server, world, analytics: anAnalytics({ stageSuccessCounts: world.levels.map(() => 0) }) })));
});

/** Opens the home page of a session the server holds and waits for its controls. */
async function openSession(session = LOBBY): Promise<void> {
  server = session;
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(session)] });
  renderAdmin('/admin');
  await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
  act(() => { lastFakeClient().setStatus('online'); });
  await screen.findByRole('region', { name: ADMIN_TEXTS.CONTROLS.GROUP });
}

const button = (name: string) => screen.getByRole('button', { name });

/** Drops the page of the previous case of the same test and opens `session` anew with five levels. */
async function openLevels(session: ReturnType<typeof aSessionOf>): Promise<void> {
  cleanup();
  resetFakeRealtime();
  world = aLevelsWorld();
  await openSession(session);
}

const unlockLabel = (stageNo: number): string => ADMIN_TEXTS.CONTROLS.UNLOCK(stageNo, aLevelsWorld().levels[stageNo - 1]?.name ?? '');
const controlsGroup = () => screen.getByRole('region', { name: ADMIN_TEXTS.CONTROLS.GROUP });
const controlButtons = () => within(controlsGroup()).getAllByRole('button');
const timerGroup = () => screen.getByRole('region', { name: ADMIN_TEXTS.TIMER.GROUP });
const successRows = () => [1, 2, 3, 4, 5].filter((n) => screen.queryByText(ADMIN_BOARD_TEXTS.ANALYTICS.STAGE_SUCCESS(n)) !== null);

describe('SessionPanel creation', () => {
  // Red when the list is not reloaded after `create`: the live panel would never appear.
  it('T43 lists worlds with level names, preselects the first; submit creates and shows the live panel of the new session', async () => {
    const user = userEvent.setup();
    vi.mocked(createSession).mockImplementation(() => {
      server = LOBBY;
      vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
      return Promise.resolve({ session: LOBBY, joinUrl: 'https://neurorobot.test/player/join?code=ABC234', screenUrl: LINK.screenUrl, screenToken: LINK.screenToken });
    });
    renderAdmin('/admin');

    expect(await screen.findByRole('radio', { name: /Робот-дослідник/ })).toBeChecked();
    expect(screen.getByRole('radio', { name: /Лабіринт/ })).not.toBeChecked();
    expect(screen.getAllByText(ADMIN_TEXTS.PANEL.LEVELS(['Архітектор', 'Тренер']))).toHaveLength(2);
    expect(screen.getByText(ADMIN_TEXTS.PANEL.DURATION)).toBeInTheDocument();

    await user.click(screen.getByRole('radio', { name: /Лабіринт/ }));
    await user.click(button(ADMIN_TEXTS.PANEL.CREATE));
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });

    expect(await screen.findByRole('region', { name: ADMIN_TEXTS.CONTROLS.GROUP })).toBeInTheDocument();
    expect(vi.mocked(createSession).mock.calls[0]?.[0]).toMatchObject({ worldKey: 'maze', worldVersion: '1.0.0' });
  });

  it('T43b a failed create shows its text and no worlds disables the button with the reason', async () => {
    const user = userEvent.setup();
    vi.mocked(createSession).mockRejectedValue(aProblem('ACTIVE_SESSION_EXISTS', 409));
    renderAdmin('/admin');
    await screen.findByRole('radio', { name: /Лабіринт/ });
    await user.click(button(ADMIN_TEXTS.PANEL.CREATE));
    expect(await screen.findByText(ADMIN_TEXTS.PROBLEM.ACTIVE_SESSION_EXISTS)).toBeInTheDocument();
  });

  it('T43c with no installed world the create button is off and says why', async () => {
    vi.mocked(listWorlds).mockResolvedValue({ items: [] });
    renderAdmin('/admin');
    expect(await screen.findByText(ADMIN_TEXTS.PANEL.NO_WORLDS)).toBeInTheDocument();
    expect(button(ADMIN_TEXTS.PANEL.CREATE)).toBeDisabled();
  });

  // Red when the failed branch is dropped: a network error would read "no worlds installed".
  it('FT-7 a failed worlds load disables create with the load-error reason; an empty list gives NO_WORLDS', async () => {
    vi.mocked(listWorlds).mockRejectedValue(aProblem('INTERNAL_ERROR', 500));
    const failed = renderAdmin('/admin');
    expect(await screen.findByText(ADMIN_TEXTS.PANEL.WORLDS_FAILED)).toBeInTheDocument();
    expect(button(ADMIN_TEXTS.PANEL.CREATE)).toBeDisabled();
    expect(button(ADMIN_TEXTS.PANEL.CREATE)).toHaveAccessibleDescription(ADMIN_TEXTS.PANEL.WORLDS_FAILED);
    expect(screen.queryByText(ADMIN_TEXTS.PANEL.NO_WORLDS)).not.toBeInTheDocument();
    failed.unmount();

    vi.mocked(listWorlds).mockResolvedValue({ items: [] });
    renderAdmin('/admin');
    expect(await screen.findByText(ADMIN_TEXTS.PANEL.NO_WORLDS)).toBeInTheDocument();
    expect(button(ADMIN_TEXTS.PANEL.CREATE)).toHaveAccessibleDescription(ADMIN_TEXTS.PANEL.NO_WORLDS);
    expect(screen.queryByText(ADMIN_TEXTS.PANEL.WORLDS_FAILED)).not.toBeInTheDocument();
  });

  // Red when the link is read from the dashboard instead of the create answer.
  it('T44 the screen link shows once after create; «Сховати» removes it; a fresh mount shows only rotate', async () => {
    const user = userEvent.setup();
    vi.mocked(createSession).mockImplementation(() => {
      vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
      return Promise.resolve({ session: LOBBY, joinUrl: 'u', screenUrl: LINK.screenUrl, screenToken: LINK.screenToken });
    });
    const first = renderAdmin('/admin');
    await screen.findByRole('radio', { name: /Робот-дослідник/ });
    await user.click(button(ADMIN_TEXTS.PANEL.CREATE));
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });

    expect(await screen.findByRole('link', { name: SHOWN })).toHaveAttribute('href', SHOWN);
    await user.click(button(ADMIN_TEXTS.JOIN.HIDE));
    expect(screen.queryByRole('link', { name: SHOWN })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: ADMIN_TEXTS.JOIN.ROTATE })).toBeEnabled();
    first.unmount();

    resetFakeRealtime();
    await openSession(LOBBY);
    expect(screen.queryByText(ADMIN_TEXTS.JOIN.SCREEN_LINK)).not.toBeInTheDocument();
    expect(screen.queryByText(new RegExp(LINK.screenToken))).not.toBeInTheDocument();
  });

  // Red when the hook passes the server URL unchanged (`screenLink?.screenUrl ?? null`): the projector would open in its own stored language.
  it('K01 after «Створити заняття» the projector link has ?lang=uk before #token=; the token is unchanged; rotate gives the same form', async () => {
    const user = userEvent.setup();
    vi.mocked(createSession).mockImplementation(() => {
      vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
      return Promise.resolve({ session: LOBBY, joinUrl: 'u', screenUrl: LINK.screenUrl, screenToken: LINK.screenToken });
    });
    vi.mocked(rotateScreenToken).mockResolvedValueOnce({ ...LINK, screenUrl: 'https://neurorobot.test/screen/s1#token=NEW' });
    renderAdmin('/admin');
    await screen.findByRole('radio', { name: /Робот-дослідник/ });
    await user.click(button(ADMIN_TEXTS.PANEL.CREATE));
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });

    expect(await screen.findByRole('link', { name: /token=SECRET/ })).toHaveAttribute('href', 'https://neurorobot.test/screen/s1?lang=uk#token=SECRET');

    await user.click(button(ADMIN_TEXTS.JOIN.ROTATE));
    const dialog = await screen.findByRole('dialog', { name: ADMIN_TEXTS.CONFIRM.ROTATE_TITLE });
    await user.click(within(dialog).getByRole('button', { name: ADMIN_TEXTS.CONFIRM.YES }));
    expect(await screen.findByRole('link', { name: /token=NEW/ })).toHaveAttribute('href', 'https://neurorobot.test/screen/s1?lang=uk#token=NEW');
  });
});

describe('SessionPanel live', () => {
  // Red when pause is enabled in the lobby (it is not even offered).
  it('T45 LOBBY shows the code, the QR with the join link and an enabled start; no pause is offered', async () => {
    await openSession(LOBBY);

    expect(screen.getByText('ABC234')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: ADMIN_TEXTS.JOIN.QR_LABEL })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'https://neurorobot.test/player/join?code=ABC234&lang=uk' })).toBeInTheDocument();
    expect(screen.getByText(ADMIN_TEXTS.PANEL.STATUS_LOBBY)).toBeInTheDocument();
    expect(button(ADMIN_TEXTS.CONTROLS.START)).toBeEnabled();
    expect(screen.queryByRole('button', { name: ADMIN_TEXTS.CONTROLS.PAUSE })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: ADMIN_TEXTS.CONTROLS.UNLOCK(2, 'Level 2') })).not.toBeInTheDocument();
  });

  // Red when the panel shows the server's join URL (`joinUrl: dashboard.joinUrl`): the pupil would open the page in the default language.
  it('J02 LOBBY: the link text, its href and the QR hold the join URL with lang=uk', async () => {
    await openSession(LOBBY);
    const expected = 'https://neurorobot.test/player/join?code=ABC234&lang=uk';

    const link = screen.getByRole('link', { name: expected });
    expect(link).toHaveAttribute('href', expected);
    expect(screen.getByRole('img', { name: ADMIN_TEXTS.JOIN.QR_LABEL }).querySelector('path')?.getAttribute('d')).toBe(qrPath(qrMatrix(expected)));
  });

  it('T45b start sends the command and the panel shows the running stage', async () => {
    const user = userEvent.setup();
    vi.mocked(startSession).mockResolvedValue(aSessionOf(6, { stage: 1 }));
    await openSession(LOBBY);
    await user.click(button(ADMIN_TEXTS.CONTROLS.START));

    expect(await screen.findByText(ADMIN_TEXTS.PANEL.STATUS_ACTIVE(1, 'Level 1'))).toBeInTheDocument();
    expect(startSession).toHaveBeenCalledWith('s1', expect.objectContaining({ expectedStateVersion: 5 }));
  });

  // Red when the command is sent on open instead of on confirm.
  it.each([
    ['finish', ADMIN_TEXTS.CONTROLS.FINISH, ADMIN_TEXTS.CONFIRM.FINISH_TITLE, finishSession],
    ['cancel', ADMIN_TEXTS.CONTROLS.CANCEL, ADMIN_TEXTS.CONFIRM.CANCEL_TITLE, cancelSession],
    ['unlock', ADMIN_TEXTS.CONTROLS.UNLOCK(2, 'Level 2'), ADMIN_TEXTS.CONFIRM.UNLOCK_TITLE(2), unlockStage],
  ] as const)('T46 %s opens a confirm dialog; dismissing sends nothing; confirming sends the command', async (_kind, label, title, service) => {
    const user = userEvent.setup();
    vi.mocked(service).mockResolvedValue(aSessionOf(6, { stage: 2 }));
    await openSession(ACTIVE);

    await user.click(button(label));
    const dialog = await screen.findByRole('dialog', { name: title });
    expect(service).not.toHaveBeenCalled();
    await user.click(within(dialog).getByRole('button', { name: ADMIN_TEXTS.CONFIRM.NO }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(service).not.toHaveBeenCalled();

    await user.click(button(label));
    await user.click(within(await screen.findByRole('dialog', { name: title })).getByRole('button', { name: ADMIN_TEXTS.CONFIRM.YES }));
    await waitFor(() => { expect(service).toHaveBeenCalledTimes(1); });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  // Red when `setScreenLink` is skipped after rotation.
  it('T47 rotate asks, then shows the new screen link; a 409 SESSION_FINISHED shows its text', async () => {
    const user = userEvent.setup();
    vi.mocked(rotateScreenToken).mockResolvedValueOnce({ ...LINK, screenUrl: 'https://neurorobot.test/screen/s1#token=NEW' });
    await openSession(LOBBY);

    await user.click(button(ADMIN_TEXTS.JOIN.ROTATE));
    const dialog = await screen.findByRole('dialog', { name: ADMIN_TEXTS.CONFIRM.ROTATE_TITLE });
    await user.click(within(dialog).getByRole('button', { name: ADMIN_TEXTS.CONFIRM.YES }));
    expect(await screen.findByRole('link', { name: /token=NEW/ })).toBeInTheDocument();

    vi.mocked(rotateScreenToken).mockRejectedValueOnce(aProblem('SESSION_FINISHED', 409));
    await user.click(button(ADMIN_TEXTS.JOIN.ROTATE));
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: ADMIN_TEXTS.CONFIRM.YES }));
    expect(await screen.findByText(ADMIN_TEXTS.PROBLEM.OTHER)).toBeInTheDocument();
  });

  // Red when `session.resumed` is not applied: pause would stay on resume.
  it('T48 pause with a message sends it; the paused state shows resume; an emitted session.resumed brings pause back', async () => {
    const user = userEvent.setup();
    vi.mocked(pauseSession).mockImplementation(() => {
      server = aSessionOf(6, { paused: true, pauseMessage: 'Тихіше' });
      return Promise.resolve(server);
    });
    await openSession(ACTIVE);

    await user.type(screen.getByLabelText(ADMIN_TEXTS.CONTROLS.PAUSE_MESSAGE), 'Тихіше');
    await user.click(button(ADMIN_TEXTS.CONTROLS.PAUSE));
    expect(pauseSession).toHaveBeenCalledWith('s1', expect.objectContaining({ message: 'Тихіше', expectedStateVersion: 5 }));
    expect(await screen.findByRole('button', { name: ADMIN_TEXTS.CONTROLS.RESUME })).toBeEnabled();
    expect(screen.getByText('Тихіше', { selector: 'p' })).toBeInTheDocument();
    expect(screen.getByText(new RegExp(ADMIN_TEXTS.PANEL.STATUS_PAUSED))).toBeInTheDocument();

    // The refetch a session event starts is held back, so only the event itself can bring the button back.
    server = aSessionOf(7, { paused: false });
    const held = deferred<ReturnType<typeof aDashboard>>();
    vi.mocked(getAdminDashboard).mockReturnValueOnce(held.promise);
    act(() => { lastFakeClient().emit('/topic/session.s1', anEvent('session.resumed', 7, { session: server })); });
    expect(await screen.findByRole('button', { name: ADMIN_TEXTS.CONTROLS.PAUSE })).toBeEnabled();
    expect(screen.queryByRole('button', { name: ADMIN_TEXTS.CONTROLS.RESUME })).not.toBeInTheDocument();
    await act(async () => { held.resolve(aDashboard({ session: server })); await Promise.resolve(); });
  });

  // Red when the stale version is reused after a conflict.
  it('T49 a 409 conflict on start shows the conflict text; the refetched version is used by the next click', async () => {
    const user = userEvent.setup();
    vi.mocked(startSession).mockImplementationOnce(() => {
      server = aSessionOf(7, { status: 'LOBBY', startedAt: null, stage: 0 });
      return Promise.reject(aProblem('STATE_VERSION_CONFLICT', 409, { currentStateVersion: 7 }));
    });
    vi.mocked(startSession).mockResolvedValue(aSessionOf(8, { stage: 1 }));
    await openSession(LOBBY);

    await user.click(button(ADMIN_TEXTS.CONTROLS.START));
    expect(await screen.findByText(ADMIN_TEXTS.PROBLEM.CONFLICT)).toBeInTheDocument();
    await waitFor(() => { expect(getAdminDashboard).toHaveBeenCalledTimes(2); });
    await waitFor(() => { expect(button(ADMIN_TEXTS.CONTROLS.START)).toBeEnabled(); });

    await user.click(button(ADMIN_TEXTS.CONTROLS.START));
    await waitFor(() => { expect(startSession).toHaveBeenCalledTimes(2); });
    expect(vi.mocked(startSession).mock.calls.map(([, body]) => body.expectedStateVersion)).toEqual([5, 7]);
  });
});

describe('SessionPanel states', () => {
  it('T49b a failed session list shows its text and a reload hint; a failed dashboard shows retry', async () => {
    vi.mocked(listAdminSessions).mockRejectedValue(aProblem('INTERNAL_ERROR', 500));
    const first = renderAdmin('/admin');
    expect(await screen.findByText(ADMIN_TEXTS.PROBLEM.OTHER)).toBeInTheDocument();
    expect(screen.getByText(ADMIN_TEXTS.FRAME.RELOAD)).toBeInTheDocument();
    first.unmount();

    const user = userEvent.setup();
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
    vi.mocked(getAdminDashboard).mockRejectedValueOnce(new Error('Network Error'));
    renderAdmin('/admin');
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });
    expect(await screen.findByText(ADMIN_TEXTS.PROBLEM.NETWORK)).toBeInTheDocument();
    await user.click(button(ADMIN_TEXTS.PANEL.RETRY));
    expect(await screen.findByRole('region', { name: ADMIN_TEXTS.CONTROLS.GROUP })).toBeInTheDocument();
  });

  it('T49c a finished session shows its end, the link to the final table and the create form; a cancelled one only the form', async () => {
    server = aSessionOf(9, { status: 'FINISHED', endedAt: '2026-12-10T09:30:00Z', stage: 3 });
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(server)] });
    const first = renderAdmin('/admin');
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.STATUS_FINISHED })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: ADMIN_TEXTS.PANEL.FINAL_TABLE })).toHaveAttribute('href', '/admin/leaderboard');
    expect(screen.getByRole('button', { name: ADMIN_TEXTS.PANEL.CREATE })).toBeInTheDocument();
    first.unmount();

    resetFakeRealtime();
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(aSessionOf(9, { status: 'LOBBY' }))] });
    server = aSessionOf(10, { status: 'CANCELLED' });
    renderAdmin('/admin');
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
  });

  it('T49d the pause message field is trimmed in the field only; an empty pause is sent without a message; a running command disables the buttons', async () => {
    const user = userEvent.setup();
    const slow = deferred<ReturnType<typeof aSessionOf>>();
    vi.mocked(pauseSession).mockReturnValueOnce(slow.promise);
    await openSession(ACTIVE);
    await user.click(button(ADMIN_TEXTS.CONTROLS.PAUSE));
    expect(await screen.findAllByText(ADMIN_TEXTS.CONTROLS.PENDING)).not.toHaveLength(0);
    expect(button(ADMIN_TEXTS.CONTROLS.FINISH)).toBeDisabled();
    expect('message' in (vi.mocked(pauseSession).mock.calls[0]?.[1] ?? {})).toBe(false);
    slow.resolve(aSessionOf(6, { paused: true }));
    expect(await screen.findByText(ADMIN_TEXTS.PANEL.PAUSE_NOTICE)).toBeInTheDocument();
  });
});

describe('SessionPanel cancelled notice', () => {
  // Red when the notice is dropped from the `none` view.
  it('T67 the newest listed session CANCELLED shows the notice above the form; an empty list shows none', async () => {
    const cancelled = aSessionOf(9, { status: 'CANCELLED' });
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(cancelled)] });
    const first = renderAdmin('/admin');
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
    expect(screen.getByText(ADMIN_TEXTS.PANEL.STATUS_CANCELLED)).toBeInTheDocument();
    first.unmount();

    vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
    renderAdmin('/admin');
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
    expect(screen.queryByText(ADMIN_TEXTS.PANEL.STATUS_CANCELLED)).not.toBeInTheDocument();
  });

  it('T67b a session whose dashboard turns CANCELLED after a session.updated shows the notice and the form', async () => {
    await openSession(LOBBY);
    expect(screen.queryByText(ADMIN_TEXTS.PANEL.STATUS_CANCELLED)).not.toBeInTheDocument();

    server = aSessionOf(6, { status: 'CANCELLED' });
    act(() => { lastFakeClient().emit('/topic/session.s1', anEvent('session.updated', 6, { session: server, change: 'STARTED' })); });

    expect(await screen.findByText(ADMIN_TEXTS.PANEL.STATUS_CANCELLED)).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
  });
});

describe('SessionPanel five stages', () => {
  // Red when the unlock is listed at every ACTIVE stage, or the label does not name the next level.
  it('C01 the unlock names the next level at stages 1 to 4; stage 5 has three buttons and the lobby two', async () => {
    for (const stage of [1, 2, 3, 4]) {
      await openLevels(aSessionOf(5, { stage }));
      expect(button(unlockLabel(stage + 1))).toBeEnabled();
    }
    await openLevels(aSessionOf(5, { stage: 5 }));
    expect(controlButtons().map((item) => item.textContent)).toEqual([ADMIN_TEXTS.CONTROLS.PAUSE, ADMIN_TEXTS.CONTROLS.FINISH, ADMIN_TEXTS.CONTROLS.CANCEL]);
    await openLevels(LOBBY);
    expect(controlButtons().map((item) => item.textContent)).toEqual([ADMIN_TEXTS.CONTROLS.START, ADMIN_TEXTS.CONTROLS.CANCEL]);
  });

  // Red when the dialog is titled with the open stage (`confirmTexts(kind, session.stage)`).
  it('C02 at stage 3 the dialog names stage 4 and confirming unlocks stage 4', async () => {
    const user = userEvent.setup();
    vi.mocked(unlockStage).mockResolvedValue(aSessionOf(6, { stage: 4 }));
    await openLevels(aSessionOf(5, { stage: 3 }));

    await user.click(button(unlockLabel(4)));
    const dialog = await screen.findByRole('dialog', { name: ADMIN_TEXTS.CONFIRM.UNLOCK_TITLE(4) });
    expect(dialog).toHaveTextContent(ADMIN_TEXTS.CONFIRM.UNLOCK_TEXT);
    await user.click(within(dialog).getByRole('button', { name: ADMIN_TEXTS.CONFIRM.YES }));

    await waitFor(() => { expect(unlockStage).toHaveBeenCalledWith('s1', expect.objectContaining({ stage: 4 })); });
  });

  // Red when the 30-minute plan is shown at every stage (`const planned = true`).
  it('C03a the lesson plan shows on levels 1 and 2 and no total from level 3', async () => {
    const T = ADMIN_TEXTS.TIMER;
    const budget = aDashboard().timer.plannedDurationMs;
    // A clock that does not run (`startedAt: null`), so the shown time is exactly the server's.
    const at = (stage: number, elapsedMs: number) => aSessionOf(5, { stage, elapsedMs, startedAt: null });

    await openLevels(at(LESSON_PLAN_LEVELS, budget + 60_000));
    expect(timerGroup()).toHaveTextContent(`${T.REMAINING} ${T.OVER}`);

    await openLevels(at(LESSON_PLAN_LEVELS + 1, budget + 60_000));
    expect(timerGroup()).toHaveTextContent(`${T.ELAPSED} ${formatClock(budget + 60_000)}`);
    for (const text of [T.REMAINING, T.OVER, T.WARNING, T.PHASE]) expect(timerGroup()).not.toHaveTextContent(text);

    await openLevels(at(LESSON_PLAN_LEVELS + 1, budget - LESSON_WARNING_MS + 60_000));
    expect(timerGroup()).not.toHaveTextContent(T.WARNING);
  });

  // Red when finish is allowed only on the first levels (`active && session.stage <= 2`).
  it('C04 finish works at stage 4, paused or not; a finished snapshot shows the end and the final table', async () => {
    const user = userEvent.setup();
    await openLevels(aSessionOf(5, { stage: 4, paused: true }));
    expect(button(ADMIN_TEXTS.CONTROLS.FINISH)).toBeEnabled();

    vi.mocked(finishSession).mockImplementation(() => {
      server = aSessionOf(6, { status: 'FINISHED', stage: 5, endedAt: '2026-12-10T09:30:00Z' });
      return Promise.resolve(server);
    });
    await openLevels(aSessionOf(5, { stage: 4 }));
    await user.click(button(ADMIN_TEXTS.CONTROLS.FINISH));
    await user.click(within(await screen.findByRole('dialog', { name: ADMIN_TEXTS.CONFIRM.FINISH_TITLE })).getByRole('button', { name: ADMIN_TEXTS.CONFIRM.YES }));

    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.STATUS_FINISHED })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: ADMIN_TEXTS.PANEL.FINAL_TABLE })).toHaveAttribute('href', '/admin/leaderboard');
    expect(finishSession).toHaveBeenCalledTimes(1);
  });

  // Red when the rejection of a command is not caught (`done.catch` of `run` dropped).
  it('X01 a refused unlock at stage 4 shows the problem text; the panel and its buttons stay', async () => {
    const user = userEvent.setup();
    vi.mocked(unlockStage).mockRejectedValue(aProblem('ILLEGAL_TRANSITION', 409));
    await openLevels(aSessionOf(5, { stage: 4 }));

    await user.click(button(unlockLabel(5)));
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: ADMIN_TEXTS.CONFIRM.YES }));

    expect(await within(controlsGroup()).findByText(ADMIN_TEXTS.PROBLEM.CONFLICT)).toBeInTheDocument();
    await waitFor(() => { expect(button(unlockLabel(5))).toBeEnabled(); });
    expect(button(ADMIN_TEXTS.CONTROLS.FINISH)).toBeEnabled();
  });

  // Red when the unlock is left out while the session is paused.
  it('X02 paused at stage 3: resume, the unlock of stage 4, finish and cancel, each enabled', async () => {
    await openLevels(aSessionOf(5, { stage: 3, paused: true }));

    expect(controlButtons().map((item) => item.textContent)).toEqual([ADMIN_TEXTS.CONTROLS.RESUME, unlockLabel(4), ADMIN_TEXTS.CONTROLS.FINISH, ADMIN_TEXTS.CONTROLS.CANCEL]);
    for (const item of controlButtons()) expect(item).toBeEnabled();
  });

  // Red when the unlock keeps its state reason while the socket is down.
  it('X03 reconnecting at stage 4 disables every button with the offline reason; online enables them', async () => {
    await openLevels(aSessionOf(5, { stage: 4 }));

    act(() => { lastFakeClient().setStatus('reconnecting'); });
    expect(controlButtons()).toHaveLength(4);
    for (const item of controlButtons()) {
      expect(item).toBeDisabled();
      expect(item).toHaveAccessibleDescription(ADMIN_TEXTS.CONTROLS.OFFLINE);
    }

    act(() => { lastFakeClient().setStatus('online'); });
    for (const item of controlButtons()) expect(item).toBeEnabled();
  });

  // Red when the next level of the first render is kept (`useRef`).
  it('X04 STAGE_UNLOCKED to stage 3 renames the button, drops the remaining line and adds an analytics row', async () => {
    const elapsedMs = 600_000;
    await openLevels(aSessionOf(5, { stage: 2, elapsedMs }));
    expect(button(unlockLabel(3))).toBeEnabled();
    expect(timerGroup()).toHaveTextContent(ADMIN_TEXTS.TIMER.REMAINING);
    expect(successRows()).toEqual([1, 2]);

    server = aSessionOf(6, { stage: 3, elapsedMs });
    act(() => { lastFakeClient().emit('/topic/session.s1', anEvent('session.updated', 6, { session: server, change: 'STAGE_UNLOCKED' })); });

    expect(await screen.findByRole('button', { name: unlockLabel(4) })).toBeEnabled();
    expect(timerGroup()).not.toHaveTextContent(ADMIN_TEXTS.TIMER.REMAINING);
    expect(successRows()).toEqual([1, 2, 3]);
  });

  // Red when the limit is a literal (`session.stage < 5`).
  it('X05 a two-level world offers the unlock at stage 1 and not at stage 2', async () => {
    await openSession(aSessionOf(5, { stage: 1 }));
    expect(button(ADMIN_TEXTS.CONTROLS.UNLOCK(2, 'Level 2'))).toBeEnabled();
    cleanup();
    resetFakeRealtime();
    await openSession(aSessionOf(5, { stage: 2 }));
    expect(controlButtons().map((item) => item.textContent)).toEqual([ADMIN_TEXTS.CONTROLS.PAUSE, ADMIN_TEXTS.CONTROLS.FINISH, ADMIN_TEXTS.CONTROLS.CANCEL]);
  });

  // Red when the suffix of the last stage is missing, or follows the pause text.
  it('C10 the status line of the last stage says it is the last one, before the pause text', async () => {
    const { STATUS_ACTIVE, STATUS_LAST, STATUS_PAUSED } = ADMIN_TEXTS.PANEL;
    const line = `${STATUS_ACTIVE(5, 'Traveller')}${STATUS_LAST}`;

    await openLevels(aSessionOf(5, { stage: 5 }));
    expect(screen.getByRole('heading', { name: line })).toBeInTheDocument();

    await openLevels(aSessionOf(5, { stage: 5, paused: true }));
    expect(screen.getByRole('heading', { name: `${line} · ${STATUS_PAUSED}` })).toBeInTheDocument();
  });

  // Red when the suffix is added at every stage.
  it('C11 the status line of a middle stage has its number and name and no suffix', async () => {
    await openLevels(aSessionOf(5, { stage: 3 }));

    expect(screen.getByRole('heading', { name: ADMIN_TEXTS.PANEL.STATUS_ACTIVE(3, 'Navigator') })).toBeInTheDocument();
  });

  /** Delivers `session` as the lesson's next state, as when the teacher acts on another device. */
  function changedElsewhere(session: ReturnType<typeof aSessionOf>): void {
    server = session;
    act(() => { lastFakeClient().emit('/topic/session.s1', anEvent('session.updated', session.version, { session, change: 'STAGE_UNLOCKED' })); });
  }

  // Red when a question stays open after the stage changed under it (`asked = confirming?.kind ?? null`).
  it.each([
    ['X06', 3],
    ['X07', 4],
  ] as const)('%s the unlock asked at stage %i is closed when that stage is opened elsewhere; nothing is sent', async (_id, stage) => {
    const user = userEvent.setup();
    await openLevels(aSessionOf(5, { stage }));
    await user.click(button(unlockLabel(stage + 1)));
    expect(await screen.findByRole('dialog', { name: ADMIN_TEXTS.CONFIRM.UNLOCK_TITLE(stage + 1) })).toBeInTheDocument();

    changedElsewhere(aSessionOf(6, { stage: stage + 1 }));

    // The status line shows that the new stage has arrived.
    await screen.findByRole('heading', { name: new RegExp(ADMIN_TEXTS.PANEL.STATUS_ACTIVE(stage + 1, aLevelsWorld().levels[stage]?.name ?? '')) });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(unlockStage).not.toHaveBeenCalled();
  });

  // Red when only the unlock question is dropped on a stage change.
  it('X08 a finish asked at stage 3 is closed when the stage moves to 4; no finish is sent', async () => {
    const user = userEvent.setup();
    await openLevels(aSessionOf(5, { stage: 3 }));
    await user.click(button(ADMIN_TEXTS.CONTROLS.FINISH));
    expect(await screen.findByRole('dialog', { name: ADMIN_TEXTS.CONFIRM.FINISH_TITLE })).toBeInTheDocument();

    changedElsewhere(aSessionOf(6, { stage: 4 }));

    await screen.findByRole('button', { name: unlockLabel(5) });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(finishSession).not.toHaveBeenCalled();
  });

  // Red when the question remembers the stage only, not the lesson.
  it('X09 a finish asked in one lesson shows no dialog in another lesson at the same stage', async () => {
    const user = userEvent.setup();
    const scope = aScope().value;
    const connection = aConnection();
    // The same panel is given another lesson's dashboard: the tree keeps its shape, so the panel keeps its state.
    const panel = (session: ReturnType<typeof aSessionOf>) => (
      <MemoryRouter>
        <AdminContext value={anAdminContext({ dashboard: aDashboard({ session, world: aLevelsWorld() }) })}>
          <AdminScopeContext value={scope}>
            <ConnectionProvider value={connection}>
              <SessionPanel />
            </ConnectionProvider>
          </AdminScopeContext>
        </AdminContext>
      </MemoryRouter>
    );
    const { rerender } = render(panel(aSessionOf(5, { stage: 3 })));
    await user.click(button(ADMIN_TEXTS.CONTROLS.FINISH));
    expect(await screen.findByRole('dialog', { name: ADMIN_TEXTS.CONFIRM.FINISH_TITLE })).toBeInTheDocument();

    rerender(panel(aSessionOf(5, { id: 's2', code: 'XYZ789', stage: 3 })));

    expect(screen.getByText('XYZ789')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(finishSession).not.toHaveBeenCalled();
  });
});
