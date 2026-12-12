import { createContext, type ReactElement, type ReactNode, useContext } from 'react';

import { ConnectionProvider } from '@/context/ConnectionContext';
import { WorldProvider } from '@/context/WorldContext';
import { usePlayerSnapshot } from '@/hooks/usePlayerSnapshot';
import { usePlayerSync } from '@/hooks/usePlayerSync';
import type { ApiProblem } from '@/services/httpClient';
import type { PlayerSnapshot } from '@/types';
import type { LiveAttempt, LiveTraining, PlayerAction } from '@/utils/playerReducer';

// The state types are defined beside the reducer (utils may not import this layer); the names stay here.
export type { LiveAttempt, LiveTraining, PlayerAction } from '@/utils/playerReducer';

/** Shared state of the `/player` tree. */
export interface PlayerContextValue {
  snapshot: PlayerSnapshot | null;
  liveAttempt: LiveAttempt | null;
  liveTraining: LiveTraining | null;
  loading: boolean;
  error: ApiProblem | null;
  dispatch: (action: PlayerAction) => void;
  refresh: () => Promise<void>;
}

/** The context itself, for providers and for tests that supply their own value. */
export const PlayerContext = createContext<PlayerContextValue | null>(null);

/** Props of `PlayerProvider`. */
export interface PlayerProviderProps {
  children: ReactNode;
}

/**
 * Publishes the participant's state to the play tree and, once the snapshot names the session,
 * opens the realtime connection and the world of that session around it.
 *
 * @param props - the subtree
 */
export function PlayerProvider({ children }: PlayerProviderProps): ReactElement {
  const value = usePlayerSnapshot();
  const live = usePlayerSync(value);
  return (
    <PlayerContext value={value}>
      <ConnectionProvider {...live}>
        <WorldProvider world={value.snapshot?.world ?? null}>{children}</WorldProvider>
      </ConnectionProvider>
    </PlayerContext>
  );
}

/**
 * The participant's state of the nearest `PlayerProvider`.
 *
 * @throws Error outside a `PlayerProvider`
 */
export function usePlayerContext(): PlayerContextValue {
  const value = useContext(PlayerContext);
  if (value === null) throw new Error('usePlayerContext must be used inside PlayerProvider');
  return value;
}
