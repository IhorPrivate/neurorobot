import { useEffect, useState } from 'react';

import { STAGE_TITLES } from '@/constants/playerTexts';
import { playerReplayPath } from '@/constants/routes';
import { usePlayerContext } from '@/context/PlayerContext';
import { listAttempts } from '@/services/attemptService';
import type { AttemptDto } from '@/types';
import { type AttemptRowView, attemptRowViews } from '@/utils/attemptView';

/** Result of `useAttemptHistory`. */
export interface UseAttemptHistoryResult {
  attempts: AttemptDto[];
  loading: boolean;
}

/** What the list view shows. */
export interface AttemptHistoryView {
  loading: boolean;
  rows: AttemptRowView[];
}

interface Loaded {
  stageKey: string;
  attempts: AttemptDto[];
}

/**
 * Own scored attempts; fetched again whenever the participant state version changes.
 *
 * @param stage - one stage; every stage when omitted
 * @returns the attempts and their loading state
 */
export function useAttemptHistory(stage?: number): UseAttemptHistoryResult {
  const { snapshot } = usePlayerContext();
  const version = snapshot?.version ?? null;
  const stageKey = stage === undefined ? 'all' : String(stage);
  const [loaded, setLoaded] = useState<Loaded | null>(null);

  useEffect(() => {
    let cancelled = false;
    void listAttempts(stage).then(
      (response) => {
        if (!cancelled) setLoaded({ stageKey, attempts: response.items });
      },
      () => {
        if (!cancelled) setLoaded((prev) => (prev?.stageKey === stageKey ? prev : { stageKey, attempts: [] }));
      },
    );
    return () => {
      cancelled = true;
    };
  }, [stage, stageKey, version]);

  const ready = loaded !== null && loaded.stageKey === stageKey;
  return { attempts: ready ? loaded.attempts : [], loading: !ready };
}

/**
 * The attempt list as rows ready to render.
 *
 * @param stage - one stage; every stage when omitted (rows then name their stage)
 * @returns the rows and the loading flag
 */
export function useAttemptHistoryView(stage?: number): AttemptHistoryView {
  const { attempts, loading } = useAttemptHistory(stage);
  return { loading, rows: attemptRowViews(attempts, STAGE_TITLES, stage === undefined, playerReplayPath) };
}
