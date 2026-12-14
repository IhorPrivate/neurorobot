import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { inspectAttempts, inspectModel, inspectModelDiff, inspectModelVersions } from '@/services/inspectorService';
import { rotateScreenToken } from '@/services/sessionService';
import { aDashboard, anAttempt, aModel, aRow, aSessionOf, aVersion, participantIdOf } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { openAdmin } from '@/test/renderAdmin';
import { aDiff } from '@/test/uiKitBuilders';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/authService', async (importOriginal) => ({ ...(await importOriginal<Record<string, unknown>>()), getAdminMe: vi.fn(), adminLogin: vi.fn(), adminLogout: vi.fn() }));
vi.mock('@/services/sessionService', () => ({
  listAdminSessions: vi.fn(),
  getAdminDashboard: vi.fn(),
  rotateScreenToken: vi.fn(),
  startSession: vi.fn(),
  pauseSession: vi.fn(),
  resumeSession: vi.fn(),
  unlockStage: vi.fn(),
  finishSession: vi.fn(),
  cancelSession: vi.fn(),
  createSession: vi.fn(),
}));
vi.mock('@/services/worldService', () => ({ listWorlds: vi.fn() }));
vi.mock('@/services/inspectorService', () => ({
  inspectModel: vi.fn(),
  inspectModelVersions: vi.fn(),
  inspectModelDiff: vi.fn(),
  inspectAttempts: vi.fn(),
  inspectAttemptReplay: vi.fn(),
}));

const TOKEN = 'TOPSECRET-SCREEN-TOKEN';
const LOBBY = aSessionOf(5, { status: 'LOBBY', startedAt: null, stage: 0 });

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(inspectModel).mockResolvedValue(aModel());
  vi.mocked(inspectModelVersions).mockResolvedValue({ items: [aVersion('model-1', 1, { current: true })] });
  vi.mocked(inspectAttempts).mockResolvedValue({ items: [anAttempt('a1')] });
  vi.mocked(inspectModelDiff).mockResolvedValue(aDiff());
});

const consoleSpies = () => (['log', 'info', 'warn', 'error', 'debug'] as const).map((name) => vi.spyOn(console, name).mockImplementation(() => undefined));
const printed = (spies: ReturnType<typeof consoleSpies>) => JSON.stringify(spies.flatMap((spy) => spy.mock.calls));

describe('AdminHomePage privacy', () => {
  // Red when `screenToken` is printed outside the link (in JoinPanel) or logged.
  it('T59 the token is only inside the once-shown link, no participant id is text, and the console gets no token', async () => {
    const spies = consoleSpies();
    const user = userEvent.setup();
    vi.mocked(rotateScreenToken).mockResolvedValue({ sessionId: 's1', screenUrl: `https://neurorobot.test/screen/s1#token=${TOKEN}`, screenToken: TOKEN });
    await openAdmin(aDashboard({ session: LOBBY, participants: [aRow('Anna')] }));
    await screen.findByRole('region', { name: ADMIN_TEXTS.CONTROLS.GROUP });
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.JOIN.ROTATE }));
    await user.click(await screen.findByRole('button', { name: ADMIN_TEXTS.CONFIRM.YES }));

    const link = await screen.findByRole('link', { name: new RegExp(TOKEN) });
    expect(screen.getAllByText(new RegExp(TOKEN))).toEqual([link]);
    expect(document.body.textContent).not.toContain(participantIdOf('Anna'));

    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.JOIN.HIDE }));
    expect(document.body.innerHTML).not.toContain(TOKEN);
    expect(printed(spies)).not.toContain(TOKEN);
  });

  it('T59b the inspector page shows no participant id as text and no token', async () => {
    const spies = consoleSpies();
    await openAdmin(aDashboard({ session: LOBBY, participants: [aRow('Anna')] }), `/admin/participants/${participantIdOf('Anna')}`);
    await screen.findByRole('heading', { level: 1, name: 'Anna' });
    expect(document.body.textContent).not.toContain(participantIdOf('Anna'));
    expect(document.body.innerHTML).not.toContain(TOKEN);
    expect(printed(spies)).not.toContain(participantIdOf('Anna'));
  });

  it('T59c the home page of a session shows the board and the leaderboard link', async () => {
    await openAdmin(aDashboard({ session: LOBBY, participants: [aRow('Anna')] }));
    expect(await screen.findByRole('link', { name: ADMIN_BOARD_TEXTS.LEADERBOARD.OPEN })).toHaveAttribute('href', '/admin/leaderboard');
    expect(screen.getByRole('table', { name: ADMIN_BOARD_TEXTS.TABLE.TITLE })).toBeInTheDocument();
  });

  it('T59d with no session the home page shows no board', async () => {
    const { listAdminSessions } = await import('@/services/sessionService');
    const { getAdminMe } = await import('@/services/authService');
    const { listWorlds } = await import('@/services/worldService');
    const { aMe } = await import('@/test/adminBuilders');
    const { renderAdmin } = await import('@/test/renderAdmin');
    vi.mocked(getAdminMe).mockResolvedValue(aMe());
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
    vi.mocked(listWorlds).mockResolvedValue({ items: [] });
    renderAdmin('/admin');
    await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION });
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });
});
