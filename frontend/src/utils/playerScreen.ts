import { STAGE_TITLES } from '@/constants/playerTexts';
import type { PlayerSnapshot } from '@/types';
import { isPaused } from '@/utils/playerGuards';
import { isSessionOver } from '@/utils/sessionLevels';

/** The view the play page shows. */
export type PlayerScreen = 'lobby' | 'architect' | 'trainer' | 'waiting' | 'final';

/** Result of `usePlayerScreen`. */
export interface UsePlayerScreenResult {
  screen: PlayerScreen;
  /** True while the teacher's pause is in force. */
  paused: boolean;
}

/**
 * The name of a level by its number.
 *
 * @param stageNo - stage number, 1 for the first level
 * @returns the name in the interface language; empty for a number without a name
 */
export function stageTitle(stageNo: number): string {
  const titles: Readonly<Record<number, string>> = STAGE_TITLES;
  return titles[stageNo] ?? '';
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
  if (isSessionOver(session.status)) return { screen: 'final', paused };
  if (session.status === 'LOBBY' || stage === 0) return { screen: 'lobby', paused };
  const row = snapshot.stages[stage - 1];
  if (row === undefined) return { screen: 'lobby', paused };
  if (row.status === 'WAITING' || row.status === 'CLOSED' || snapshot.participant.status === 'WAITING') {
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
  if (snapshot === null) return false;
  const progress = snapshot.stages[snapshot.stage - 1];
  return progress?.status === 'OPEN' && progress.attemptsUsed >= 1 && snapshot.participant.status !== 'WAITING';
}
