import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS } from '@/constants/architectTexts';
import { LOCK, PROBLEM_TEXTS, SHELL_TEXTS, STAGE_TITLES } from '@/constants/playerTexts';
import { PLAYER_TABS, UI_TEXTS } from '@/constants/uiTexts';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { MAP_CELL } from '@/hooks/useGameMap';
import { listAttempts, startAttempt } from '@/services/attemptService';
import { getModelDiff, listModelVersions } from '@/services/modelService';
import { getPlayerSnapshot } from '@/services/participantService';
import { PLAYER_QUEUE } from '@/services/realtimeClient';
import { getTrainingJob, startTraining } from '@/services/trainingService';
import { getShopCatalogue, getWalletHistory } from '@/services/walletService';
import { lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aLevelsSnapshot } from '@/test/levelsFixtures';
import { aPermissions, aPlayerSnapshot, aShopItem, aStageProgress, anAttempt, aTrainingJob, renderPlayerApp } from '@/test/playerBuilders';
import { aDiff, aSession, aState, aStep, anEvent } from '@/test/uiKitBuilders';
import type { PlayerSnapshot, SessionSnapshot } from '@/types';

vi.mock('@/services/participantService');
vi.mock('@/services/attemptService');
vi.mock('@/services/modelService');
vi.mock('@/services/trainingService');
vi.mock('@/services/walletService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const START = new RegExp(ARCHITECT_TEXTS.ATTEMPT.START);

/** What the fake server answers to `GET /player/me/snapshot`; a test changes it before an event. */
let server: PlayerSnapshot;

/** The session of the server's snapshot with changes. */
function sessionWith(changes: Partial<SessionSnapshot>, version: number): SessionSnapshot {
  return { ...aSession(version), stage: server.stage, ...changes };
}

/** Waits for the realtime client of the page, brings it online and returns it. */
async function goOnline() {
  await waitFor(() => {
    expect(lastFakeClient()).toBeDefined();
  });
  const client = lastFakeClient();
  act(() => {
    client.setStatus('online');
  });
  await waitFor(() => {
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
  });
  return client;
}

/** Whether the robot of the map stands on cell (x, y). */
function robotAt(container: HTMLElement, x: number, y: number): boolean {
  const robot = container.querySelector<SVGGElement>('svg g[style*="translate"]');
  return robot?.style.transform === `translate(${String(x * MAP_CELL)}px, ${String(y * MAP_CELL)}px)`;
}

const ATTEMPT_ID = '22222222-2222-4222-8222-222222222222';
const MODEL_ID = '11111111-1111-4111-8111-111111111111';

/** A server that denies all five permissions while a run or a job is active, as the real one does. */
function denyAll(reason: 'ATTEMPT_RUNNING' | 'TRAINING_ACTIVE') {
  const denied = { allowed: false, reason } as const;
  return aPermissions({ canEditArchitecture: denied, canEditWeights: denied, canTrain: denied, canBuy: denied, canStartAttempt: denied });
}

/** A step of the stage-1 run, on the first column of the test scene. */
function stepTo(k: number) {
  return aStep({ stepNo: k, action: 'act1', state: aState({ x: 0, y: 4 - k, visited: Array.from({ length: k + 1 }, (_v, i) => 20 - 5 * i) }, k) });
}

/** The answer of `startAttempt`; the fake server turns to "run active" with it. */
function startRunning(stageNo = 1): void {
  vi.mocked(startAttempt).mockImplementation(() => {
    server = aPlayerSnapshot({
      version: 8,
      stage: stageNo,
      permissions: denyAll('ATTEMPT_RUNNING'),
      activeAttempt: { id: ATTEMPT_ID, stageNo, attemptNo: 1, modelId: MODEL_ID, stepNo: 0, state: aState({}, 0) },
    });
    return Promise.resolve({
      stateVersion: 8,
      attempt: anAttempt({ id: ATTEMPT_ID, stageNo, status: 'RUNNING', endReason: null, qualityScore: null, speedScore: null, combinedScore: null, best: false, coinsEarned: 0 }),
      initialState: aState({}, 0),
      tickIntervalMs: 400,
    });
  });
}

/** Three steps and the end of the run, as the server pushes them to the participant's queue. */
function playRun(client: ReturnType<typeof lastFakeClient>, stageNo = 1): void {
  const participantId = server.participantId;
  for (const k of [1, 2, 3]) {
    act(() => {
      client.emit(PLAYER_QUEUE, anEvent('attempt.step', 5, { participantId, attemptId: ATTEMPT_ID, stageNo, attemptNo: 1, step: stepTo(k) }));
    });
  }
  const finished = anAttempt({ id: ATTEMPT_ID, stageNo, status: 'SUCCESS', qualityScore: 80, speedScore: 60, combinedScore: 70, coinsEarned: 40, best: true });
  server = aPlayerSnapshot({ version: 9, stage: stageNo, stages: [aStageProgress(1, { attemptsUsed: 1 }), aStageProgress(2)] });
  act(() => {
    client.emit(
      PLAYER_QUEUE,
      anEvent('attempt.finished', 5, {
        participantId,
        stateVersion: 9,
        attempt: finished,
        newBest: true,
        coinsEarned: 40,
        walletBalance: 140,
        stages: server.stages,
        scores: { stages: [], overallScore: 35, finalStanding: null },
      }),
    );
  });
}

beforeEach(() => {
  resetFakeRealtime();
  server = aPlayerSnapshot();
  vi.mocked(getPlayerSnapshot).mockImplementation(() => Promise.resolve(server));
  vi.mocked(listAttempts).mockResolvedValue({ items: [] });
  vi.mocked(getShopCatalogue).mockResolvedValue({ stage: 2, walletBalance: 100, items: [] });
  vi.mocked(listModelVersions).mockResolvedValue({ items: [] });
  vi.mocked(getWalletHistory).mockResolvedValue({ balance: 100, transactions: [] });
});

describe('PlayPage', () => {
  // Red when `useControlLock` ignores `paused`: the start button would stay enabled under the teacher's pause.
  it('T41 session.paused shows the overlay with the teacher message and disables "Запустити залік" with LOCK.PAUSED; session.resumed enables it again; tabs stay usable', async () => {
    const user = userEvent.setup();
    renderPlayerApp('/player/play');
    const start = await screen.findByRole('button', { name: START });
    expect(start).toBeEnabled();
    const client = await goOnline();
    const topic = `/topic/session.${server.sessionId}`;

    server = { ...server, session: sessionWith({ paused: true, pauseMessage: 'Зараз повернемось' }, 6) };
    act(() => {
      client.emit(topic, anEvent('session.paused', 6, { session: server.session }));
    });

    expect(await screen.findByText('Зараз повернемось')).toBeVisible();
    expect(screen.getByText(SHELL_TEXTS.PAUSE.TITLE, { selector: 'strong' })).toBeVisible();
    await waitFor(() => {
      expect(screen.getByRole('button', { name: START })).toBeDisabled();
    });
    expect(screen.getByText(LOCK.PAUSED)).toBeVisible();
    await user.click(screen.getByRole('tab', { name: 'Історія' }));
    expect(screen.getByRole('link', { name: SHELL_TEXTS.HISTORY.LINK })).toBeVisible();
    await user.click(screen.getByRole('tab', { name: 'Карта' }));

    server = { ...server, session: sessionWith({ paused: false, pauseMessage: null }, 7) };
    act(() => {
      client.emit(topic, anEvent('session.resumed', 7, { session: server.session }));
    });

    await waitFor(() => {
      expect(screen.getByRole('button', { name: START })).toBeEnabled();
    });
    expect(screen.queryByText('Зараз повернемось')).not.toBeInTheDocument();
  });

  // Red when `refetchOnSessionEvent` is false: the event only changes the session, the screen stays on the Architect.
  it("T42 session.updated STAGE_UNLOCKED refetches and shows the Trainer's Brain tab", async () => {
    const user = userEvent.setup();
    renderPlayerApp('/player/play');
    expect(await screen.findByText(SHELL_TEXTS.HEADER.LEVEL('Архітектор'))).toBeVisible();
    const client = await goOnline();

    server = aPlayerSnapshot({
      stage: 2,
      session: { ...aSession(6), stage: 2 },
      stages: [aStageProgress(1, { status: 'CLOSED', attemptsUsed: 1 }), aStageProgress(2, { status: 'OPEN' })],
    });
    act(() => {
      client.emit(`/topic/session.${server.sessionId}`, anEvent('session.updated', 6, { session: server.session, change: 'STAGE_UNLOCKED' }));
    });

    expect(await screen.findByText(SHELL_TEXTS.HEADER.LEVEL('Тренер'))).toBeVisible();
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(3);
    await user.click(screen.getByRole('tab', { name: 'Мозок' }));
    expect(await screen.findByRole('heading', { name: TRAINER_TEXTS.LAB.HEADING })).toBeVisible();
  });

  // Red when the lock covers only `offline`: during a reconnect the pupil could still press a command.
  it('T43 a socket drop shows the reconnecting text and locks commands; on reconnect the snapshot is fetched again and the new state is shown', async () => {
    renderPlayerApp('/player/play');
    await screen.findByRole('button', { name: START });
    const client = await goOnline();
    expect(screen.queryByText(NETWORK_TEXTS.RECONNECTING)).not.toBeInTheDocument();

    act(() => {
      client.setStatus('reconnecting');
    });

    expect(await screen.findByText(NETWORK_TEXTS.RECONNECTING)).toBeVisible();
    expect(screen.getByRole('button', { name: START })).toBeDisabled();
    expect(screen.getByText(LOCK.RECONNECTING)).toBeVisible();

    server = { ...server, version: 9, walletBalance: 175 };
    act(() => {
      client.setStatus('online');
    });

    expect(await screen.findByText('175')).toBeVisible();
    await waitFor(() => {
      expect(screen.queryByText(NETWORK_TEXTS.RECONNECTING)).not.toBeInTheDocument();
    });
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(3);
    expect(screen.getByRole('button', { name: START })).toBeEnabled();
  });

  // Red when nothing is rendered while the snapshot loads: the pupil would see a white page.
  it('T44 shows the loading text first; a failed load shows the error with "Повторити", which fetches again', async () => {
    const user = userEvent.setup();
    vi.mocked(getPlayerSnapshot).mockRejectedValueOnce(new Error('Network Error'));
    renderPlayerApp('/player/play');

    expect(screen.getByRole('status')).toHaveTextContent(SHELL_TEXTS.LOADING);
    expect(await screen.findByRole('heading', { name: SHELL_TEXTS.LOAD_FAILED })).toBeVisible();
    expect(screen.getByText(SHELL_TEXTS.LOAD_FAILED_HINT)).toBeVisible();
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole('button', { name: SHELL_TEXTS.RETRY }));

    expect(await screen.findByRole('heading', { level: 1, name: server.participant.robotName })).toBeVisible();
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
    expect(screen.queryByRole('heading', { name: SHELL_TEXTS.LOAD_FAILED })).not.toBeInTheDocument();
  });

  // Red when FINISHED is mapped to the lobby, or the Brain tab shows the same panel at both levels.
  it("T105 a LOBBY session shows the lobby, a FINISHED one the final view, the Brain tab shows the Architect's panel at stage 1 and the Trainer's at stage 2", async () => {
    const user = userEvent.setup();
    server = aPlayerSnapshot({ stage: 0, session: { ...aSession(5), status: 'LOBBY', stage: 0 }, participant: { ...server.participant, status: 'JOINED' } });
    const lobby = renderPlayerApp('/player/play');
    expect(await screen.findByRole('heading', { name: SHELL_TEXTS.LOBBY.WAITING })).toBeVisible();
    lobby.unmount();

    server = aPlayerSnapshot({ stage: 3, session: { ...aSession(9), status: 'FINISHED', stage: 3 } });
    const final = renderPlayerApp('/player/play');
    expect(await screen.findByRole('heading', { name: SHELL_TEXTS.FINAL.HEADING })).toBeVisible();
    final.unmount();

    server = aPlayerSnapshot();
    const architect = renderPlayerApp('/player/play');
    await user.click(await screen.findByRole('tab', { name: 'Мозок' }));
    expect(await screen.findByRole('heading', { name: ARCHITECT_TEXTS.ARCHITECT.TITLE })).toBeVisible();
    architect.unmount();

    server = aPlayerSnapshot({ stage: 2, session: { ...aSession(6), stage: 2 }, stages: [aStageProgress(1, { status: 'CLOSED' }), aStageProgress(2)] });
    renderPlayerApp('/player/play');
    await user.click(await screen.findByRole('tab', { name: 'Мозок' }));
    expect(await screen.findByRole('heading', { name: TRAINER_TEXTS.LAB.HEADING })).toBeVisible();
    expect(screen.queryByRole('heading', { name: ARCHITECT_TEXTS.ARCHITECT.TITLE })).not.toBeInTheDocument();
  });

  // Red when the banner retry is not wired: "Повторити" would do nothing while the connection is lost.
  it('T106 "Повторити" of the connection banner resyncs; the header robot shows the thinking state while a run has no step and the training state while training', async () => {
    const user = userEvent.setup();
    const connected = renderPlayerApp('/player/play');
    await screen.findByRole('button', { name: START });
    const client = await goOnline();
    act(() => {
      client.setStatus('offline');
    });
    await user.click(await screen.findByRole('button', { name: NETWORK_TEXTS.RETRY }));
    await waitFor(() => {
      expect(getPlayerSnapshot).toHaveBeenCalledTimes(3);
    });
    connected.unmount();
    resetFakeRealtime();

    server = aPlayerSnapshot({ activeAttempt: { id: 'a1', stageNo: 1, attemptNo: 1, modelId: 'm1', stepNo: 0, state: aState() } });
    const thinking = renderPlayerApp('/player/play');
    expect(await screen.findByRole('img', { name: /Робик: Думає/ })).toBeVisible();
    thinking.unmount();

    server = aPlayerSnapshot({ activeTraining: aTrainingJob({ status: 'RUNNING' }) });
    renderPlayerApp('/player/play');
    expect(await screen.findByRole('img', { name: /Робик: Навчається/ })).toBeVisible();
  });

  // Red when the error view disappears after a retry that fails again.
  it('T107 a failed load keeps the retry button after the second failure', async () => {
    const user = userEvent.setup();
    vi.mocked(getPlayerSnapshot).mockRejectedValue(new Error('Network Error'));
    renderPlayerApp('/player/play');
    await user.click(await screen.findByRole('button', { name: SHELL_TEXTS.RETRY }));

    await waitFor(() => {
      expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
    });
    expect(await screen.findByRole('button', { name: SHELL_TEXTS.RETRY })).toBeVisible();
    expect(screen.getByRole('heading', { name: SHELL_TEXTS.LOAD_FAILED })).toBeVisible();
  });

  // Red when `usePlayerSessionGate` does not read the snapshot after a run: the permissions of the start stay ATTEMPT_RUNNING.
  it('T127 after attempt.finished against a server that denied ATTEMPT_RUNNING during the run the snapshot is read once more; "Запустити залік (залишилося 2)" and "Зібрати мережу" are enabled', async () => {
    const user = userEvent.setup();
    startRunning();
    renderPlayerApp('/player/play');
    const client = await goOnline();
    await user.click(await screen.findByRole('button', { name: START }));
    expect(await screen.findByText(ARCHITECT_TEXTS.ATTEMPT.RUNNING)).toBeVisible();
    await waitFor(() => {
      expect(screen.getByRole('button', { name: START })).toBeDisabled();
    });
    const before = vi.mocked(getPlayerSnapshot).mock.calls.length;

    playRun(client);

    await waitFor(() => {
      expect(vi.mocked(getPlayerSnapshot).mock.calls.length).toBe(before + 1);
    });
    expect(await screen.findByRole('button', { name: ARCHITECT_TEXTS.ATTEMPT.START_LEFT(2) })).toBeEnabled();
    await user.click(screen.getByRole('tab', { name: 'Мозок' }));
    expect(await screen.findByRole('button', { name: ARCHITECT_TEXTS.ARCHITECT.APPLY })).toBeEnabled();
    expect(vi.mocked(getPlayerSnapshot).mock.calls.length).toBe(before + 1);
  });

  // Red when the live run of stage 1 is shown on stage 2: a pupil would see an old result card and a step line of a finished run.
  it('T130 after a finished stage-1 run and STAGE_UNLOCKED to stage 2 the Map tab has no result card, no step line, the map at the start and "залишилося 3"', async () => {
    const user = userEvent.setup();
    startRunning();
    const { container } = renderPlayerApp('/player/play');
    const client = await goOnline();
    await user.click(await screen.findByRole('button', { name: START }));
    await screen.findByText(ARCHITECT_TEXTS.ATTEMPT.RUNNING);
    playRun(client);
    expect(await screen.findByRole('region', { name: ARCHITECT_TEXTS.ATTEMPT.NUMBER(1) })).toBeVisible();

    server = aPlayerSnapshot({
      version: 10,
      stage: 2,
      session: { ...aSession(6), stage: 2 },
      stages: [aStageProgress(1, { status: 'CLOSED', attemptsUsed: 1 }), aStageProgress(2, { status: 'OPEN' })],
    });
    act(() => {
      client.emit(`/topic/session.${server.sessionId}`, anEvent('session.updated', 6, { session: server.session, change: 'STAGE_UNLOCKED' }));
    });

    expect(await screen.findByText(SHELL_TEXTS.HEADER.LEVEL('Тренер'))).toBeVisible();
    await user.click(screen.getByRole('tab', { name: 'Карта' }));
    expect(await screen.findByRole('button', { name: ARCHITECT_TEXTS.ATTEMPT.START_LEFT(3) })).toBeEnabled();
    expect(screen.queryByRole('region', { name: ARCHITECT_TEXTS.ATTEMPT.NUMBER(1) })).not.toBeInTheDocument();
    expect(screen.queryByText(new RegExp(`^${ARCHITECT_TEXTS.ATTEMPT.STEP(3)}`))).not.toBeInTheDocument();
    expect(screen.queryByText(ARCHITECT_TEXTS.ATTEMPT.RUNNING)).not.toBeInTheDocument();
    expect(robotAt(container, 0, 4)).toBe(true);
  });

  // Red when the effect watches only `activeAttempt`: after a training job the permissions keep TRAINING_ACTIVE.
  it('T128 at stage 2 after training.finished against a server that denied TRAINING_ACTIVE during the job "Почати навчання", the weight lab and "Запустити залік" are enabled again', async () => {
    const user = userEvent.setup();
    server = aPlayerSnapshot({
      stage: 2,
      session: { ...aSession(6), stage: 2 },
      stages: [aStageProgress(1, { status: 'CLOSED', attemptsUsed: 1 }), aStageProgress(2, { status: 'OPEN' })],
    });
    const pack = aShopItem({ key: 'pack-50', kind: 'TRAINING_PACK', title: 'Малий пакет', description: '50 спроб', price: 10, episodes: 50, stages: [1, 2], observationKey: null });
    vi.mocked(getShopCatalogue).mockResolvedValue({ stage: 2, walletBalance: 100, items: [pack] });
    const done = aTrainingJob({ status: 'COMPLETED', requestedEpisodes: 50, outputModelId: 'm2' });
    vi.mocked(getTrainingJob).mockResolvedValue(done);
    vi.mocked(getModelDiff).mockResolvedValue(aDiff());
    vi.mocked(startTraining).mockImplementation(() => {
      const job = aTrainingJob({ status: 'RUNNING', requestedEpisodes: 50, completedEpisodes: 10 });
      server = { ...server, version: 8, permissions: denyAll('TRAINING_ACTIVE'), activeTraining: job };
      return Promise.resolve({ stateVersion: 8, job, walletBalance: 90, transaction: null });
    });
    renderPlayerApp('/player/play');
    const client = await goOnline();
    await user.click(await screen.findByRole('tab', { name: 'Мозок' }));
    await user.click(await screen.findByRole('button', { name: TRAINER_TEXTS.TRAINING.START }));
    await waitFor(() => {
      expect(screen.getByRole('button', { name: TRAINER_TEXTS.TRAINING.START })).toBeDisabled();
    });
    expect(screen.getByRole('note')).toHaveTextContent(PROBLEM_TEXTS.TRAINING_ACTIVE);
    const before = vi.mocked(getPlayerSnapshot).mock.calls.length;

    server = { ...server, version: 9, permissions: aPermissions(), activeTraining: null, lastTraining: done, walletBalance: 90 };
    act(() => {
      client.emit(
        PLAYER_QUEUE,
        anEvent('training.finished', 5, { participantId: server.participantId, stateVersion: 9, job: done, refundedAmount: 0, walletBalance: 90 }),
      );
    });

    await waitFor(() => {
      expect(vi.mocked(getPlayerSnapshot).mock.calls.length).toBe(before + 1);
    });
    await waitFor(() => {
      expect(screen.getByRole('button', { name: TRAINER_TEXTS.TRAINING.START })).toBeEnabled();
    });
    expect(screen.queryByRole('note')).not.toBeInTheDocument();
    await user.click(screen.getByRole('tab', { name: 'Карта' }));
    expect(await screen.findByRole('button', { name: START })).toBeEnabled();
  });

  // Red when `StageCompleteControl` is back in the action slot: the main action would be a second button under the start.
  it('T137 on the Map tab "Запустити залік" is outside main and "Завершити рівень" inside it; the Brain and History tabs have no start button', async () => {
    const user = userEvent.setup();
    server = aPlayerSnapshot({ stages: [aStageProgress(1, { attemptsUsed: 1 }), aStageProgress(2)] });
    renderPlayerApp('/player/play');

    const start = await screen.findByRole('button', { name: START });
    const main = screen.getByRole('main');
    expect(main).not.toContainElement(start);
    expect(within(main).getByRole('button', { name: SHELL_TEXTS.STAGE_COMPLETE.ASK })).toBeVisible();

    await user.click(screen.getByRole('tab', { name: 'Мозок' }));
    expect(screen.queryByRole('button', { name: START })).not.toBeInTheDocument();
    await user.click(screen.getByRole('tab', { name: 'Історія' }));
    expect(screen.queryByRole('button', { name: START })).not.toBeInTheDocument();
  });

  // Red when the switch is removed from `PlayerHeader`: the pupil could not change the language on the play page.
  it('C03 the switch is present in the header of the play page', async () => {
    renderPlayerApp('/player/play');

    await screen.findByRole('button', { name: START });
    expect(within(screen.getByRole('banner')).getByTestId('language-switch')).toBeVisible();
  });

  // Red when `disabled={paused}` is passed to the switch: the language is not a game command and must stay usable.
  it('C05 while paused and offline the switch buttons stay enabled', async () => {
    renderPlayerApp('/player/play');
    await screen.findByRole('button', { name: START });
    const client = await goOnline();
    const topic = `/topic/session.${server.sessionId}`;
    server = { ...server, session: sessionWith({ paused: true, pauseMessage: 'Зараз повернемось' }, 6) };
    act(() => {
      client.emit(topic, anEvent('session.paused', 6, { session: server.session }));
    });
    await waitFor(() => {
      expect(screen.getByRole('button', { name: START })).toBeDisabled();
    });
    act(() => {
      client.setStatus('offline');
    });
    await screen.findByText(NETWORK_TEXTS.OFFLINE);

    const buttons = within(screen.getByTestId('language-switch')).getAllByRole('button');
    expect(buttons).toHaveLength(2);
    for (const button of buttons) expect(button).toBeEnabled();
  });
});

