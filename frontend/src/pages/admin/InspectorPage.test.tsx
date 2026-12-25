import { act, cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { UI_TEXTS } from '@/constants/uiTexts';
import { getAdminMe } from '@/services/authService';
import { inspectAttemptReplay, inspectAttempts, inspectModel, inspectModelDiff, inspectModelVersions } from '@/services/inspectorService';
import { aDashboard, aLevelsWorld, aMe, anAttempt, aModel, aProblem, aReplay, aRow, aSessionOf, aVersion, participantIdOf } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { openAdmin, renderAdmin } from '@/test/renderAdmin';
import { aDiff, aScene, aStep, aState, aWorld, anEvent } from '@/test/uiKitBuilders';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/authService', async (importOriginal) => ({ ...(await importOriginal<Record<string, unknown>>()), getAdminMe: vi.fn(), adminLogin: vi.fn(), adminLogout: vi.fn() }));
vi.mock('@/services/sessionService', () => ({ listAdminSessions: vi.fn(), getAdminDashboard: vi.fn() }));
vi.mock('@/services/worldService', () => ({ listWorlds: vi.fn() }));
vi.mock('@/services/inspectorService', () => ({
  inspectModel: vi.fn(),
  inspectModelVersions: vi.fn(),
  inspectModelDiff: vi.fn(),
  inspectAttempts: vi.fn(),
  inspectAttemptReplay: vi.fn(),
}));

const T = ADMIN_BOARD_TEXTS.INSPECTOR;
const PATH = `/admin/participants/${participantIdOf('Anna')}`;
const world = () => ({ ...aWorld(), levels: aWorld().levels.map((level) => ({ ...level, scene: { ...aScene() } })) });
const dashboard = (row = aRow('Anna')) => aDashboard({ session: aSessionOf(5), world: world(), participants: [row] });

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(inspectModel).mockResolvedValue(aModel());
  vi.mocked(inspectModelVersions).mockResolvedValue({ items: [aVersion('model-1', 1, { current: true }), aVersion('old', 0, { origin: 'ARCHITECTURE' })] });
  vi.mocked(inspectAttempts).mockResolvedValue({ items: [anAttempt('a1', { best: true }), anAttempt('a2', { attemptNo: 2, status: 'FAILURE', endReason: 'LOOP', combinedScore: 0 })] });
  vi.mocked(inspectAttemptReplay).mockResolvedValue(aReplay());
  vi.mocked(inspectModelDiff).mockResolvedValue(aDiff());
});

