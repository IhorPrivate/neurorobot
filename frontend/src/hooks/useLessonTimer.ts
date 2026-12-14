import { useEffect, useState } from 'react';

import { TIMER_TICK_MS } from '@/constants/admin';
import { useAdminContext } from '@/context/AdminContext';
import type { SessionSnapshot } from '@/types';

/** Result of `useLessonTimer`. */
export interface UseLessonTimerResult {
  elapsedMs: number;
  remainingMs: number;
  paused: boolean;
}

/** Budget when the dashboard is not there yet. */
const NO_BUDGET_MS = 0;

/** Local time each session object reached the admin tree; filled by `noteSessionArrival` above the pages. */
const arrivals = new WeakMap<SessionSnapshot, number>();

/**
 * Records the local time a session object arrived (load, event, command answer). Called by the
 * provider's dispatch, which outlives the pages, so a timer mounted later still counts from the
 * arrival and not from its own mount. The first record of an object wins.
 *
 * @param session - the session object that has just arrived
 * @param at - local time of the arrival
 */
export function noteSessionArrival(session: SessionSnapshot, at: number = Date.now()): void {
  if (!arrivals.has(session)) arrivals.set(session, at);
}

/** The session object a clock reading belongs to, and the local time that object arrived. */
interface Anchor {
  session: SessionSnapshot;
  at: number;
}

/**
 * Lesson clock, ticking locally from the dashboard. The server's `elapsedMs` is anchored at the
 * local time a new session object arrived (load, event, command answer: `noteSessionArrival`; the
 * hook's own clock reading when nothing recorded it) and grows every second
 * (the anchor is at most one tick early) while the lesson is started and not ended; a pause does not stop it (it is the 30-minute wall
 * clock). Server time is never compared with the local clock.
 *
 * @returns elapsed and remaining time and the pause flag
 */
export function useLessonTimer(): UseLessonTimerResult {
  const { dashboard } = useAdminContext();
  const session = dashboard?.session ?? null;
  const [now, setNow] = useState(() => Date.now());
  const [anchor, setAnchor] = useState<Anchor | null>(null);

  if (session !== null && anchor?.session !== session) setAnchor({ session, at: arrivals.get(session) ?? now });

  const running = session !== null && session.status === 'ACTIVE' && session.startedAt !== null && session.endedAt === null;
  // The clock reading is kept fresh while a session is shown, so an anchor is never taken from a stale reading.
  const shown = session !== null;
  useEffect(() => {
    if (!shown) return;
    const timer = setInterval(() => {
      setNow(Date.now());
    }, TIMER_TICK_MS);
    return () => {
      clearInterval(timer);
    };
  }, [shown]);

  const planned = dashboard?.timer.plannedDurationMs ?? NO_BUDGET_MS;
  const base = session?.elapsedMs ?? 0;
  const elapsedMs = running && anchor !== null && anchor.session === session ? base + Math.max(0, now - anchor.at) : base;
  return { elapsedMs, remainingMs: planned - elapsedMs, paused: session?.paused ?? false };
}
