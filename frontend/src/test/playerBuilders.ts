import { type RenderResult, render } from '@testing-library/react';
import { createElement, type ReactElement } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { type Mock, vi } from 'vitest';

import { ConnectionProvider, type ConnectionContextValue } from '@/context/ConnectionContext';
import { PlayerContext, type PlayerContextValue } from '@/context/PlayerContext';
import { WorldProvider } from '@/context/WorldContext';
import { PlayerRoutes } from '@/routes/PlayerRoutes';
import { ApiProblem } from '@/services/httpClient';
import {
  anArchitecture,
  AN_AVATAR,
  aScene,
  aSession,
  aWorld,
  someParameters,
} from '@/test/uiKitBuilders';
import type {
  AttemptDto,
  ModelDto,
  PlayerPermissionsDto,
  PlayerSnapshot,
  ProblemCode,
  ProblemDetail,
  ShopItemDto,
  StageProgressDto,
  TrainingJobDto,
  WorldViewDto,
} from '@/types';

/** Builders and render helpers of the player-app tests (docs: feature 13 test-plan.md). */

/**
 * World of the player tests: `aWorld()` completed with scoring, levels, strategies and a call to action.
 *
 * @param overrides - fields to change
 */
export function aPlayerWorld(overrides: Partial<WorldViewDto> = {}): WorldViewDto {
  const base = aWorld();
  const architectures = [[], [2], [3]].map((hiddenLayerSizes) => ({ hiddenLayerSizes }));
  return {
    ...base,
    title: 'Робот-исследователь',
    scoring: { collisionPenalty: 10, dangerPenalty: 5, otherPenalty: 2, qualityWeight: 0.5, speedWeight: 0.5 },
    levels: base.levels.map((level) => ({
      ...level,
      allowedArchitectures: architectures,
      scene: { ...aScene() },
      allowedStrategies: level.stageNo === 1 ? ['EXPLORER'] : ['EXPLORER', 'CAUTIOUS', 'REWARD_SEEKER'],
    })),
    strategies: [
      { strategy: 'EXPLORER', title: 'Исследователь', description: 'Пробует разные ходы.' },
      { strategy: 'CAUTIOUS', title: 'Осторожный', description: 'Избегает опасных клеток.' },
      { strategy: 'REWARD_SEEKER', title: 'Охотник за наградой', description: 'Идёт за бонусами.' },
    ],
    cta: { title: 'Ещё роботов', text: 'Продолжить дома', url: 'https://example.org/robots' },
    ...overrides,
  };
}

/**
 * Progress of one stage: stage 1 is OPEN, stage 2 LOCKED.
 *
 * @param stageNo - the stage
 * @param overrides - fields to change
 */
export function aStageProgress(stageNo: 1 | 2, overrides: Partial<StageProgressDto> = {}): StageProgressDto {
  return {
    stageNo,
    status: stageNo === 1 ? 'OPEN' : 'LOCKED',
    attemptsUsed: 0,
    maxAttempts: 3,
    unlockedAt: stageNo === 1 ? '2026-12-10T09:00:00Z' : null,
    closedAt: null,
    ...overrides,
  };
}

/**
 * Permissions of the participant; all allowed unless changed.
 *
 * @param overrides - fields to change
 */
export function aPermissions(overrides: Partial<PlayerPermissionsDto> = {}): PlayerPermissionsDto {
  const allowed = { allowed: true, reason: null };
  return {
    canEditArchitecture: allowed,
    canEditWeights: allowed,
    canTrain: allowed,
    canBuy: allowed,
    canStartAttempt: allowed,
    ...overrides,
  };
}

/**
 * A model version.
 *
 * @param overrides - fields to change
 * @param units - units of each layer, input first; default `[4, 3]` (no hidden layer)
 */