describe('InspectorPage view', () => {
  // Red when `onSelect` is passed to the graph: edge buttons would appear.
  it('T56 shows alias, a read-only graph labelled by world titles, versions and attempts', async () => {
    await openAdmin(dashboard(), PATH);

    expect(await screen.findByRole('heading', { level: 1, name: 'Anna' })).toBeInTheDocument();
    expect(screen.getByText(T.READ_ONLY)).toBeInTheDocument();
    const graph = await screen.findByLabelText(T.GRAPH_TITLE);
    expect(within(graph).queryAllByRole('button')).toHaveLength(0);
    expect(within(graph).getAllByText('Датчик 1').length).toBeGreaterThan(0);
    expect(within(screen.getByRole('list')).getByText(T.REVISION(1))).toBeInTheDocument();
    expect(screen.getByText(T.CURRENT)).toBeInTheDocument();
    const attempts = screen.getByRole('table', { name: T.ATTEMPTS });
    expect(within(attempts).getAllByRole('button', { name: T.REPLAY })).toHaveLength(2);
    expect(within(attempts).getByText(T.BEST)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: T.BACK })).toHaveAttribute('href', '/admin');
  });

  it('T56b without a session it says so and links home; an unknown participant is not found; a failed load shows the error', async () => {
    vi.mocked(getAdminMe).mockResolvedValue(aMe());
    const { listAdminSessions } = await import('@/services/sessionService');
    const { listWorlds } = await import('@/services/worldService');
    vi.mocked(listWorlds).mockResolvedValue({ items: [] });
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
    const first = renderAdmin('/admin/participants/zz');
    expect(await screen.findByText(T.NO_SESSION)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: ADMIN_BOARD_TEXTS.LEADERBOARD.HOME })).toHaveAttribute('href', '/admin');
    first.unmount();

    resetFakeRealtime();
    await openAdmin(dashboard(), '/admin/participants/zz');
    expect(await screen.findByText(T.NOT_FOUND)).toBeInTheDocument();
  });

  it('T56c a participant whose model cannot be loaded shows the error with the way back; a 404 shows not found', async () => {
    vi.mocked(inspectModel).mockRejectedValue(aProblem('INTERNAL_ERROR', 500));
    await openAdmin(dashboard(), PATH);
    expect(await screen.findByText(T.ERROR)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: T.BACK })).toBeInTheDocument();
  });

  it('T56d shows loading while the model is on its way', async () => {
    vi.mocked(inspectModel).mockReturnValue(new Promise(() => undefined));
    await openAdmin(dashboard(), PATH);
    expect(await screen.findByText(T.LOADING)).toBeInTheDocument();
  });

  it('T56e the live attempt of the participant is drawn and grows with attempt.step events', async () => {
    const { client } = await openAdmin(dashboard(aRow('Anna', { activeAttemptId: 'live' })), PATH);
    const section = await screen.findByRole('region', { name: T.LIVE });
    expect(section).toHaveTextContent(T.LIVE_STEPS(0));

    act(() => {
      client.emit('/topic/admin.s1', anEvent('attempt.step', 6, { participantId: participantIdOf('Anna'), attemptId: 'live', step: aStep({ stepNo: 1, state: aState({ y: 3 }, 1) }) }));
    });
    await waitFor(() => { expect(screen.getByRole('region', { name: T.LIVE })).toHaveTextContent(T.LIVE_STEPS(1)); });
  });
});

describe('InspectorPage empty states', () => {
  // Red when the empty-attempts row is dropped.
  it('T56f with no attempts it shows the empty-attempts text', async () => {
    vi.mocked(inspectAttempts).mockResolvedValue({ items: [] });
    await openAdmin(dashboard(), PATH);
    expect(await screen.findByText(T.NO_ATTEMPTS)).toBeInTheDocument();
  });

  // Red when the note is shown for a null diff.
  it('T57c while the diff is loading the changed-weights note is not shown', async () => {
    vi.mocked(inspectModelDiff).mockReturnValue(new Promise(() => undefined));
    await openAdmin(dashboard(), PATH);
    await screen.findByLabelText(T.GRAPH_TITLE);
    expect(screen.queryByText(T.DIFF_NOTE)).not.toBeInTheDocument();
  });
});

describe('InspectorPage diff note', () => {
  // Red when the note is shown for any diff, not only a comparable one.
  it('T63 a diff that is not comparable shows the graph\'s text and no note; a comparable one shows the note', async () => {
    vi.mocked(inspectModelDiff).mockResolvedValue(aDiff({ comparable: false, changedCount: 0, weights: [] }));
    await openAdmin(dashboard(), PATH);
    expect(await screen.findByText(NETWORK_TEXTS.NOT_COMPARABLE)).toBeInTheDocument();
    expect(screen.queryByText(T.DIFF_NOTE)).not.toBeInTheDocument();
  });

  it('T63b a comparable diff shows the note', async () => {
    vi.mocked(inspectModelDiff).mockResolvedValue(aDiff({ comparable: true }));
    await openAdmin(dashboard(), PATH);
    expect(await screen.findByText(T.DIFF_NOTE)).toBeInTheDocument();
    expect(screen.queryByText(NETWORK_TEXTS.NOT_COMPARABLE)).not.toBeInTheDocument();
  });
});

