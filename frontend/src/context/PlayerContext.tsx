import { createContext, type ReactElement, type ReactNode, useContext } from 'react';

import type { ApiProblem } from '@/services/httpClient';
import type {
  AttemptDto,
  AttemptFinishedData,
  AttemptStepData,
  AttemptStepDto,
  EnvironmentStateDto,
  PlayerSnapshot,
  SessionSnapshot,
  TrainingFinishedData,
  TrainingJobStatus,
  TrainingProgressData,
  TrainingSummaryDto,
} from '@/types';

/** The scored run in progress, built from `attempt.step` events (docs/architecture.md f.2). */
export interface LiveAttempt {
  attemptId: string;
  stageNo: number;
  attemptNo: number;
  tickIntervalMs: number;
  /** Steps confirmed by the server so far, in order. */
  steps: AttemptStepDto[];
  /** Last confirmed environment state. */
  state: EnvironmentStateDto;
  /** Set when attempt.finished arrived. */
  result: AttemptDto | null;
}

/** The unfinished training job, built from `training.progress` events. */
export interface LiveTraining {
  jobId: string;
  status: TrainingJobStatus;
  requestedEpisodes: number;
  completedEpisodes: number;
  /** One point per progress window, for the reward chart. */
  curve: Array<{ toEpisode: number; meanReward: number; successRate: number }>;
  summary: TrainingSummaryDto;
}

/** Actions of the player reducer. */
export type PlayerAction =
  | { type: 'snapshot/loaded'; snapshot: PlayerSnapshot }
  | { type: 'session/changed'; session: SessionSnapshot }
  | { type: 'state/patched'; stateVersion: number; patch: Partial<PlayerSnapshot> }
  | { type: 'attempt/step'; data: AttemptStepData }
  | { type: 'attempt/finished'; data: AttemptFinishedData }
  | { type: 'training/progress'; data: TrainingProgressData }
  | { type: 'training/finished'; data: TrainingFinishedData }
  | { type: 'reset' };

/** Shared state of the `/player` tree. */
export interface PlayerContextValue {
  snapshot: PlayerSnapshot | null;
  liveAttempt: LiveAttempt | null;
  liveTraining: LiveTraining | null;
  loading: boolean;
  error: ApiProblem | null;
  dispatch: (action: PlayerAction) => void;
  refresh: () => Promise<void>;
}

/** The context itself, for providers and for tests that supply their own value. */
export const PlayerContext = createContext<PlayerContextValue | null>(null);

/** Value before anything is loaded. */
const INITIAL: PlayerContextValue = {
  snapshot: null,
  liveAttempt: null,
  liveTraining: null,
  loading: false,
  error: null,
  dispatch: () => undefined,
  refresh: () => Promise.resolve(),
};

/** Props of `PlayerProvider`. */
export interface PlayerProviderProps {
  children: ReactNode;
}

/**
 * Publishes the participant's state to the `/player` tree. Placeholder of the skeleton: it
 * publishes the empty state; feature/13-player-app publishes `usePlayerSnapshot()` instead.
 *
 * @param props - the subtree
 */
export function PlayerProvider({ children }: PlayerProviderProps): ReactElement {
  return <PlayerContext value={INITIAL}>{children}</PlayerContext>;
}

/**
 * The participant's state of the nearest `PlayerProvider`.
 *
 * @throws Error outside a `PlayerProvider`
 */
export function usePlayerContext(): PlayerContextValue {
  const value = useContext(PlayerContext);
  if (value === null) throw new Error('usePlayerContext must be used inside PlayerProvider');
  return value;
}