export function aModel(overrides: Partial<ModelDto> = {}, units: readonly number[] = [4, 3]): ModelDto {
  const architecture = anArchitecture(units);
  return {
    id: '11111111-1111-4111-8111-111111111111',
    revision: 1,
    parentModelId: null,
    sourceModelId: null,
    stageNo: 1,
    origin: 'INITIAL',
    architecture,
    parameters: someParameters(architecture),
    sha256: 'abc123',
    createdAt: '2026-12-10T09:00:00Z',
    ...overrides,
  };
}

/**
 * One scored attempt of stage 1: a SUCCESS with quality 80, speed 60, combined 70.
 *
 * @param overrides - fields to change
 */
export function anAttempt(overrides: Partial<AttemptDto> = {}): AttemptDto {
  return {
    id: '22222222-2222-4222-8222-222222222222',
    stageNo: 1,
    attemptNo: 1,
    modelId: '11111111-1111-4111-8111-111111111111',
    modelRevision: 1,
    status: 'SUCCESS',
    endReason: 'GOAL',
    startedAt: '2026-12-10T09:05:00Z',
    finishedAt: '2026-12-10T09:05:20Z',
    steps: 12,
    simulatedTicks: 12,
    mistakes: 1,
    collisions: 1,
    dangerousDecisions: 0,
    otherMistakes: 0,
    bonusesCollected: 1,
    qualityScore: 80,
    speedScore: 60,
    combinedScore: 70,
    rewardSum: 1.5,
    coinsEarned: 40,
    best: true,
    ...overrides,
  };
}

/**
 * A training job: RUNNING, 20 of 100 episodes.
 *
 * @param overrides - fields to change
 */
export function aTrainingJob(overrides: Partial<TrainingJobDto> = {}): TrainingJobDto {
  const job: TrainingJobDto = {
    id: '33333333-3333-4333-8333-333333333333',
    stageNo: 2,
    packKey: 'pack-100',
    strategy: 'EXPLORER',
    status: 'RUNNING',
    requestedEpisodes: 100,
    completedEpisodes: 20,
    cost: 30,
    inputModelId: '11111111-1111-4111-8111-111111111111',
    outputModelId: null,
    createdAt: '2026-12-10T09:10:00Z',
    startedAt: '2026-12-10T09:10:01Z',
    finishedAt: null,
    errorCode: null,
    summary: { meanReward: null, successRate: null, firstQuarterSuccessRate: null, lastQuarterSuccessRate: null, meanSteps: null },
    ...overrides,
  };
  // a plain completion ran every requested episode; override both to build a stopped-early job
  if (job.status === 'COMPLETED' && overrides.completedEpisodes === undefined) {
    return { ...job, completedEpisodes: job.requestedEpisodes };
  }
  return job;
}

/**
 * A shop item: a SENSOR for 20 coins that is available.
 *
 * @param overrides - fields to change
 */
export function aShopItem(overrides: Partial<ShopItemDto> = {}): ShopItemDto {
  return {
    key: 'sensor-left',
    kind: 'SENSOR',
    title: 'Левый датчик',
    description: 'Видит стену слева.',
    price: 20,
    stages: [2],
    episodes: null,
    observationKey: 'obs3',
    maxPurchasesPerStage: 1,
    purchasedAtStage: 0,
    available: true,
    unavailableReason: null,
    ...overrides,
  };
}

/**
 * An error as the HTTP client rejects with it.
 *
 * @param status - HTTP status
 * @param code - problem code
 * @param extra - other fields of the problem body
 */
export function aProblem(status: number, code: ProblemCode, extra: Partial<ProblemDetail> = {}): ApiProblem {
  return new ApiProblem({
    type: `urn:neurorobot:problem:${code.toLowerCase().replaceAll('_', '-')}`,
    title: code,
    status,
    code,
    ...extra,
  });
}

/**
 * Snapshot of a pupil in stage 1 of an ACTIVE session: version 7, model `[4, 3]`, balance 100, all allowed.
 *
 * @param overrides - fields to change
 */
