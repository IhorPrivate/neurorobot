import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { adminLogin, adminLogout, getAdminMe } from '@/services/authService';
import { getAdminDashboard, listAdminSessions, startSession } from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aDashboard, aMe, aProblem, aSessionOf, aSummary, aWorldSummary } from '@/test/adminBuilders';
import { lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { renderAdmin } from '@/test/renderAdmin';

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

const LOBBY = aSessionOf(5, { status: 'LOBBY', startedAt: null });

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(listWorlds).mockResolvedValue({ items: [aWorldSummary()] });
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
});

/** Logged in with a lobby session whose socket is online and whose dashboard is loaded. */
async function openLiveHome(): Promise<void> {
  vi.mocked(getAdminMe).mockResolvedValue(aMe());
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
  vi.mocked(getAdminDashboard).mockResolvedValue(aDashboard({ session: LOBBY }));
  renderAdmin('/admin');
  await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
  act(() => { lastFakeClient().setStatus('online'); });
  await screen.findByRole('region', { name: ADMIN_TEXTS.CONTROLS.GROUP });
}

describe('AdminRoutes gate', () => {
  // Red when the outlet is rendered while the admin is null.
  it('T39 /admin with getAdminMe 401 lands on the login page and keeps `from`', async () => {
    let calls = 0;
    vi.mocked(getAdminMe).mockImplementation(() => (++calls <= 2 ? Promise.reject(aProblem('UNAUTHENTICATED', 401)) : Promise.resolve(aMe())));
    vi.mocked(adminLogin).mockResolvedValue(aMe());
    const user = userEvent.setup();
    renderAdmin('/admin/leaderboard');

    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_TEXTS.LOGIN.TITLE })).toBeInTheDocument();
    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.USERNAME), 'teacher');
    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.PASSWORD), 'long-enough-password');
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.LOGIN.SUBMIT }));

    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_BOARD_TEXTS.LEADERBOARD.TITLE })).toBeInTheDocument();
  });

  it('T39b shows a checking text first, and a reload hint when the identity check fails with a server error', async () => {
    vi.mocked(getAdminMe).mockRejectedValue(aProblem('INTERNAL_ERROR', 500));
    renderAdmin('/admin');
    expect(screen.getByText(ADMIN_TEXTS.FRAME.CHECKING)).toBeInTheDocument();
    expect(await screen.findByText(new RegExp(ADMIN_TEXTS.FRAME.RELOAD))).toBeInTheDocument();
  });

  // Red when `*` is put inside the gate: the identity check would run for an unknown path.
  it('T40 /admin/login when logged in goes to /admin; /admin/unknown shows not-found without calling getAdminMe', async () => {
    vi.mocked(getAdminMe).mockResolvedValue(aMe());
    renderAdmin('/admin/login');
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
  });

  it('T40b an unknown path shows the not-found page and never asks who is logged in', () => {
    renderAdmin('/admin/unknown');
    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
    expect(getAdminMe).not.toHaveBeenCalled();
  });

  it('T40c the header shows the teacher, links the two sections and logs out to the login page', async () => {
    vi.mocked(getAdminMe).mockResolvedValueOnce(aMe({ username: 'ivanov' })).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    vi.mocked(adminLogout).mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderAdmin('/admin');

    expect(await screen.findByText('ivanov')).toBeInTheDocument();
    const nav = screen.getByRole('navigation', { name: ADMIN_TEXTS.FRAME.NAV });
    expect(within(nav).getByRole('link', { name: ADMIN_TEXTS.FRAME.SESSION })).toHaveAttribute('href', '/admin');
    expect(within(nav).getByRole('link', { name: ADMIN_TEXTS.FRAME.LEADERBOARD })).toHaveAttribute('href', '/admin/leaderboard');
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.FRAME.LOGOUT }));
    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_TEXTS.LOGIN.TITLE })).toBeInTheDocument();
  });
});

describe('AdminRoutes later 401', () => {
  // Red when `admin` null is ignored in `AdminFrame`.
  it('T41 a 401 on the session list, on the dashboard load or on a command shows the login page', async () => {
    vi.mocked(getAdminMe).mockResolvedValueOnce(aMe()).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    vi.mocked(listAdminSessions).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    renderAdmin('/admin');
    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_TEXTS.LOGIN.TITLE })).toBeInTheDocument();
  });

  it('T41b a 401 on the dashboard load after login shows the login page', async () => {
    vi.mocked(getAdminMe).mockResolvedValueOnce(aMe()).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
    vi.mocked(getAdminDashboard).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    renderAdmin('/admin');
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });
    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_TEXTS.LOGIN.TITLE })).toBeInTheDocument();
  });

  it('T41c a 401 on a command after login shows the login page', async () => {
    const user = userEvent.setup();
    await openLiveHome();
    vi.mocked(getAdminMe).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    vi.mocked(startSession).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.CONTROLS.START }));
    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_TEXTS.LOGIN.TITLE })).toBeInTheDocument();
  });
});

describe('AdminRoutes offline view', () => {
  // Red when commands stay enabled while the socket is lost.
  it.each([
    ['reconnecting', NETWORK_TEXTS.RECONNECTING],
    ['offline', NETWORK_TEXTS.OFFLINE],
  ] as const)('T50 %s shows the banner, disables commands with the reason, keeps the dashboard; retry loads again', async (status, text) => {
    const user = userEvent.setup();
    await openLiveHome();
    act(() => { lastFakeClient().setStatus(status); });

    expect(await screen.findByText(text)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: ADMIN_TEXTS.CONTROLS.START })).toBeDisabled();
    expect(screen.getAllByText(ADMIN_TEXTS.CONTROLS.OFFLINE).length).toBeGreaterThan(0);
    expect(screen.getByText('ABC234')).toBeInTheDocument();

    vi.mocked(getAdminDashboard).mockClear();
    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.RETRY }));
    await waitFor(() => { expect(getAdminDashboard).toHaveBeenCalledTimes(1); });
  });
});

describe('AdminRoutes socket fallback', () => {
  it('T50b with the socket not online four seconds after mount the dashboard is loaded once anyway', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      vi.mocked(getAdminMe).mockResolvedValue(aMe());
      vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
      vi.mocked(getAdminDashboard).mockResolvedValue(aDashboard({ session: LOBBY }));
      renderAdmin('/admin');
      await screen.findByText(ADMIN_TEXTS.PANEL.LOADING);
      await act(async () => { await vi.advanceTimersByTimeAsync(500); });
      expect(getAdminDashboard).not.toHaveBeenCalled();
      await act(async () => { await vi.advanceTimersByTimeAsync(4100); });
      await waitFor(() => { expect(getAdminDashboard).toHaveBeenCalledTimes(1); });
      expect(await screen.findByRole('region', { name: ADMIN_TEXTS.CONTROLS.GROUP })).toBeInTheDocument();
    } finally {
      vi.useRealTimers();
    }
  });
});
