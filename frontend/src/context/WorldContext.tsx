import { createContext, type ReactElement, type ReactNode, useContext } from 'react';

import type { WorldLevelViewDto, WorldViewDto } from '@/types';

/** The world of the current session and its lookup helpers (docs/architecture.md f.2). */
export interface WorldContextValue {
  world: WorldViewDto | null;
  /** Level of a stage, or null outside stages 1 and 2. */
  level: (stageNo: number) => WorldLevelViewDto | null;
  observationTitle: (key: string) => string;
  actionTitle: (key: string) => string;
}

/** The context itself, for providers and for tests that supply their own value. */
export const WorldContext = createContext<WorldContextValue | null>(null);

/** Value while no world is loaded: no level, and a key is its own title. */
const INITIAL: WorldContextValue = {
  world: null,
  level: () => null,
  observationTitle: (key) => key,
  actionTitle: (key) => key,
};

/** Props of `WorldProvider`. */
export interface WorldProviderProps {
  /** The complete value; the empty world when omitted. */
  value?: WorldContextValue;
  children: ReactNode;
}

/**
 * Publishes the world to a route tree. Placeholder of the skeleton: it publishes the given value
 * or the empty world; building the value from a `WorldViewDto` belongs to feature/05-ui-kit.
 *
 * @param props - the value to publish and the subtree
 */
export function WorldProvider({ value = INITIAL, children }: WorldProviderProps): ReactElement {
  return <WorldContext value={value}>{children}</WorldContext>;
}

/**
 * The world of the nearest `WorldProvider`.
 *
 * @throws Error outside a `WorldProvider`
 */
export function useWorldContext(): WorldContextValue {
  const value = useContext(WorldContext);
  if (value === null) throw new Error('useWorldContext must be used inside WorldProvider');
  return value;
}