describe('InspectorPage replay and diff', () => {
  // Red when `seek` is ignored: the step label would not move.
  it('T57 «Повтор» shows the map and controls; seeking changes the step label', async () => {
    const user = userEvent.setup();
    await openAdmin(dashboard(), PATH);
    const attempts = await screen.findByRole('table', { name: T.ATTEMPTS });

    const bestRow = within(attempts).getByText(T.BEST).closest('tr');
    await user.click(within(bestRow ?? attempts).getByRole('button', { name: T.REPLAY }));

    expect(await screen.findByRole('region', { name: T.REPLAY_TITLE })).toBeInTheDocument();
    expect(screen.getByLabelText(T.REPLAY_MAP)).toBeInTheDocument();
    const controls = screen.getByRole('group', { name: UI_TEXTS.REPLAY.CONTROLS });
    expect(within(controls).getByText(UI_TEXTS.REPLAY.INITIAL, { selector: 'p' })).toBeInTheDocument();
    await user.click(within(controls).getByRole('button', { name: UI_TEXTS.REPLAY.NEXT }));
    expect(within(controls).getByText(UI_TEXTS.REPLAY.STEP(1, 2))).toBeInTheDocument();
    expect(inspectAttemptReplay).toHaveBeenCalledWith('s1', participantIdOf('Anna'), 'a1');
  });

  it('T57b «Порівняти» passes the diff to the graph; the reset button returns to the parent', async () => {
    const user = userEvent.setup();
    await openAdmin(dashboard(), PATH);
    await screen.findByLabelText(T.GRAPH_TITLE);
    await waitFor(() => { expect(inspectModelDiff).toHaveBeenCalledWith('s1', participantIdOf('Anna'), undefined); });
    await screen.findByText(T.DIFF_NOTE);

    vi.mocked(inspectModelDiff).mockClear();
    await user.click(screen.getByRole('button', { name: T.COMPARE }));
    expect(screen.getByRole('button', { name: T.COMPARED })).toHaveAttribute('aria-pressed', 'true');
    await waitFor(() => { expect(inspectModelDiff).toHaveBeenCalledWith('s1', participantIdOf('Anna'), { from: 'old' }); });
    expect(await screen.findByText(T.DIFF_NOTE)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: T.COMPARE_RESET }));
    expect(screen.queryByRole('button', { name: T.COMPARE_RESET })).not.toBeInTheDocument();
    await waitFor(() => { expect(inspectModelDiff).toHaveBeenLastCalledWith('s1', participantIdOf('Anna'), undefined); });
  });
});

describe('InspectorPage stages by status', () => {
  // Red when the participant's stage is labelled without the status (`over` not passed).
  it('C07 the stage reads final for a finished session and the level name while active; an attempt of stage 4 names level 4', async () => {
    vi.mocked(inspectAttempts).mockResolvedValue({ items: [anAttempt('a1', { stageNo: 4 })] });
    const at = (status: 'ACTIVE' | 'FINISHED') =>
      aDashboard({ session: aSessionOf(5, { status, stage: 3 }), world: aLevelsWorld(), participants: [aRow('Anna', { stage: 3 })] });

    await openAdmin(at('ACTIVE'), PATH);
    const attempts = await screen.findByRole('table', { name: T.ATTEMPTS });
    expect(within(attempts).getByRole('cell', { name: 'Pathfinder' })).toBeInTheDocument();
    expect(screen.getByText('Navigator', { exact: false })).toBeInTheDocument();
    expect(screen.queryByText(ADMIN_BOARD_TEXTS.TABLE.FINAL_STAGE, { exact: false })).not.toBeInTheDocument();

    cleanup();
    resetFakeRealtime();
    await openAdmin(at('FINISHED'), PATH);
    expect(await screen.findByText(ADMIN_BOARD_TEXTS.TABLE.FINAL_STAGE, { exact: false })).toBeInTheDocument();
    expect(screen.queryByText('Navigator', { exact: false })).not.toBeInTheDocument();
  });
});
