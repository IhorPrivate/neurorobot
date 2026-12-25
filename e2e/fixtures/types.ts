/*
 * Response shapes of the REST routes the acceptance suite reads, copied by hand from
 * docs/contracts/openapi.yaml (this project never imports from frontend/). Only the fields the
 * helpers and cases use are listed; the server may send more.
 */

/** Status of a session. */
export type SessionStatus = 'LOBBY' | 'ACTIVE' | 'FINISHED' | 'CANCELLED';
/** The three training strategies. */
export type TrainingStrategy = 'EXPLORER' | 'CAUTIOUS' | 'REWARD_SEEKER';
/** Status of a scored attempt. */
export type AttemptStatus = 'RUNNING' | 'SUCCESS' | 'FAILURE' | 'ABORTED';
/** Why an attempt ended. */
export type AttemptEndReason = 'GOAL' | 'LOOP' | 'TICK_LIMIT' | 'STAGE_CLOSED' | 'SESSION_FINISHED';
/** Status of a training job. */
export type TrainingJobStatus = 'QUEUED' | 'RUNNING' | 'PAUSED' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
/** What created a model version. */
export type ModelOrigin = 'INITIAL' | 'ARCHITECTURE' | 'MANUAL_WEIGHTS' | 'TRAINED' | 'ROLLBACK' | 'UPGRADE';

/** `ProblemDetail`: RFC 9457 body with the contract's extension members. */
export interface ProblemDetail {
  type: string;
  title: string;
  status: number;
  code: string;
  detail?: string;
  instance?: string;
  errors?: { field: string; message: string }[];
  currentStateVersion?: number;
  retryAfterSeconds?: number;
}

/** `SessionSnapshot`. */
export interface SessionSnapshot {
  id: string;
  code: string;
  status: SessionStatus;
  stage: number;
  paused: boolean;
  pauseMessage: string | null;
  version: number;
  worldKey: string;
  worldVersion: string;
  startedAt: string | null;
  endedAt: string | null;
  expiresAt: string;
  elapsedMs: number;
  effectiveElapsedMs: number;
  serverTime: string;
}

/** `CreateSessionResponse`. */
export interface CreateSessionResponse {
  session: SessionSnapshot;
  joinUrl: string;
  screenUrl: string;
  screenToken: string;
}

/** `WorldSummaryDto` (the fields the suite reads). */
export interface WorldSummary {
  worldKey: string;
  worldVersion: string;
  title: string;
}

/** `AdminSessionListResponse`. */
export interface AdminSessionList {
  items: { session: SessionSnapshot; worldTitle: string; createdAt: string }[];
}

/** `ParticipantDto`. */
export interface Participant {
  participantId: string;
  alias: string;
  robotName: string;
  avatar: { bodyColor: string; eyeStyle: string; detail: string };
  status: 'JOINED' | 'READY' | 'PLAYING' | 'WAITING' | 'FINISHED';
  online: boolean;
  joinedAt: string;
  lastSeenAt: string | null;
}

/** `StageProgressDto`. */
export interface StageProgress {
  stageNo: number;
  status: 'LOCKED' | 'OPEN' | 'WAITING' | 'CLOSED';
  attemptsUsed: number;
  maxAttempts: number;
  unlockedAt: string | null;
  closedAt: string | null;
}

/** `StageScoreDto`: the one best successful attempt of a stage. */
export interface StageScore {
  stageNo: number;
  attemptId: string;
  attemptNo: number;
  quality: number;
  speed: number;
  combined: number;
  simulatedTicks: number;
}

/** `ModelArchitecture`. */
export interface ModelArchitecture {
  schemaVersion: 1;
  observationKeys: string[];
  actionKeys: string[];
  layers: { kind: 'INPUT' | 'DENSE' | 'OUTPUT'; units: number; activation: 'LINEAR' | 'TANH' | 'RELU' }[];
}

/** `ModelParameters`: `weights[k].values[to * cols + from]`. */
export interface ModelParameters {
  schemaVersion: 1;
  weights: { rows: number; cols: number; values: number[] }[];
  biases: number[][];
}

/** `ModelDto`. */
export interface ModelDto {
  id: string;
  revision: number;
  parentModelId: string | null;
  sourceModelId: string | null;
  stageNo: number;
  origin: ModelOrigin;
  architecture: ModelArchitecture;
  parameters: ModelParameters;
  sha256: string;
  createdAt: string;
}

