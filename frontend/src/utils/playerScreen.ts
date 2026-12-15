import type { PlayerSnapshot } from '@/types';
import { isPaused } from '@/utils/playerGuards';

/** The view the play page shows. */
export type PlayerScreen = 'lobby' | 'architect' | 'trainer' | 'waiting' | 'final';

/** Result of `usePlayerScreen`. */
export interface UsePlayerScreenResult {
  screen: PlayerScreen;
  /** True while the teacher's pause is in force. */
  paused: boolean;
}

/**
 * Which view the play page shows (plan 3.1).
 *
 * @param snapshot - the participant's snapshot, or null while loading
 */
export function selectPlayerScreen(snapshot: PlayerSnapshot | null): UsePlayerScreenResult {
  const paused = isPaused(snapshot);
  if (snapshot === null) return { screen: 'lobby', paused };
  const { session, stage } = snapshot;
  if (session.status === 'FINISHED' || session.status === 'CANCELLED' || stage === 3) return { screen: 'final', paused };
  if (session.status === 'LOBBY' || stage === 0) return { screen: 'lobby', paused };
  if (stage !== 1 && stage !== 2) return { screen: 'lobby', paused };
  const progress = snapshot.stages[stage - 1]?.status;
  if (progress === 'WAITING' || progress === 'CLOSED' || snapshot.participant.status === 'WAITING') {
    return { screen: 'waiting', paused };
  }
  return { screen: stage === 1 ? 'architect' : 'trainer', paused };
}

/**
 * Whether "I finished the level" is offered: the stage is open and has at least one scored attempt.
 *
 * @param snapshot - the participant's snapshot, or null
 */
export function canCompleteStage(snapshot: PlayerSnapshot | null): boolean {
  if (snapshot === null || (snapshot.stage !== 1 && snapshot.stage !== 2)) return false;
  const progress = snapshot.stages[snapshot.stage - 1];
  return progress?.status === 'OPEN' && progress.attemptsUsed >= 1 && snapshot.participant.status !== 'WAITING';
}
