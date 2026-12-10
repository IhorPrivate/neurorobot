import { FEATURE } from '@/constants/features';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useLessonTimer`. */
export interface UseLessonTimerResult {
  elapsedMs: number;
  remainingMs: number;
  paused: boolean;
}

/**
 * Lesson clock, ticking locally from `SessionTimerDto` of the dashboard.
 *
 * @returns elapsed and remaining time and the pause flag
 * @throws Error not implemented in the skeleton: feature/14-admin-app
 */
export function useLessonTimer(): UseLessonTimerResult {
  return notImplemented(FEATURE.ADMIN_APP);
}
