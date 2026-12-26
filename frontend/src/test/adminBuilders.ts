import { ApiProblem } from '@/services/httpClient';
import { aBoard, aSession, aStep, aState, anArchitecture, anEvent, aScene, aWorld, someParameters } from '@/test/uiKitBuilders';
import type {
  AdminDashboard,
  AdminMeResponse,
  AdminSessionSummaryDto,
  AttemptDto,
  AttemptReplay,
  DashboardAnalyticsDto,
  DashboardParticipantDto,
  EventOf,
  ModelDto,
  ModelVersionSummaryDto,
  ProblemCode,
  ProblemDetail,
  SessionSnapshot,
  StageProgressDto,
  WorldSummaryDto,
  WorldViewDto,
} from '@/types';

/** Builders of the admin-app tests (docs: feature 14 test-plan.md). */

/** The id the builders give a participant called `alias`. */
export function participantIdOf(alias: string): string {
  return `p-${alias}`;
}

/**
 * The logged-in teacher.
 *
 * @param overrides - fields to change
 */
export function aMe(overrides: Partial<AdminMeResponse> = {}): AdminMeResponse {
  return { adminId: '11111111-1111-4111-8111-111111111111', username: 'teacher', sessionExpiresAt: '2026-12-10T18:00:00Z', ...overrides };
}

/**
 * Progress of one stage.
 *
 * @param stageNo - the stage
 * @param overrides - fields to change
 */
export function aStageProgress(stageNo: number, overrides: Partial<StageProgressDto> = {}): StageProgressDto {
  return { stageNo, status: 'OPEN', attemptsUsed: 0, maxAttempts: 3, unlockedAt: null, closedAt: null, ...overrides };
}

/**
 * One dashboard row of the participant `alias`.
 *
 * @param alias - alias; the participant id is `p-<alias>`
 * @param overrides - fields of the row to change
 */
