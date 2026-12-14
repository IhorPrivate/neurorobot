import { useEffect, useMemo, useRef } from 'react';

import { EVENT } from '@/constants/events';
import type { PlayerContextValue } from '@/context/PlayerContext';
import type { SnapshotSyncOptions } from '@/hooks/useSnapshotSync';
import { getAttemptReplay } from '@/services/attemptService';
import { getModel } from '@/services/modelService';
import { getPlayerSnapshot } from '@/services/participantService';
import { PLAYER_QUEUE, sessionTopic } from '@/services/realtimeClient';
import type { ModelUpdatedData, NeuroRobotEvent } from '@/types';
import { eventToAction } from '@/utils/playerReducer';

/** What `PlayerProvider` hands to `ConnectionProvider`. */
export interface PlayerLiveConnection {
  role?: 'player';
  destinations: readonly string[];
  sync?: SnapshotSyncOptions;
}

const NO_DESTINATIONS: readonly string[] = [];
const OFFLINE: PlayerLiveConnection = { destinations: NO_DESTINATIONS };

/**
 * The realtime side of the player state: which destinations to subscribe to, how to fetch the
 * snapshot and how to apply an event. Without a snapshot there is no session id and no role yet.
 *
 * @param player - the value of `usePlayerSnapshot`
 * @returns the props of `ConnectionProvider`
 */
export function usePlayerSync(player: PlayerContextValue): PlayerLiveConnection {
  const { dispatch } = player;
  const sessionId = player.snapshot?.sessionId ?? null;
  const latest = useRef(player);
  useEffect(() => {
    latest.current = player;
  });

  const sync = useMemo<SnapshotSyncOptions>(() => {
    /** Dispatches the steps of an attempt that the live state misses (reload in the middle of a run). */
    const fillSteps = async (attemptId: string): Promise<void> => {
      const replay = await getAttemptReplay(attemptId);
      const participantId = latest.current.snapshot?.participantId;
      if (participantId === undefined) return;
      for (const step of replay.steps) {
        dispatch({
          type: 'attempt/step',
          data: {
            participantId,
            attemptId,
            stageNo: replay.attempt.stageNo,
            attemptNo: replay.attempt.attemptNo,
            step,
          },
        });
      }
    };

    const readModel = async (data: ModelUpdatedData): Promise<void> => {
      if (latest.current.snapshot?.currentModel.id === data.modelId) {
        dispatch({ type: 'state/patched', stateVersion: data.stateVersion, patch: {} });
        return;
      }
      const currentModel = await getModel();
      dispatch({ type: 'state/patched', stateVersion: data.stateVersion, patch: { currentModel } });
    };

    return {
      refetchOnSessionEvent: true,
      fetchSnapshot: async () => {
        const snapshot = await getPlayerSnapshot();
        const live = latest.current.liveAttempt;
        dispatch({ type: 'snapshot/loaded', snapshot });
        const active = snapshot.activeAttempt;
        if (active !== null) {
          const known = live?.attemptId === active.id ? live.steps.length : 0;
          // A failed replay is not a failed sync: the step gap rule asks for it again.
          if (active.stepNo > known) await fillSteps(active.id).catch(() => undefined);
        }
        return { sessionVersion: snapshot.session.version, stateVersion: snapshot.version, leaderboardVersion: null };
      },
      applyEvent: (event: NeuroRobotEvent) => {
        if (event.type === EVENT.MODEL_UPDATED) {
          // A failed read leaves the version behind, so the next heartbeat notices and resyncs.
          void readModel(event.data).catch(() => undefined);
          return;
        }
        if (event.type === EVENT.ATTEMPT_STEP) {
          const { attemptId, step } = event.data;
          const live = latest.current.liveAttempt;
          const have = live?.attemptId === attemptId ? live.steps.length : 0;
          if (step.stepNo > have + 1) void fillSteps(attemptId).catch(() => undefined);
        }
        const action = eventToAction(event);
        if (action !== null) dispatch(action);
      },
      onStepGap: (attemptId: string) => {
        void fillSteps(attemptId).catch(() => undefined);
      },
    };
  }, [dispatch]);

  return useMemo<PlayerLiveConnection>(
    () =>
      sessionId === null
        ? OFFLINE
        : { role: 'player', destinations: [sessionTopic(sessionId), PLAYER_QUEUE], sync },
    [sessionId, sync],
  );
}
