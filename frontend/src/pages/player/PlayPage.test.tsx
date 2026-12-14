import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS } from '@/constants/architectTexts';
import { LOCK, SHELL_TEXTS } from '@/constants/playerTexts';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { listAttempts } from '@/services/attemptService';
import { listModelVersions } from '@/services/modelService';
import { getPlayerSnapshot } from '@/services/participantService';
import { getShopCatalogue, getWalletHistory } from '@/services/walletService';
import { lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aPlayerSnapshot, aStageProgress, aTrainingJob, renderPlayerApp } from '@/test/playerBuilders';
import { aSession, aState, anEvent } from '@/test/uiKitBuilders';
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
  it('T41 session.paused shows the overlay with the teacher message and disables "Запустить зачёт" with LOCK.PAUSED; session.resumed enables it again; tabs stay usable', async () => {
    const user = userEvent.setup();
    renderPlayerApp('/player/play');
    const start = await screen.findByRole('button', { name: START });
    expect(start).toBeEnabled();
    const client = await goOnline();
    const topic = `/topic/session.${server.sessionId}`;

    server = { ...server, session: sessionWith({ paused: true, pauseMessage: 'Сейчас вернёмся' }, 6) };
    act(() => {
      client.emit(topic, anEvent('session.paused', 6, { session: server.session }));
    });

    expect(await screen.findByText('Сейчас вернёмся')).toBeVisible();
    expect(screen.getByText(SHELL_TEXTS.PAUSE.TITLE, { selector: 'strong' })).toBeVisible();
    await waitFor(() => {
      expect(screen.getByRole('button', { name: START })).toBeDisabled();
    });
    expect(screen.getByText(LOCK.PAUSED)).toBeVisible();
    await user.click(screen.getByRole('tab', { name: 'История' }));
    expect(screen.getByRole('link', { name: SHELL_TEXTS.HISTORY.LINK })).toBeVisible();
    await user.click(screen.getByRole('tab', { name: 'Карта' }));

    server = { ...server, session: sessionWith({ paused: false, pauseMessage: null }, 7) };
    act(() => {
      client.emit(topic, anEvent('session.resumed', 7, { session: server.session }));
    });

    await waitFor(() => {
      expect(screen.getByRole('button', { name: START })).toBeEnabled();
    });
    expect(screen.queryByText('Сейчас вернёмся')).not.toBeInTheDocument();
  });

  // Red when `refetchOnSessionEvent` is false: the event only changes the session, the screen stays on the Architect.
  it("T42 session.updated STAGE_UNLOCKED refetches and shows the Trainer's Brain tab", async () => {
    const user = userEvent.setup();
    renderPlayerApp('/player/play');
    expect(await screen.findByText(SHELL_TEXTS.HEADER.LEVEL('Архитектор'))).toBeVisible();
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
    await user.click(screen.getByRole('tab', { name: 'Мозг' }));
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
  it('T44 shows the loading text first; a failed load shows the error with "Повторить", which fetches again', async () => {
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
    await user.click(await screen.findByRole('tab', { name: 'Мозг' }));
    expect(await screen.findByRole('heading', { name: ARCHITECT_TEXTS.ARCHITECT.TITLE })).toBeVisible();
    architect.unmount();

    server = aPlayerSnapshot({ stage: 2, session: { ...aSession(6), stage: 2 }, stages: [aStageProgress(1, { status: 'CLOSED' }), aStageProgress(2)] });
    renderPlayerApp('/player/play');
    await user.click(await screen.findByRole('tab', { name: 'Мозг' }));
    expect(await screen.findByRole('heading', { name: TRAINER_TEXTS.LAB.HEADING })).toBeVisible();
    expect(screen.queryByRole('heading', { name: ARCHITECT_TEXTS.ARCHITECT.TITLE })).not.toBeInTheDocument();
  });

  // Red when the banner retry is not wired: "Повторить" would do nothing while the connection is lost.
  it('T106 "Повторить" of the connection banner resyncs; the header robot shows the thinking state while a run has no step and the training state while training', async () => {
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
    expect(await screen.findByRole('img', { name: /Робик: Думает/ })).toBeVisible();
    thinking.unmount();

    server = aPlayerSnapshot({ activeTraining: aTrainingJob({ status: 'RUNNING' }) });
    renderPlayerApp('/player/play');
    expect(await screen.findByRole('img', { name: /Робик: Учится/ })).toBeVisible();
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
});