export function aRow(alias: string, overrides: Partial<DashboardParticipantDto> = {}): DashboardParticipantDto {
  return {
    participant: {
      participantId: participantIdOf(alias),
      alias,
      robotName: `Robot ${alias}`,
      avatar: { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' },
      status: 'PLAYING',
      online: true,
      joinedAt: '2026-12-10T09:00:00Z',
      lastSeenAt: null,
    },
    stage: 1,
    stages: [aStageProgress(1)],
    walletBalance: 10,
    currentModelId: `m-${alias}`,
    currentModelRevision: 1,
    hiddenLayerSizes: [3],
    activeAttemptId: null,
    activeTrainingJobId: null,
    lastStrategy: null,
    stageScores: [],
    overallScore: 0,
    ...overrides,
  };
}

/**
 * Analytics of the server.
 *
 * @param overrides - fields to change
 */
export function anAnalytics(overrides: Partial<DashboardAnalyticsDto> = {}): DashboardAnalyticsDto {
  return {
    participantCount: 0,
    onlineCount: 0,
    readyCount: 0,
    waitingCount: 0,
    stage1SuccessCount: 0,
    stage2SuccessCount: 0,
    stageSuccessCounts: [0, 0],
    attemptsTotal: 0,
    attemptsSuccessful: 0,
    collisionsTotal: 0,
    dangerousDecisionsTotal: 0,
    otherMistakesTotal: 0,
    trainingJobsCompleted: 0,
    strategyCounts: { EXPLORER: 0, CAUTIOUS: 0, REWARD_SEEKER: 0 },
    ...overrides,
  };
}

/**
 * Session snapshot with fields changed (id `s1`, code `ABC234`, ACTIVE, stage 1).
 *
 * @param version - session version
 * @param overrides - fields to change
 */
export function aSessionOf(version: number, overrides: Partial<SessionSnapshot> = {}): SessionSnapshot {
  return { ...aSession(version), startedAt: '2026-12-10T09:00:00Z', ...overrides };
}

/**
 * `aWorld()` with the five levels of the contract's manifest (a built dashboard is already localised, so these names are what the page shows).
 */
export function aLevelsWorld(): WorldViewDto {
  const world = aWorld();
  const names = ['Architect', 'Trainer', 'Navigator', 'Pathfinder', 'Traveller'];
  return { ...world, levels: world.levels.slice(0, 1).flatMap((first) => names.map((name, i) => ({ ...first, stageNo: i + 1, name }))) };
}

/**
 * The teacher's dashboard of session `s1`: version 5, ACTIVE, one hour-free 30 minute budget, empty board.
 *
 * @param overrides - fields to change
 */
export function aDashboard(overrides: Partial<AdminDashboard> = {}): AdminDashboard {
  const session = overrides.session ?? aSessionOf(5);
  return {
    session,
    joinUrl: 'https://neurorobot.test/player/join?code=ABC234',
    world: aWorld(),
    timer: { plannedDurationMs: 1_800_000, elapsedMs: session.elapsedMs, effectiveElapsedMs: session.elapsedMs, pauseTotalMs: 0, remainingMs: 1_800_000 - session.elapsedMs },
    participants: [],
    leaderboard: aBoard({ sessionId: session.id, version: 3, overall: [], quality: [], speed: [] }),
    analytics: anAnalytics(),
    serverTime: '2026-12-10T09:00:00Z',
    ...overrides,
  };
}

/**
 * An entry of the teacher's session list.
 *
 * @param session - the session
 * @param worldTitle - title of its world
 */
export function aSummary(session: SessionSnapshot = aSessionOf(5), worldTitle = 'Robot'): AdminSessionSummaryDto {
  return { session, worldTitle, createdAt: '2026-12-10T08:00:00Z' };
}

/**
 * A world of the create form.
 *
 * @param overrides - fields to change
 */
export function aWorldSummary(overrides: Partial<WorldSummaryDto> = {}): WorldSummaryDto {
  return {
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    title: 'Робот-дослідник',
    description: 'Робот шукає вихід із лабіринту',
    type: 'GRID_NAVIGATION',
    levels: [
      { stageNo: 1, name: 'Архітектор' },
      { stageNo: 2, name: 'Тренер' },
    ],
    ...overrides,
  };
}

/**
 * A model version of a participant (4 inputs, one hidden layer of 3, 3 actions).
 *
 * @param overrides - fields to change
 */
export function aModel(overrides: Partial<ModelDto> = {}): ModelDto {
  const architecture = anArchitecture([4, 3, 3]);
  return {
    id: 'model-1',
    revision: 1,
    parentModelId: null,
    sourceModelId: null,
    stageNo: 1,
    origin: 'INITIAL',
    architecture,
    parameters: someParameters(architecture),
    sha256: 'abc',
    createdAt: '2026-12-10T09:00:00Z',
    ...overrides,
  };
}

/**
 * An entry of the model history.
 *
 * @param id - version id
 * @param revision - revision
 * @param overrides - fields to change
 */
export function aVersion(id: string, revision: number, overrides: Partial<ModelVersionSummaryDto> = {}): ModelVersionSummaryDto {
  return {
    id,
    revision,
    parentModelId: null,
    sourceModelId: null,
    stageNo: 1,
    origin: 'INITIAL',
    hiddenLayerSizes: [3],
    observationKeys: ['obs0', 'obs1', 'obs2', 'obs3'],
    current: false,
    createdAt: '2026-12-10T09:00:00Z',
    ...overrides,
  };
}

/**
 * One scored attempt.
 *
 * @param id - attempt id
 * @param overrides - fields to change
 */
export function anAttempt(id: string, overrides: Partial<AttemptDto> = {}): AttemptDto {
  return {
    id,
    stageNo: 1,
    attemptNo: 1,
    modelId: 'model-1',
    modelRevision: 1,
    status: 'SUCCESS',
    endReason: 'GOAL',
    startedAt: '2026-12-10T09:00:00Z',
    finishedAt: '2026-12-10T09:01:00Z',
    steps: 12,
    simulatedTicks: 12,
    mistakes: 1,
    collisions: 1,
    dangerousDecisions: 0,
    otherMistakes: 0,
    bonusesCollected: 0,
    qualityScore: 80,
    speedScore: 60,
    combinedScore: 70,
    rewardSum: 1,
    coinsEarned: 5,
    best: false,
    ...overrides,
  };
}

/**
 * The replay of an attempt: two steps on the standard scene.
 *
 * @param attempt - the attempt
 * @param overrides - fields to change
 */
export function aReplay(attempt: AttemptDto = anAttempt('a1'), overrides: Partial<AttemptReplay> = {}): AttemptReplay {
  return {
    attempt,
    model: aModel(),
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    environmentSeed: 1,
    environmentDigest: 'digest',
    tickIntervalMs: 400,
    theoreticalMinTicks: 8,
    scene: { ...aScene() },
    initialState: aState({}, 0),
    steps: [aStep({ stepNo: 1, state: aState({ y: 3 }, 1) }), aStep({ stepNo: 2, state: aState({ y: 2 }, 2) })],
    ...overrides,
  };
}

/**
 * A rejection with a problem code, as the service layer raises it.
 *
 * @param code - problem code
 * @param status - HTTP status
 * @param extra - more members of the problem body (`retryAfterSeconds`, `currentStateVersion`)
 */
export function aProblem(code: ProblemCode, status: number, extra: Partial<ProblemDetail> = {}): ApiProblem {
  return new ApiProblem({ type: `urn:neurorobot:problem:${code.toLowerCase()}`, title: code, status, code, ...extra });
}

/**
 * `attempt.finished` of participant `alias` with a complete payload.
 *
 * @param version - session version of the envelope
 * @param alias - participant alias
 * @param data - payload fields to change
 * @param id - fixed envelope id, to build a replacement with the same content
 */
export function aFinished(version: number, alias: string, data: Partial<EventOf<'attempt.finished'>['data']> = {}, id?: string): EventOf<'attempt.finished'> {
  return anEvent(
    'attempt.finished',
    version,
    {
      participantId: participantIdOf(alias),
      attempt: anAttempt('a1'),
      stages: [aStageProgress(1, { attemptsUsed: 1 })],
      scores: { stages: [], overallScore: 0, finalStanding: null },
      ...data,
    },
    id,
  );
}

/**
 * `participant.status` of participant `alias` with a complete payload.
 *
 * @param version - session version of the envelope
 * @param alias - participant alias
 * @param change - what happened
 * @param online - presence after the change
 */
export function aStatus(version: number, alias: string, change: EventOf<'participant.status'>['data']['change'], online = true): EventOf<'participant.status'> {
  const row = aRow(alias);
  return anEvent('participant.status', version, { participant: { ...row.participant, online, status: change === 'JOINED' ? 'JOINED' : row.participant.status }, stage: 1, stages: [aStageProgress(1)], change });
}