export function aPlayerSnapshot(overrides: Partial<PlayerSnapshot> = {}): PlayerSnapshot {
  const session = { ...aSession(5), stage: 1 };
  return {
    participantId: '44444444-4444-4444-8444-444444444444',
    sessionId: session.id,
    version: 7,
    session,
    participant: {
      participantId: '44444444-4444-4444-8444-444444444444',
      alias: 'Мышонок',
      robotName: 'Робик',
      avatar: AN_AVATAR,
      status: 'PLAYING',
      online: true,
      joinedAt: '2026-12-10T08:55:00Z',
      lastSeenAt: '2026-12-10T09:00:00Z',
    },
    stage: 1,
    attemptsUsed: 0,
    stages: [aStageProgress(1), aStageProgress(2)],
    walletBalance: 100,
    currentModel: aModel(),
    activeAttempt: null,
    activeTraining: null,
    lastTraining: null,
    ownedUpgradeKeys: [],
    scores: { stages: [], overallScore: 0, finalStanding: null },
    permissions: aPermissions(),
    world: aPlayerWorld(),
    serverTime: '2026-12-10T09:00:00Z',
    ...overrides,
  };
}

/** Options of `renderWithPlayer`. */
export interface RenderWithPlayerOptions {
  /** Snapshot of the context; `aPlayerSnapshot()` by default, `null` for none. */
  snapshot?: PlayerSnapshot | null;
  /** Fields of the connection value to change; status is `online` by default. */
  connection?: Partial<ConnectionContextValue>;
  /** Path of the `MemoryRouter`; `/player/play` by default. */
  path?: string;
}

/** What `renderWithPlayer` returns besides the render result: the spies of the provided values. */
export type PlayerRender = RenderResult & { dispatch: Mock; resync: Mock; noteVersions: Mock; refresh: Mock };

/**
 * Renders `ui` under a `MemoryRouter`, a `PlayerContext` made from the snapshot (spy `dispatch`, `refresh`),
 * a `ConnectionProvider` value (`online`, spy `resync`, `noteVersions`) and a `WorldProvider`.
 *
 * @param ui - the subject
 * @param options - snapshot, connection overrides, path
 */
export function renderWithPlayer(ui: ReactElement, options: RenderWithPlayerOptions = {}): PlayerRender {
  const snapshot = options.snapshot === undefined ? aPlayerSnapshot() : options.snapshot;
  const dispatch = vi.fn();
  const refresh = vi.fn(() => Promise.resolve());
  const resync = vi.fn(() => Promise.resolve());
  const noteVersions = vi.fn();
  const player: PlayerContextValue = {
    snapshot,
    liveAttempt: null,
    liveTraining: null,
    loading: false,
    error: null,
    dispatch,
    refresh,
  };
  const connection: ConnectionContextValue = {
    status: 'online',
    syncing: false,
    lastSyncAt: null,
    resync,
    noteVersions,
    ...options.connection,
  };
  const world = createElement(WorldProvider, { world: snapshot?.world ?? null, children: ui });
  const result = render(
    createElement(
      MemoryRouter,
      { initialEntries: [options.path ?? '/player/play'] },
      createElement(ConnectionProvider, {
        value: connection,
        children: createElement(PlayerContext, { value: player }, world),
      }),
    ),
  );
  return Object.assign(result, { dispatch, resync: connection.resync as Mock, noteVersions: connection.noteVersions as Mock, refresh });
}

/**
 * Renders the real `PlayerRoutes` at `path` where `AppRoutes` mounts it. The calling file mocks the
 * services and `@/services/realtimeClient` (with `createFakeRealtimeClient`).
 *
 * @param path - absolute path, for example `/player/play`
 */
export function renderPlayerApp(path: string): RenderResult {
  return render(
    createElement(
      MemoryRouter,
      { initialEntries: [path] },
      createElement(
        Routes,
        null,
        createElement(Route, { path: '/player/*', element: createElement(PlayerRoutes) }),
      ),
    ),
  );
}
