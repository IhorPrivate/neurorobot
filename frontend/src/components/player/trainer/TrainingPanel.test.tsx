import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import type { ReactElement, ReactNode } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PROBLEM_TEXTS } from '@/constants/playerTexts';
import { WORLD_TEXTS } from '@/constants/texts/uk/worldTexts';
import { STRATEGY_NAMES, TRAINER_TEXTS, TRAINING_STATUS_TEXTS } from '@/constants/trainerTexts';
import { UI_TEXTS } from '@/constants/uiTexts';
import { ConnectionProvider, type ConnectionContextValue } from '@/context/ConnectionContext';
import { PlayerContext, PlayerProvider, type LiveTraining, type PlayerContextValue } from '@/context/PlayerContext';
import { WorldProvider } from '@/context/WorldContext';

import { getModelDiff } from '@/services/modelService';
import { getPlayerSnapshot } from '@/services/participantService';
import { PLAYER_QUEUE } from '@/services/realtimeClient';
import { getTrainingJob, startTraining } from '@/services/trainingService';
import { getShopCatalogue } from '@/services/walletService';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import {
  aPlayerSnapshot,
  aProblem,
  aShopItem,
  aStageProgress,
  aTrainingJob,
  renderWithPlayer,
} from '@/test/playerBuilders';
import { aLevelsSnapshot } from '@/test/levelsFixtures';
import { aDiff, anEvent } from '@/test/uiKitBuilders';
import type { PlayerSnapshot, ShopCatalogueResponse, TrainingSummaryDto } from '@/types';

import { localizeShopItems } from '@/utils/worldTexts';

import { TrainingPanel } from './TrainingPanel';

