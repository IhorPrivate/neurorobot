import { LOCK, PROBLEM_TEXTS } from '@/constants/playerTexts';
import type { PermissionDto, PlayerPermissionsDto, PlayerSnapshot } from '@/types';

/** Whether the controls that change state are locked, and the pupil's reason. */
export interface ControlLock {
  locked: boolean;
  reason: string | null;
}

const DENIED: PermissionDto = { allowed: false, reason: null };

/** Permissions while nothing is loaded: everything denied, no reason known yet. */
export const ALL_DENIED: PlayerPermissionsDto = {
  canEditArchitecture: DENIED,
  canEditWeights: DENIED,
  canTrain: DENIED,
  canBuy: DENIED,
  canStartAttempt: DENIED,
};

/**
 * Why a control is disabled: the lock first, then the server's permission.
 *
 * @param lock - lock of the connection and the pause
 * @param permission - the server's answer for this action
 * @returns the text for the pupil, or null when the control may be used
 */
export function disabledReason(lock: ControlLock, permission: PermissionDto): string | null {
  if (lock.locked) return lock.reason ?? LOCK.LOADING;
  if (permission.allowed) return null;
  return permission.reason === null ? LOCK.LOADING : PROBLEM_TEXTS[permission.reason];
}

/**
 * True while the teacher's pause is in force for a running session.
 *
 * @param snapshot - the participant's snapshot, or null
 */
export function isPaused(snapshot: PlayerSnapshot | null): boolean {
  return snapshot !== null && snapshot.session.paused && snapshot.session.status === 'ACTIVE';
}