const tabName = (id: string): string => PLAYER_TABS.find((tab) => tab.id === id)?.label ?? '';

describe('PlayPage of levels 3 to 5', () => {
  // Red when the page keeps the stage only for 1 and 2: no header line and no attempts at level 3.
  it.each([3, 4, 5] as const)("C04 stage %i: level and attempts in the header, the Trainer's Brain tab, and the level can be finished after one run", async (stageNo) => {
    const user = userEvent.setup();
    server = aLevelsSnapshot(stageNo);
    const first = renderPlayerApp('/player/play');
    expect(await screen.findByText(SHELL_TEXTS.HEADER.LEVEL(STAGE_TITLES[stageNo]))).toBeVisible();
    expect(screen.getByText(SHELL_TEXTS.HEADER.ATTEMPTS(0, 3))).toBeVisible();
    await user.click(screen.getByRole('tab', { name: tabName('brain') }));
    expect(await screen.findByRole('heading', { name: TRAINER_TEXTS.LAB.HEADING })).toBeVisible();
    expect(screen.queryByRole('heading', { name: ARCHITECT_TEXTS.ARCHITECT.TITLE })).not.toBeInTheDocument();
    first.unmount();

    server = aLevelsSnapshot(stageNo);
    server = { ...server, attemptsUsed: 1, stages: server.stages.map((row) => (row.stageNo === stageNo ? { ...row, attemptsUsed: 1 } : row)) };
    renderPlayerApp('/player/play');
    expect(await screen.findByRole('button', { name: SHELL_TEXTS.STAGE_COMPLETE.ASK })).toBeVisible();
  });

  // Red when only FINISHED counts as the end: a session cancelled at level 4 would stay in the level.
  it('C05 FINISHED at stage 2 and 6 shows the final view, CANCELLED at stage 4 the cancelled one, ACTIVE at stage 3 the tabs', async () => {
    const over = (stageNo: number, status: 'FINISHED' | 'CANCELLED'): PlayerSnapshot => {
      const snapshot = aLevelsSnapshot(Math.min(stageNo, 5));
      return { ...snapshot, stage: stageNo, session: { ...snapshot.session, status, stage: stageNo } };
    };
    for (const stageNo of [2, 6]) {
      server = over(stageNo, 'FINISHED');
      const view = renderPlayerApp('/player/play');
      expect(await screen.findByRole('heading', { name: SHELL_TEXTS.FINAL.HEADING })).toBeVisible();
      view.unmount();
    }
    server = over(4, 'CANCELLED');
    const cancelled = renderPlayerApp('/player/play');
    expect(await screen.findByRole('heading', { name: SHELL_TEXTS.FINAL.CANCELLED })).toBeVisible();
    cancelled.unmount();

    server = aLevelsSnapshot(3);
    renderPlayerApp('/player/play');
    expect(await screen.findByRole('tab', { name: tabName('map') })).toBeVisible();
    expect(screen.queryByRole('heading', { name: SHELL_TEXTS.FINAL.HEADING })).not.toBeInTheDocument();
  });

  // Red when the pause also locks the map switcher: looking at the maps is allowed.
  it('X01 a pause at level 5 locks the start with LOCK.PAUSED while the maps can still be switched', async () => {
    const user = userEvent.setup();
    server = aLevelsSnapshot(5);
    renderPlayerApp('/player/play');
    await screen.findByRole('button', { name: START });
    const client = await goOnline();

    server = { ...server, session: sessionWith({ paused: true, pauseMessage: 'Перерва' }, 6) };
    act(() => {
      client.emit(`/topic/session.${server.sessionId}`, anEvent('session.paused', 6, { session: server.session }));
    });

    await waitFor(() => {
      expect(screen.getByRole('button', { name: START })).toBeDisabled();
    });
    expect(screen.getByText(LOCK.PAUSED)).toBeVisible();
    const practice = screen.getByRole('button', { name: UI_TEXTS.MAP.PRACTICE_MAP(1) });
    expect(practice).toBeEnabled();
    await user.click(practice);
    expect(practice).toHaveAttribute('aria-pressed', 'true');
  });

  // Red when a stage above 2 reads as the lobby: after the reconnect the page would lose the level.
  it('X02 after a socket drop and the refetch at level 5 the page is still the level, not the lobby', async () => {
    server = aLevelsSnapshot(5);
    renderPlayerApp('/player/play');
    await screen.findByRole('button', { name: START });
    const client = await goOnline();
    act(() => {
      client.setStatus('reconnecting');
    });
    expect(await screen.findByText(NETWORK_TEXTS.RECONNECTING)).toBeVisible();

    server = { ...server, version: 9, walletBalance: 175 };
    act(() => {
      client.setStatus('online');
    });

    expect(await screen.findByText('175')).toBeVisible();
    expect(screen.getByText(SHELL_TEXTS.HEADER.LEVEL(STAGE_TITLES[5]))).toBeVisible();
    expect(screen.getByRole('tab', { name: tabName('map') })).toBeVisible();
    expect(screen.queryByRole('heading', { name: SHELL_TEXTS.LOBBY.WAITING })).not.toBeInTheDocument();
  });

  // Red when the header reads the progress of stage 1 instead of the open level.
  it('X03 with 3 of 3 runs used at level 4 the header says so and the start is off with ATTEMPT_LIMIT_REACHED', async () => {
    const base = aLevelsSnapshot(4);
    server = {
      ...base,
      attemptsUsed: 3,
      stages: base.stages.map((row) => (row.stageNo === 4 ? { ...row, attemptsUsed: 3 } : row)),
      permissions: aPermissions({ canStartAttempt: { allowed: false, reason: 'ATTEMPT_LIMIT_REACHED' } }),
    };
    renderPlayerApp('/player/play');

    const start = await screen.findByRole('button', { name: START });
    expect(screen.getByText(SHELL_TEXTS.HEADER.ATTEMPTS(3, 3))).toBeVisible();
    expect(start).toBeDisabled();
    expect(start).toHaveAccessibleDescription(PROBLEM_TEXTS.ATTEMPT_LIMIT_REACHED);
  });

  // Red when a stage without a row counts as the lobby before the status is read: stage 6 of a finished session would leave the level for the lobby.
  it('X06 a session finished while a practice map is shown gives the final view with five rows, no switcher and no note', async () => {
    const user = userEvent.setup();
    server = aLevelsSnapshot(5);
    renderPlayerApp('/player/play');
    await screen.findByRole('button', { name: START });
    const client = await goOnline();
    await user.click(screen.getByRole('button', { name: UI_TEXTS.MAP.PRACTICE_MAP(1) }));
    expect(screen.getByTestId('map-note')).toBeVisible();

    server = { ...server, version: 9, stage: 6, session: sessionWith({ status: 'FINISHED', stage: 6 }, 6) };
    act(() => {
      client.emit(`/topic/session.${server.sessionId}`, anEvent('session.finished', 6, { session: server.session, outcome: 'FINISHED' }));
    });

    expect(await screen.findByRole('heading', { name: SHELL_TEXTS.FINAL.HEADING })).toBeVisible();
    for (const stageNo of [1, 2, 3, 4, 5] as const) {
      expect(screen.getByRole('heading', { name: SHELL_TEXTS.FINAL.STAGE_SCORE(STAGE_TITLES[stageNo]) })).toBeVisible();
    }
    expect(screen.queryByTestId('map-switcher')).not.toBeInTheDocument();
    expect(screen.queryByTestId('map-note')).not.toBeInTheDocument();
  });

  // Red when the panel asks for every stage's attempts, or a late joiner gets no hint or zone.
  it('X07 a late joiner at level 4 gets its hint and zone and asks for the attempts of stage 4 only', async () => {
    server = aLevelsSnapshot(4);
    renderPlayerApp('/player/play');

    expect(await screen.findByTestId('level-hint')).toHaveTextContent(SHELL_TEXTS.LEVEL_HINTS[4]);
    expect(screen.getByLabelText(UI_TEXTS.MAP.GOAL_ZONE)).toBeInTheDocument();
    await waitFor(() => {
      expect(listAttempts).toHaveBeenCalled();
    });
    expect(vi.mocked(listAttempts).mock.calls.filter(([stage]) => stage !== 4)).toEqual([]);
  });
});
