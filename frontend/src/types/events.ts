/**
 * Realtime event types, copied verbatim from docs/contracts/events.md (sections 3 and 4).
 * Change them only together with that document.
 */
import type {
  AttemptDto,
  AttemptStepDto,
  LeaderboardView,
  ModelOrigin,
  ParticipantDto,
  PlayerScoresDto,
  PresentationDto,
  SessionSnapshot,
  StageProgressDto,
  TrainingJobDto,
  TrainingJobStatus,
  TrainingSummaryDto,
} from './index';

// ---- envelope --------------------------------------------------------------------------------

/** The one JSON object every STOMP message body holds. */
export interface EventEnvelope<TType extends string, TData> {
  /** UUID of this event. Unique; use it only to drop duplicates. */
  id: string;
  /** Event name, see section 4. */
  type: TType;
  /** Publication time, ISO-8601 UTC, server clock. */
  at: string;
  /** `game_sessions.state_version` at publication (`SessionSnapshot.version`). */
  sessionVersion: number;
  /** Typed payload, see section 4. */
  data: TData;
}

// ---- session.* -------------------------------------------------------------------------------

/** session.updated */
export interface SessionUpdatedData {
  session: SessionSnapshot;
  change: 'STARTED' | 'STAGE_UNLOCKED';
}

/** session.paused - the teacher's message is `session.pauseMessage`. */
export interface SessionPausedData {
  session: SessionSnapshot;
}

/** session.resumed */
export interface SessionResumedData {
  session: SessionSnapshot;
}

/** session.finished - the final table itself is read by REST (or arrives as leaderboard.updated). */
export interface SessionFinishedData {
  session: SessionSnapshot;
  outcome: 'FINISHED' | 'CANCELLED';
}

// ---- participant.status ----------------------------------------------------------------------

/** participant.status */
export interface ParticipantStatusData {
  participant: ParticipantDto;
  /** The participant's current stage, 0..6. */
  stage: number;
  stages: StageProgressDto[];
  change: 'JOINED' | 'RECOVERED' | 'READY' | 'NOT_READY' | 'WAITING' | 'ONLINE' | 'OFFLINE';
}

// ---- model.updated ---------------------------------------------------------------------------

/** Never carries weights or biases: the client reads them with GET /player/model. */
export interface ModelUpdatedData {
  participantId: string;
  /** Participant state version after the change. */
  stateVersion: number;
  modelId: string;
  revision: number;
  parentModelId: string | null;
  origin: ModelOrigin;
  stageNo: number;
  hiddenLayerSizes: number[];
  observationKeys: string[];
}

// ---- training.* ------------------------------------------------------------------------------

/** training.progress */
export interface TrainingProgressData {
  participantId: string;
  jobId: string;
  status: TrainingJobStatus; // QUEUED | RUNNING | PAUSED here
  requestedEpisodes: number;
  /** Cumulative; never decreases for a job. */
  completedEpisodes: number;
  /** Exploration rate used for the last finished episode, 0..1; null before the first one. */
  epsilon: number | null;
  /** The episodes finished since the previous progress event; null when none (status change only). */
  window: {
    fromEpisode: number;
    toEpisode: number;
    meanReward: number;
    successRate: number; // 0..1
    meanSteps: number;
  } | null;
  /** Aggregate over all episodes done so far. */
  summary: TrainingSummaryDto;
}

/** training.finished */
export interface TrainingFinishedData {
  participantId: string;
  /** Participant state version after the job was finalised. */
  stateVersion: number;
  /** Final job (status COMPLETED, FAILED or CANCELLED) without `episodes`. */
  job: TrainingJobDto;
  /** Currency returned for a failed job, 0 otherwise. */
  refundedAmount: number;
  walletBalance: number;
}

// ---- attempt.* -------------------------------------------------------------------------------

/** attempt.step */
export interface AttemptStepData {
  participantId: string;
  attemptId: string;
  stageNo: number;
  attemptNo: number;
  step: AttemptStepDto;
}

/** attempt.finished */
export interface AttemptFinishedData {
  participantId: string;
  /** Participant state version after the attempt was settled. */
  stateVersion: number;
  attempt: AttemptDto;
  /** True when this attempt became the participant's best of its stage. */
  newBest: boolean;
  /** Currency granted for this attempt (equals `attempt.coinsEarned`). */
  coinsEarned: number;
  walletBalance: number;
  stages: StageProgressDto[];
  /** The participant's own scores after the attempt; `finalStanding` is null here. */
  scores: PlayerScoresDto;
}

// ---- leaderboard.updated ---------------------------------------------------------------------

/** leaderboard.updated */
export type LeaderboardUpdatedData = LeaderboardView;

// ---- presentation.updated --------------------------------------------------------------------

/** presentation.updated - the lesson presentation on the projector; complete in itself, newer `version` wins. */
export type PresentationUpdatedData = PresentationDto;

// ---- union -----------------------------------------------------------------------------------

/** Every event the server publishes, discriminated by `type`. */
export type NeuroRobotEvent =
  | EventEnvelope<'session.updated', SessionUpdatedData>
  | EventEnvelope<'session.paused', SessionPausedData>
  | EventEnvelope<'session.resumed', SessionResumedData>
  | EventEnvelope<'session.finished', SessionFinishedData>
  | EventEnvelope<'participant.status', ParticipantStatusData>
  | EventEnvelope<'model.updated', ModelUpdatedData>
  | EventEnvelope<'training.progress', TrainingProgressData>
  | EventEnvelope<'training.finished', TrainingFinishedData>
  | EventEnvelope<'attempt.step', AttemptStepData>
  | EventEnvelope<'attempt.finished', AttemptFinishedData>
  | EventEnvelope<'leaderboard.updated', LeaderboardUpdatedData>
  | EventEnvelope<'presentation.updated', PresentationUpdatedData>;

/** Name of an event (`type` of the envelope). */
export type NeuroRobotEventType = NeuroRobotEvent['type'];

/** The event of one name, for typed handlers: `EventOf<'attempt.step'>`. */
export type EventOf<TType extends NeuroRobotEventType> = Extract<NeuroRobotEvent, { type: TType }>;
