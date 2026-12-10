import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { AvatarDto, JoinResponse, SessionLookupResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** What the pupil enters on the join page. */
export interface JoinForm {
  alias: string;
  robotName: string;
  avatar: AvatarDto;
}

/** Result of `useJoinSession`. */
export interface UseJoinSessionResult {
  /** Public data of the session of the code; null while loading or when the code is unknown. */
  lookup: SessionLookupResponse | null;
  join: (form: JoinForm) => Promise<JoinResponse>;
  joining: boolean;
  error: ApiProblem | null;
}

/**
 * Looks a session up by its code and joins it.
 *
 * @param code - session code of the link or the form
 * @returns the lookup, `join` and its request state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useJoinSession(code: string): UseJoinSessionResult {
  return notImplemented(FEATURE.PLAYER_APP, code);
}