/** `ModelVersionSummaryDto`. */
export interface ModelVersionSummary {
  id: string;
  revision: number;
  parentModelId: string | null;
  sourceModelId: string | null;
  stageNo: number;
  origin: ModelOrigin;
  hiddenLayerSizes: number[];
  observationKeys: string[];
  current: boolean;
  createdAt: string;
}

/** `ModelHistoryResponse`, newest first. */
export interface ModelHistory {
  items: ModelVersionSummary[];
}

/** `ModelCommandResponse`. */
export interface ModelCommandResponse {
  stateVersion: number;
  model: ModelDto;
}

/** `ModelDiffResponse`. */
export interface ModelDiffResponse {
  fromModelId: string;
  fromRevision: number;
  toModelId: string;
  toRevision: number;
  comparable: boolean;
  changedCount: number;
  weights: { layer: number; to: number; from: number; before: number; after: number; delta: number }[];
  biases: { layer: number; index: number; before: number; after: number; delta: number }[];
}

/** `DecisionTraceResponse` (the fields the suite reads). */
export interface DecisionTraceResponse {
  modelId: string;
  revision: number;
  source: { attemptId: string; stepNo: number } | null;
  observationKeys: string[];
  observation: number[];
  actionScores: { actionKey: string; value: number }[];
  chosenAction: string;
}

/** `EnvironmentStateDto`. */
export interface EnvironmentState {
  tick: number;
  ended: boolean;
  data: Record<string, unknown>;
}

/** `AttemptDto`. */
export interface AttemptDto {
  id: string;
  stageNo: number;
  attemptNo: number;
  modelId: string;
  modelRevision: number;
  status: AttemptStatus;
  endReason: AttemptEndReason | null;
  startedAt: string;
  finishedAt: string | null;
  steps: number;
  simulatedTicks: number | null;
  mistakes: number;
  collisions: number;
  dangerousDecisions: number;
  otherMistakes: number;
  bonusesCollected: number;
  qualityScore: number | null;
  speedScore: number | null;
  combinedScore: number | null;
  rewardSum?: number;
  coinsEarned?: number;
  best?: boolean;
}

/** `AttemptListResponse`. */
export interface AttemptList {
  items: AttemptDto[];
}

/** `StartAttemptResponse`. */
export interface StartAttemptResponse {
  stateVersion: number;
  attempt: AttemptDto;
  initialState: EnvironmentState;
  tickIntervalMs: number;
}

/** `AttemptStepDto`. */
export interface AttemptStep {
  stepNo: number;
  observation: number[];
  action: string;
  qValues: number[];
  reward: number;
  events: string[];
  mistakesDelta: number;
  state: EnvironmentState;
}

/** `AttemptReplay`. */
export interface AttemptReplay {
  attempt: AttemptDto;
  model: ModelDto;
  worldKey: string;
  worldVersion: string;
  tickIntervalMs: number;
  theoreticalMinTicks: number;
  scene: Record<string, unknown>;
  initialState: EnvironmentState;
  steps: AttemptStep[];
}

/** `TrainingJobDto`; `episodes` only from `GET /player/train/{jobId}`. A finished job has a null checkpoint: the curve comes from `episodes`. */
export interface TrainingJobDto {
  id: string;
  stageNo: number;
  packKey: string;
  strategy: TrainingStrategy;
  status: TrainingJobStatus;
  requestedEpisodes: number;
  completedEpisodes: number;
  cost: number;
  inputModelId: string;
  outputModelId: string | null;
  createdAt: string;
  startedAt: string | null;
  finishedAt: string | null;
  errorCode: string | null;
  summary: {
    meanReward: number | null;
    successRate: number | null;
    firstQuarterSuccessRate: number | null;
    lastQuarterSuccessRate: number | null;
    meanSteps: number | null;
  };
  episodes?: { episodeNo: number; totalReward: number; steps: number; success: boolean }[];
}

/** `TrainResponse`. */
export interface TrainResponse {
  stateVersion: number;
  job: TrainingJobDto;
  walletBalance: number;
  transaction: WalletTransaction | null;
}

/** `WalletTransactionDto`. */
export interface WalletTransaction {
  id: string;
  amount: number;
  balanceAfter: number;
  reason: string;
  sourceType: string;
  sourceId: string | null;
  createdAt: string;
}

/** `WalletHistoryResponse`, newest first. */
export interface WalletHistoryResponse {
  balance: number;
  transactions: WalletTransaction[];
}

/** `PurchaseResponse`. */
export interface PurchaseResponse {
  stateVersion: number;
  purchase: { id: string; stageNo: number; upgradeKey: string; price: number };
  walletBalance: number;
  model: ModelDto | null;
}