vi.mock('@/services/walletService');
vi.mock('@/services/trainingService');
vi.mock('@/services/modelService');
vi.mock('@/services/participantService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const START = TRAINER_TEXTS.TRAINING.START;
const SMALL = aShopItem({ key: 'pack-50', kind: 'TRAINING_PACK', title: 'Малий пакет', description: '50 спроб', price: 10, episodes: 50, stages: [1, 2], observationKey: null });
const BIG = aShopItem({ key: 'pack-500', kind: 'TRAINING_PACK', title: 'Великий пакет', description: '500 спроб', price: 90, episodes: 500, stages: [1, 2], observationKey: null });
const SENSOR = aShopItem({ key: 'sensor-left', stages: [2] });
const NO_SUMMARY: TrainingSummaryDto = { meanReward: null, successRate: null, firstQuarterSuccessRate: null, lastQuarterSuccessRate: null, meanSteps: null };

/** All providers around the subject; a rerender with another snapshot changes the state version the hooks watch. */
function Versioned({ snapshot, live = null, children }: { snapshot: PlayerSnapshot; live?: LiveTraining | null; children: ReactNode }): ReactElement {
  const player: PlayerContextValue = { snapshot, liveAttempt: null, liveTraining: live, loading: false, error: null, dispatch: vi.fn(), refresh: () => Promise.resolve() };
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

/** The reply to `startTraining`: a fresh job and the charged balance. */
function started(balance: number): Awaited<ReturnType<typeof startTraining>> {
  return { stateVersion: 8, job: aTrainingJob({ status: 'QUEUED', completedEpisodes: 0 }), walletBalance: balance, transaction: null };
}

/** The radio with the given name part, the label text included (title, description and reason). */
function radio(name: string | RegExp): HTMLInputElement {
  return screen.getByRole('radio', { name });
}

/** The real provider (reducer, sync, fake socket) around the panel; the server answers with `server.snapshot`. */
async function renderLive(server: { snapshot: PlayerSnapshot }): Promise<void> {
  vi.mocked(getPlayerSnapshot).mockImplementation(() => Promise.resolve(server.snapshot));
  render(
    <MemoryRouter initialEntries={['/player/play']}>
      <PlayerProvider>
        <TrainingPanel />
      </PlayerProvider>
    </MemoryRouter>,
  );
  await screen.findByRole('button', { name: START });
  await waitFor(() => {
    expect(fakeClients).not.toHaveLength(0);
  });
  act(() => {
    lastFakeClient().setStatus('online');
  });
  await waitFor(() => {
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
  });
}

beforeEach(() => {
  resetFakeRealtime();
  // The curve of a finished job comes from this read (R1-04); the default has no episodes, so no chart.
  vi.mocked(getTrainingJob).mockResolvedValue(aTrainingJob({ episodes: [] }));
  vi.mocked(getShopCatalogue).mockResolvedValue({ stage: 1, walletBalance: 100, items: [SMALL, BIG, SENSOR] });
});

describe('TrainingPanel', () => {
  // Red when a strategy carries another name than the specification's, every strategy is enabled at stage 1,
  // or the start sends other keys than the chosen pack and strategy.
  it('T69 TrainingPanel: the three strategies by the specification\'s names; at stage 1 only "Дослідник" enabled; start sends packKey and strategy', async () => {
    const user = userEvent.setup();
    vi.mocked(startTraining).mockResolvedValue(started(90));
    const stage1 = renderWithPlayer(<TrainingPanel />);

    await screen.findByText(/Малий пакет/);
    const names = [STRATEGY_NAMES.EXPLORER, STRATEGY_NAMES.CAUTIOUS, STRATEGY_NAMES.REWARD_SEEKER];
    expect(names).toEqual(['Дослідник', 'Обережний', 'Шукач винагород']);
    const [explorer, cautious, seeker] = names.map((name) => radio(new RegExp(`^${name}`)));
    expect(explorer).toBeEnabled();
    expect(explorer).toBeChecked();
    expect(cautious).toBeDisabled();
    expect(seeker).toBeDisabled();
    expect(screen.getAllByText(TRAINER_TEXTS.TRAINING.STRATEGY_LOCKED)).toHaveLength(2);
    expect(screen.queryByText(/Лівий датчик/)).not.toBeInTheDocument();

    await user.click(radio(/Великий пакет/));
    await user.click(screen.getByRole('button', { name: START }));

    expect(startTraining).toHaveBeenCalledTimes(1);
    expect(startTraining).toHaveBeenCalledWith({
      commandId: expect.stringMatching(/^[0-9a-f-]{36}$/) as string,
      expectedStateVersion: 7,
      packKey: 'pack-500',
      strategy: 'EXPLORER',
    });
    await waitFor(() => {
      expect(stage1.dispatch).toHaveBeenCalledWith(expect.objectContaining({ type: 'state/patched', patch: expect.objectContaining({ walletBalance: 90 }) as unknown }));
    });
    stage1.unmount();

    // Stage 2 opens all three.
    renderWithPlayer(<TrainingPanel />, { snapshot: aPlayerSnapshot({ stage: 2, stages: [aStageProgress(1, { status: 'CLOSED' }), aStageProgress(2, { status: 'OPEN' })] }) });
    await screen.findByText(/Малий пакет/);
    names.forEach((name) => {
      expect(radio(new RegExp(`^${name}`))).toBeEnabled();
    });
    await user.click(radio(new RegExp(`^${STRATEGY_NAMES.CAUTIOUS}`)));
    await user.click(screen.getByRole('button', { name: START }));
    expect(startTraining).toHaveBeenLastCalledWith(expect.objectContaining({ packKey: 'pack-50', strategy: 'CAUTIOUS' }));
  });

  // Red when progress is read from anything but the events, the chart gets no point per window, PAUSED is not told,
  // or the diff of a finished job is asked against the current model instead of the job's input and output.
  it('T70 TrainingPanel: training.progress events show episodes and percent and add chart points; PAUSED shows the pause text; training.finished COMPLETED shows the honest summary and requests the diff of input and output model', async () => {
    const server = { snapshot: aPlayerSnapshot() };
    vi.mocked(getModelDiff).mockResolvedValue(aDiff({ fromModelId: 'in-model', toModelId: server.snapshot.currentModel.id, changedCount: 5 }));
    await renderLive(server);
    const participantId = server.snapshot.participantId;
    const progress = (completed: number, window: { from: number; to: number; reward: number; success: number } | null, status: 'RUNNING' | 'PAUSED' = 'RUNNING') =>
      anEvent('training.progress', 5, {
        participantId,
        jobId: 'job-1',
        status,
        requestedEpisodes: 100,
        completedEpisodes: completed,
        epsilon: 0.4,
        window: window === null ? null : { fromEpisode: window.from, toEpisode: window.to, meanReward: window.reward, successRate: window.success, meanSteps: 9 },
        summary: NO_SUMMARY,
      });
    const chartLine = (): number => (document.querySelector('polyline')?.getAttribute('points') ?? '').split(' ').filter((p) => p !== '').length;

    act(() => {
      lastFakeClient().emit(PLAYER_QUEUE, progress(20, { from: 1, to: 20, reward: 1.5, success: 0.25 }));
    });
    expect(await screen.findByText(TRAINER_TEXTS.TRAINING.EPISODES(20, 100))).toBeVisible();
    expect(screen.getByText(TRAINER_TEXTS.TRAINING.PERCENT(20))).toBeVisible();
    expect(screen.getByText(TRAINING_STATUS_TEXTS.RUNNING)).toBeVisible();
    expect(screen.getByRole('progressbar', { name: TRAINER_TEXTS.TRAINING.EPISODES(20, 100) })).toHaveAttribute('value', '20');
    expect(screen.getByRole('button', { name: START })).toBeDisabled();
    expect(screen.getByRole('button', { name: START })).toHaveAccessibleDescription(TRAINER_TEXTS.TRAINING.BUSY);
    expect(chartLine()).toBe(1);

    act(() => {
      lastFakeClient().emit(PLAYER_QUEUE, progress(40, { from: 21, to: 40, reward: 2, success: 0.5 }));
    });
    expect(await screen.findByText(TRAINER_TEXTS.TRAINING.EPISODES(40, 100))).toBeVisible();
    expect(screen.getByText(TRAINER_TEXTS.TRAINING.PERCENT(40))).toBeVisible();
    expect(chartLine()).toBe(2);
    expect(screen.getByText(`${UI_TEXTS.CHART.EPISODE} 40`)).toBeVisible();

    act(() => {
      lastFakeClient().emit(PLAYER_QUEUE, progress(40, null, 'PAUSED'));
    });
    expect(await screen.findByText(TRAINER_TEXTS.TRAINING.PAUSED)).toBeVisible();
    expect(chartLine()).toBe(2);

    const output = server.snapshot.currentModel.id;
    const done = aTrainingJob({
      id: 'job-1',
      status: 'COMPLETED',
      completedEpisodes: 100,
      inputModelId: 'in-model',
      outputModelId: output,
      finishedAt: '2026-12-10T09:30:00Z',
      summary: { meanReward: 2, successRate: 0.5, firstQuarterSuccessRate: 0.2, lastQuarterSuccessRate: 0.6, meanSteps: 9 },
    });
    server.snapshot = aPlayerSnapshot({ version: 8, lastTraining: done, walletBalance: 100 });
    act(() => {
      lastFakeClient().emit(PLAYER_QUEUE, anEvent('training.finished', 5, { participantId, stateVersion: 8, job: done, refundedAmount: 0, walletBalance: 100 }));
    });

    const summary = await screen.findByRole('region', { name: TRAINER_TEXTS.SUMMARY.HEADING });
    expect(summary).toHaveTextContent(TRAINING_STATUS_TEXTS.COMPLETED);
    expect(summary).toHaveTextContent(`${TRAINER_TEXTS.SUMMARY.FIRST_QUARTER}20 %`);
    expect(summary).toHaveTextContent(`${TRAINER_TEXTS.SUMMARY.LAST_QUARTER}60 %`);
    expect(summary).toHaveTextContent(TRAINER_TEXTS.TRAINING.NO_GUARANTEE);
    expect(await within(summary).findByText(TRAINER_TEXTS.TRAINING.CHANGED(5))).toBeVisible();
    expect(getModelDiff).toHaveBeenCalledWith({ from: 'in-model', to: output });
  });

  // Red when the refund is hidden: the failed job must say that the points came back.
  it('T71 TrainingPanel: FAILED with a refund shows the refund text and the balance', async () => {
    const failed = aTrainingJob({ status: 'FAILED', cost: 90, errorCode: 'INTERNAL', completedEpisodes: 10 });
    renderWithPlayer(<TrainingPanel />, { snapshot: aPlayerSnapshot({ lastTraining: failed, walletBalance: 100 }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(TRAINER_TEXTS.TRAINING.FAILED(90));
    // The panel does not print the balance; the refunded balance shows in what can be bought again.
    expect(radio(/Великий пакет/)).toBeEnabled();
    expect(screen.getByRole('button', { name: START })).toBeEnabled();
  });

  // Red when the affordability test is inverted (`<` for `>`), or a server 422 shows nothing.
  it('T72 TrainingPanel: a pack dearer than the balance is disabled with "не вистачає очок"; a server 422 shows its text', async () => {
    const user = userEvent.setup();
    vi.mocked(startTraining).mockRejectedValue(aProblem(422, 'INSUFFICIENT_BALANCE'));
    const poor = renderWithPlayer(<TrainingPanel />, { snapshot: aPlayerSnapshot({ walletBalance: 50 }) });
    await screen.findByText(/Малий пакет/);

    expect(radio(/Великий пакет/)).toBeDisabled();
    expect(radio(/Великий пакет/).closest('label')).toHaveTextContent(TRAINER_TEXTS.TRAINING.NOT_ENOUGH);
    expect(radio(/Малий пакет/)).toBeEnabled();
    expect(radio(/Малий пакет/)).toBeChecked();

    await user.click(screen.getByRole('button', { name: START }));

    expect(await screen.findByRole('alert')).toHaveTextContent(PROBLEM_TEXTS.INSUFFICIENT_BALANCE);
    poor.unmount();

    renderWithPlayer(<TrainingPanel />, { snapshot: aPlayerSnapshot({ walletBalance: 5 }) });
    await screen.findByText(/Малий пакет/);
    expect(radio(/Малий пакет/)).toBeDisabled();
    expect(screen.getByRole('button', { name: START })).toBeDisabled();
    expect(screen.getByRole('button', { name: START })).toHaveAccessibleDescription(TRAINER_TEXTS.SHOP.NOT_ENOUGH);
  });

  // Red when a failed catalogue hides the "no packs" text, a stale catalogue overwrites the newer one,
  // or a finished job in the live state keeps the panel in progress (no outcome, start off).
  it('T116 TrainingPanel: failed catalogue shows "Пакети навчання зараз недоступні"; a stale answer is ignored; a finished job in the live state shows the outcome and enables start', async () => {
    let late: (value: ShopCatalogueResponse) => void = () => undefined;
    vi.mocked(getShopCatalogue)
      .mockImplementationOnce(() => new Promise((resolve) => { late = resolve; }))
      .mockResolvedValueOnce({ stage: 1, walletBalance: 100, items: [SMALL] })
      .mockRejectedValueOnce(new Error('offline'));
    const at = (version: number): ReactElement => (
      <Versioned snapshot={aPlayerSnapshot({ version })}>
        <TrainingPanel />
      </Versioned>
    );
    const view = render(at(7));
    view.rerender(at(8));
    expect(await screen.findByText(/Малий пакет/)).toBeVisible();
    await act(async () => {
      late({ stage: 1, walletBalance: 100, items: [BIG] });
      await Promise.resolve();
    });
    expect(screen.queryByText(/Великий пакет/)).not.toBeInTheDocument();
    view.rerender(at(9));
    await vi.waitFor(() => {
      expect(getShopCatalogue).toHaveBeenCalledTimes(3);
    });
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.getByText(/Малий пакет/)).toBeVisible();
    view.unmount();

    vi.mocked(getShopCatalogue).mockRejectedValue(new Error('offline'));
    const none = renderWithPlayer(<TrainingPanel />);
    expect(await screen.findByText(TRAINER_TEXTS.TRAINING.NO_PACKS)).toBeVisible();
    none.unmount();

    vi.mocked(getShopCatalogue).mockResolvedValue({ stage: 1, walletBalance: 100, items: [SMALL] });
    const done = aTrainingJob({ status: 'COMPLETED', completedEpisodes: 100, outputModelId: 'out', summary: { meanReward: 1, successRate: 0.5, firstQuarterSuccessRate: 0.2, lastQuarterSuccessRate: 0.6, meanSteps: 9 } });
    const live: LiveTraining = { jobId: done.id, status: 'COMPLETED', requestedEpisodes: 100, completedEpisodes: 100, curve: [], summary: done.summary };
    vi.mocked(getModelDiff).mockResolvedValue(aDiff());
    render(
      <Versioned snapshot={aPlayerSnapshot({ lastTraining: done })} live={live}>
        <TrainingPanel />
      </Versioned>,
    );
    expect(await screen.findByRole('region', { name: TRAINER_TEXTS.SUMMARY.HEADING })).toBeVisible();
    expect(screen.getByRole('button', { name: START })).toBeEnabled();
  });

  // Red when the chart of a finished job is not read from getTrainingJob, has no loading text, or a failed read hides the summary.
  it('T132 TrainingPanel: a finished job requests getTrainingJob(id) once and draws the chart in the summary; loading text first; a failed read shows the summary without the chart; a job with 0 episodes requests nothing', async () => {
    const done = aTrainingJob({ id: 'job-9', status: 'COMPLETED', completedEpisodes: 100, outputModelId: 'out' });
    const episodes = Array.from({ length: 20 }, (_v, i) => ({ episodeNo: i + 1, totalReward: i, steps: 8, success: i > 9 }));
    vi.mocked(getTrainingJob).mockResolvedValue({ ...done, episodes });
    vi.mocked(getModelDiff).mockResolvedValue(aDiff());
    const first = renderWithPlayer(<TrainingPanel />, { snapshot: aPlayerSnapshot({ lastTraining: done }) });

    expect(screen.getByText(TRAINER_TEXTS.TRAINING.CHART_LOADING)).toBeVisible();
    const summary = await screen.findByRole('region', { name: TRAINER_TEXTS.SUMMARY.HEADING });
    expect(await within(summary).findByRole('img', { name: TRAINER_TEXTS.TRAINING.CHART_TITLE })).toBeVisible();
    expect(screen.queryByText(TRAINER_TEXTS.TRAINING.CHART_LOADING)).not.toBeInTheDocument();
    expect(getTrainingJob).toHaveBeenCalledTimes(1);
    expect(getTrainingJob).toHaveBeenCalledWith('job-9');
    first.unmount();

    vi.mocked(getTrainingJob).mockRejectedValue(new Error('offline'));
    renderWithPlayer(<TrainingPanel />, { snapshot: aPlayerSnapshot({ lastTraining: done }) });
    const failed = await screen.findByRole('region', { name: TRAINER_TEXTS.SUMMARY.HEADING });
    await waitFor(() => {
      expect(screen.queryByText(TRAINER_TEXTS.TRAINING.CHART_LOADING)).not.toBeInTheDocument();
    });
    expect(within(failed).queryByRole('img', { name: TRAINER_TEXTS.TRAINING.CHART_TITLE })).not.toBeInTheDocument();
    expect(failed).toHaveTextContent(TRAINING_STATUS_TEXTS.COMPLETED);
  });

  // Red when the job with no episodes still reads the curve.
  it('T132 TrainingPanel: a job with 0 episodes requests nothing', async () => {
    renderWithPlayer(<TrainingPanel />, { snapshot: aPlayerSnapshot({ lastTraining: aTrainingJob({ status: 'FAILED', completedEpisodes: 0, errorCode: 'INTERNAL' }) }) });

    expect(await screen.findByRole('alert')).toBeVisible();
    expect(getTrainingJob).not.toHaveBeenCalled();
  });

  // Red when `comparable: false` reads as "weights did not change" in the training summary.
  it('T134 TrainingPanel: the summary of a job whose diff is not comparable shows NOT_COMPARABLE, never "Ваги не змінилися"', async () => {
    const done = aTrainingJob({ status: 'COMPLETED', completedEpisodes: 100, outputModelId: 'out' });
    const snapshot = aPlayerSnapshot({ lastTraining: done });
    vi.mocked(getModelDiff).mockResolvedValue(aDiff({ comparable: false, changedCount: 0, weights: [], biases: [], toModelId: snapshot.currentModel.id }));
    renderWithPlayer(<TrainingPanel />, { snapshot });

    expect(await screen.findByText(TRAINER_TEXTS.TRAINING.NOT_COMPARABLE)).toBeVisible();
    expect(screen.queryByText(TRAINER_TEXTS.TRAINING.NOTHING_CHANGED)).not.toBeInTheDocument();
  });

  // Red when `localizeShopItems` leaves a free item untranslated, or the free pack is not chosen first.
  it('X05 at level 3 the free starter pack is chosen under its Ukrainian title; a PACK_LIMIT_REACHED refusal shows its text', async () => {
    const user = userEvent.setup();
    const starter = aShopItem({ key: 'train.starter', kind: 'TRAINING_PACK', title: 'Starter training', description: '60 free training episodes', price: 0, episodes: 60, stages: [3, 4, 5], observationKey: null, maxPurchasesPerStage: 1 });
    // the service is mocked, so it translates the server's catalogue the way the real one does
    vi.mocked(getShopCatalogue).mockImplementation(() => Promise.resolve(localizeShopItems({ stage: 3, walletBalance: 100, items: [BIG, starter] })));
    vi.mocked(startTraining).mockRejectedValue(aProblem(422, 'PACK_LIMIT_REACHED'));
    renderWithPlayer(<TrainingPanel />, { snapshot: aLevelsSnapshot(3) });

    const title = WORLD_TEXTS.robotics?.items['train.starter']?.title ?? '';
    expect(title).not.toBe('');
    await screen.findByText(new RegExp(title));
    expect(radio(new RegExp(title))).toBeChecked();

    await user.click(screen.getByRole('button', { name: START }));

    expect(await screen.findByRole('alert')).toHaveTextContent(PROBLEM_TEXTS.PACK_LIMIT_REACHED);
    expect(startTraining).toHaveBeenCalledWith(expect.objectContaining({ packKey: 'train.starter' }));
  });
});
