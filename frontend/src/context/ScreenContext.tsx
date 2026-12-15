import { createContext, type ReactElement, type ReactNode, useContext, useMemo } from 'react';

import { ConnectionProvider } from '@/context/ConnectionContext';
import { useScreenBoard } from '@/hooks/useScreenBoard';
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

/** Props of `ScreenProvider`. */
export interface ScreenProviderProps {
  /** Id of the session shown; the provider is remounted (`key`) when it changes. */
  sessionId: string;
  children: ReactNode;
}

/**
 * Publishes the projector's state to the `/screen` tree. The socket of the role `screen` is
 * opened only while the token is accepted; a refused or lost access leaves the idle connection.
 *
 * @param props - the session id and the subtree
 */
export function ScreenProvider({ sessionId, children }: ScreenProviderProps): ReactElement {
  const { screen, leaderboard, authorised, error, destinations, sync, onFailedOpens } = useScreenBoard(sessionId);
  const value = useMemo<ScreenContextValue>(
    () => ({ screen, leaderboard, authorised, error }),
    [screen, leaderboard, authorised, error],
  );
  return (
    <ScreenContext value={value}>
      {authorised ? (
        <ConnectionProvider role="screen" destinations={destinations} sync={sync} onFailedOpens={onFailedOpens}>
          {children}
        </ConnectionProvider>
      ) : (
        <ConnectionProvider>{children}</ConnectionProvider>
      )}
    </ScreenContext>
  );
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
