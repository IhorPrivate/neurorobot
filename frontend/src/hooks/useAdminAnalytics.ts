import { useMemo } from 'react';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { useAdminContext } from '@/context/AdminContext';
import { hasActivity, liveAnalytics } from '@/utils/adminAnalytics';
import { levelsRun } from '@/utils/sessionLevels';

const T = ADMIN_BOARD_TEXTS.ANALYTICS;

/** One figure of the analytics panel. */
export interface AnalyticsItemView {
  key: string;
  label: string;
  value: number;
}

/** View model of `AnalyticsPanel`. */
export interface UseAdminAnalyticsResult {
  title: string;
  /** No dashboard yet: nothing is drawn. */
  ready: boolean;
  /** No attempt and no training yet: the panel shows the waiting text next to the counts. */
  waiting: boolean;
  waitingText: string;
  items: AnalyticsItemView[];
  strategiesTitle: string;
  strategies: AnalyticsItemView[];
}

/**
 * Analytics of the live session: counts from the rows, the rest from the server.
 *
 * @returns labelled figures, strategies and the waiting flag
 */
export function useAdminAnalytics(): UseAdminAnalyticsResult {
  const { dashboard } = useAdminContext();
  const session = dashboard?.session;
  const participants = dashboard?.participants;
  const server = dashboard?.analytics;
  return useMemo(() => {
    if (session === undefined || participants === undefined || server === undefined) {
      return { title: T.TITLE, ready: false, waiting: false, waitingText: T.EMPTY, items: [], strategiesTitle: T.STRATEGIES, strategies: [] };
    }
    const a = liveAnalytics({ participants, analytics: server });
    const item = (key: string, label: string, value: number): AnalyticsItemView => ({ key, label, value });
    return {
      title: T.TITLE,
      ready: true,
      waiting: !hasActivity(a),
      waitingText: T.EMPTY,
      items: [
        item('participantCount', T.PARTICIPANTS, a.participantCount),
        item('onlineCount', T.ONLINE, a.onlineCount),
        item('readyCount', T.READY, a.readyCount),
        item('waitingCount', T.WAITING, a.waitingCount),
        ...a.stageSuccessCounts
          .slice(0, Math.min(2, levelsRun(session.status, session.stage)))
          .map((count, i) => item(`stageSuccessCount-${String(i + 1)}`, T.STAGE_SUCCESS(i + 1), count)),
        item('attemptsTotal', T.ATTEMPTS_TOTAL, a.attemptsTotal),
        item('attemptsSuccessful', T.ATTEMPTS_SUCCESSFUL, a.attemptsSuccessful),
        item('collisionsTotal', T.COLLISIONS, a.collisionsTotal),
        item('dangerousDecisionsTotal', T.DANGEROUS, a.dangerousDecisionsTotal),
        item('otherMistakesTotal', T.OTHER_MISTAKES, a.otherMistakesTotal),
        item('trainingJobsCompleted', T.JOBS_COMPLETED, a.trainingJobsCompleted),
      ],
      strategiesTitle: T.STRATEGIES,
      strategies: [
        item('EXPLORER', ADMIN_BOARD_TEXTS.STRATEGY.EXPLORER, a.strategyCounts.EXPLORER),
        item('CAUTIOUS', ADMIN_BOARD_TEXTS.STRATEGY.CAUTIOUS, a.strategyCounts.CAUTIOUS),
        item('REWARD_SEEKER', ADMIN_BOARD_TEXTS.STRATEGY.REWARD_SEEKER, a.strategyCounts.REWARD_SEEKER),
      ],
    };
  }, [session, participants, server]);
}
