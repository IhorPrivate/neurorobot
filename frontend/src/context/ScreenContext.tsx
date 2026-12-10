import { createContext, type ReactElement, type ReactNode, useContext } from 'react';

import type { ApiProblem } from '@/services/httpClient';
import type { LeaderboardView, ScreenSessionResponse } from '@/types';

/** Shared state of the `/screen` tree (docs/architecture.md f.2). */
export interface ScreenContextValue {
  screen: ScreenSessionResponse | null;
  leaderboard: LeaderboardView | null;
  /** False until the screen token was exchanged for the cookie. */
  authorised: boolean;
  error: ApiProblem | null;
}

/** The context itself, for providers and for tests that supply their own value. */
export const ScreenContext = createContext<ScreenContextValue | null>(null);

/** Value before the token was exchanged. */
const INITIAL: ScreenContextValue = {
  screen: null,
  leaderboard: null,
  authorised: false,
  error: null,
};

/** Props of `ScreenProvider`. */
export interface ScreenProviderProps {
  children: ReactNode;
}

/**
 * Publishes the projector's state to the `/screen` tree. Placeholder of the skeleton: it
 * publishes the empty state; feature/15-screen-app publishes `useScreenBoard(sessionId)` instead.
 *
 * @param props - the subtree
 */
export function ScreenProvider({ children }: ScreenProviderProps): ReactElement {
  return <ScreenContext value={INITIAL}>{children}</ScreenContext>;
}

/**
 * The projector's state of the nearest `ScreenProvider`.
 *
 * @throws Error outside a `ScreenProvider`
 */
export function useScreenContext(): ScreenContextValue {
  const value = useContext(ScreenContext);
  if (value === null) throw new Error('useScreenContext must be used inside ScreenProvider');
  return value;
}
