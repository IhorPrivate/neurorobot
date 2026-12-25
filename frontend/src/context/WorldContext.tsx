import { createContext, type ReactElement, type ReactNode, useContext, useMemo } from 'react';

import type { WorldLevelViewDto, WorldViewDto } from '@/types';

/** The world of the current session and its lookup helpers (docs/architecture.md f.2). */
export interface WorldContextValue {
  world: WorldViewDto | null;
  /** Level of a stage, or null for a stage the world has no level for. */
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
  /** The world of the session; no world when omitted or null. */
  world?: WorldViewDto | null;
  /** A complete value to publish as it is (tests); wins over `world`. */
  value?: WorldContextValue;
  children: ReactNode;
}

/** Lookup value of a loaded world: levels by `stageNo`, titles by key falling back to the key. */
function buildValue(world: WorldViewDto): WorldContextValue {
  const titles = (items: ReadonlyArray<{ key: string; title: string }>) => (key: string) =>
    items.find((item) => item.key === key)?.title ?? key;
  return {
    world,
    level: (stageNo) => world.levels.find((level) => level.stageNo === stageNo) ?? null,
    observationTitle: titles(world.observations),
    actionTitle: titles(world.actions),
  };
}

/**
 * Publishes the world to a route tree: the given `value`, or the lookups of `world`, or the empty world.
 *
 * @param props - the world or a ready value, and the subtree
 */
export function WorldProvider({ world = null, value, children }: WorldProviderProps): ReactElement {
  const built = useMemo(() => (world === null ? INITIAL : buildValue(world)), [world]);
  return <WorldContext value={value ?? built}>{children}</WorldContext>;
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
