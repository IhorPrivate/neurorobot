import { FEATURE } from '@/constants/features';
import type { ScreenContextValue } from '@/context/ScreenContext';
import { notImplemented } from '@/utils/notImplemented';

/**
 * The provider logic of `ScreenContext`: fetch, realtime subscription, leaderboard gap rule.
 *
 * @param sessionId - id of the session
 * @returns the value `ScreenProvider` publishes
 * @throws Error not implemented in the skeleton: feature/15-screen-app
 */
export function useScreenBoard(sessionId: string): ScreenContextValue {
  return notImplemented(FEATURE.SCREEN_APP, sessionId);
}