/** `PermissionDto`. */
export interface Permission {
  allowed: boolean;
  reason: string | null;
}

/** `WorldViewDto` (the fields the suite reads). */
export interface WorldView {
  worldKey: string;
  worldVersion: string;
  title: string;
  observations: { key: string; title: string; description: string; min: number; max: number; base: boolean }[];
  actions: { key: string; title: string; description: string }[];
  strategies: { strategy: TrainingStrategy; title: string; description: string }[];
  levels: {
    stageNo: number;
    name: string;
    maxAttempts: number;
    tickIntervalMs: number;
    allowedArchitectures: { hiddenLayerSizes: number[] }[];
    weightsEditable: boolean;
    allowedStrategies: TrainingStrategy[];
  }[];
}

/** `PlayerSnapshot`: the authoritative state of one pupil. */
export interface PlayerSnapshot {
  participantId: string;
  sessionId: string;
  /** Participant state version: the `expectedStateVersion` of player commands. */
  version: number;
  session: SessionSnapshot;
  participant: Participant;
  stage: number;
  attemptsUsed: number;
  stages: StageProgress[];
  walletBalance: number;
  currentModel: ModelDto;
  activeAttempt: { id: string; stageNo: number; attemptNo: number; modelId: string; stepNo: number; state: EnvironmentState } | null;
  activeTraining: TrainingJobDto | null;
  lastTraining: TrainingJobDto | null;
  ownedUpgradeKeys: string[];
  scores: {
    stages: StageScore[];
    overallScore: number;
    finalStanding: {
      participantCount: number;
      overallPosition: number;
      qualityPosition: number | null;
      speedPosition: number | null;
    } | null;
  };
  permissions: {
    canEditArchitecture: Permission;
    canEditWeights: Permission;
    canTrain: Permission;
    canBuy: Permission;
    canStartAttempt: Permission;
  };
  world: WorldView;
  serverTime: string;
}

/** `DashboardParticipantDto`. */
export interface DashboardParticipant {
  participant: Participant;
  stage: number;
  stages: StageProgress[];
  walletBalance: number;
  currentModelId: string;
  currentModelRevision: number;
  hiddenLayerSizes: number[];
  activeAttemptId: string | null;
  activeTrainingJobId: string | null;
  lastStrategy: TrainingStrategy | null;
  stageScores: StageScore[];
  overallScore: number;
}

/** `LeaderboardRowDto`. */
export interface LeaderboardRow {
  position: number;
  participantId: string;
  alias: string;
  robotName: string;
  avatar: { bodyColor: string; eyeStyle: string; detail: string };
  currentStage: number;
  completedStages: number;
  overallScore: number;
  stageScores: StageScore[];
}

/** `NominationRowDto`. */
export interface NominationRow {
  position: number;
  participantId: string;
  alias: string;
  robotName: string;
  value: number;
}

/** `LeaderboardView`: the three tables. A frame is 30 to 34 KB for 30 pupils. */
export interface LeaderboardView {
  sessionId: string;
  version: number;
  final: boolean;
  preliminary: boolean;
  stage: number;
  generatedAt: string;
  overall: LeaderboardRow[];
  quality: NominationRow[];
  speed: NominationRow[];
}

/** `AdminDashboard` (the fields the suite reads). */
export interface AdminDashboard {
  session: SessionSnapshot;
  joinUrl: string;
  world: WorldView;
  timer: { plannedDurationMs: number; elapsedMs: number; effectiveElapsedMs: number; pauseTotalMs: number; remainingMs: number };
  participants: DashboardParticipant[];
  leaderboard: LeaderboardView;
  analytics: {
    participantCount: number;
    onlineCount: number;
    readyCount: number;
    waitingCount: number;
    stage1SuccessCount: number;
    stage2SuccessCount: number;
    stageSuccessCounts: number[];
    attemptsTotal: number;
    attemptsSuccessful: number;
    trainingJobsCompleted?: number;
    strategyCounts?: Record<TrainingStrategy, number>;
  };
  serverTime: string;
}

/** What a helper returns for a call: status, parsed body (JSON, or the raw text, or `undefined` when empty) and lower-case response headers. Problem bodies are returned, never thrown. */
export interface ApiResult<T = unknown> {
  status: number;
  body: T;
  headers: Record<string, string>;
}

/** `WorldListResponse`. */
export interface WorldList {
  items: (WorldSummary & { description: string; type: string; levels: { stageNo: number; name: string }[] })[];
}

/** `ScreenTokenResponse`. */
export interface ScreenTokenResponse {
  sessionId: string;
  screenUrl: string;
  screenToken: string;
}
