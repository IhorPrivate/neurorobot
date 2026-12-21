import { EVENT } from '@/constants/events';
import type { LeaderboardView, NeuroRobotEvent, ScreenSessionResponse, SessionSnapshot } from '@/types';
import type { PresentationDto } from '@/types';

/** What the projector holds of the session. */
export interface ScreenBoardState {
  screen: ScreenSessionResponse | null;
  leaderboard: LeaderboardView | null;
}

/** Changes of `ScreenBoardState`. */
export type ScreenBoardAction =
  /** A fetched state; a null board keeps the previous one. */
  | { type: 'snapshot/loaded'; screen: ScreenSessionResponse; leaderboard: LeaderboardView | null }
  /** The session of a `session.*` event; ignored without a screen or when older than the held one. */
  | { type: 'session/changed'; session: SessionSnapshot }
  /** The board of `leaderboard.updated`; ignored unless newer than the held one. */
  | { type: 'leaderboard/changed'; leaderboard: LeaderboardView }
  /** The presentation of `presentation.updated`; ignored without a screen or unless newer than the held one. */
  | { type: 'presentation/changed'; presentation: PresentationDto };

/** State before the first fetch. */
export const INITIAL_SCREEN_BOARD: ScreenBoardState = { screen: null, leaderboard: null };

/**
 * Reducer of the projector state.
 *
 * @param state - the held state
 * @param action - the change
 */
export function screenBoardReducer(state: ScreenBoardState, action: ScreenBoardAction): ScreenBoardState {
  switch (action.type) {
    case 'snapshot/loaded':
      return { screen: action.screen, leaderboard: action.leaderboard ?? state.leaderboard };
    case 'session/changed':
      if (state.screen === null || action.session.version < state.screen.session.version) return state;
      return { ...state, screen: { ...state.screen, session: action.session } };
    case 'leaderboard/changed':
      if (state.leaderboard !== null && action.leaderboard.version <= state.leaderboard.version) return state;
      return { ...state, leaderboard: action.leaderboard };
    case 'presentation/changed':
      if (state.screen === null) return state;
      if (state.screen.presentation !== undefined && action.presentation.version <= state.screen.presentation.version) {
        return state;
      }
      return { ...state, screen: { ...state.screen, presentation: action.presentation } };
  }
}

/**
 * The state change an event asks for.
 *
 * @param event - a realtime event
 * @returns the action, or null for an event the projector does not use
 */
export function screenEventAction(event: NeuroRobotEvent): ScreenBoardAction | null {
  if (
    event.type === EVENT.SESSION_UPDATED ||
    event.type === EVENT.SESSION_PAUSED ||
    event.type === EVENT.SESSION_RESUMED ||
    event.type === EVENT.SESSION_FINISHED
  ) {
    return { type: 'session/changed', session: event.data.session };
  }
  if (event.type === EVENT.LEADERBOARD_UPDATED) {
    return { type: 'leaderboard/changed', leaderboard: event.data };
  }
  if (event.type === EVENT.PRESENTATION_UPDATED) {
    return { type: 'presentation/changed', presentation: event.data };
  }
  return null;
}
