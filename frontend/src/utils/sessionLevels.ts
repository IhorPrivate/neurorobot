import type { SessionStatus } from '@/types';

/**
 * Whether a session is over. This, never a stage number, is the test of "final" on every page:
 * a finished session holds the last level run plus one in `stage` (2 to 6), a cancelled one its unchanged stage.
 *
 * @param status - status of the session
 * @returns true for FINISHED and CANCELLED
 */
export function isSessionOver(status: SessionStatus): boolean {
  return status === 'FINISHED' || status === 'CANCELLED';
}

/**
 * Levels of a session that were run, `L`: the number the rating divides by (robotics contract, section 13).
 * The same rule as `SessionLevels.levelsRun` of the server; nothing else carries it.
 *
 * @param status - status of the session
 * @param stage - stage of the session (`SessionSnapshot.stage`)
 * @returns 0 for LOBBY; `stage` for ACTIVE and CANCELLED; `stage - 1` for FINISHED
 * @example levelsRun('FINISHED', 3) // 2: the session was finished after level 2
 */
export function levelsRun(status: SessionStatus, stage: number): number {
  switch (status) {
    case 'LOBBY':
      return 0;
    case 'ACTIVE':
    case 'CANCELLED':
      return stage;
    case 'FINISHED':
      return stage - 1;
  }
}
