import type { AdminDashboard, DashboardAnalyticsDto } from '@/types';

/**
 * Analytics with the counts that the rows can answer now (presence, ready, waiting, stage
 * successes) and every other field from the last server load.
 *
 * @param dashboard - the live dashboard
 * @returns the analytics to show
 */
export function liveAnalytics(dashboard: Pick<AdminDashboard, 'participants' | 'analytics'>): DashboardAnalyticsDto {
  const { participants, analytics } = dashboard;
  const withScore = (stageNo: number): number =>
    participants.filter((row) => row.stageScores.some((score) => score.stageNo === stageNo)).length;
  return {
    ...analytics,
    participantCount: participants.length,
    onlineCount: participants.filter((row) => row.participant.online).length,
    readyCount: participants.filter((row) => row.participant.status === 'READY').length,
    waitingCount: participants.filter((row) => row.stages.some((s) => s.stageNo === row.stage && s.status === 'WAITING')).length,
    stage1SuccessCount: withScore(1),
    stage2SuccessCount: withScore(2),
    stageSuccessCounts: analytics.stageSuccessCounts.map((_, i) => withScore(i + 1)),
  };
}

/**
 * Whether the server has reported any attempt or training yet.
 *
 * @param analytics - analytics to show
 */
export function hasActivity(analytics: DashboardAnalyticsDto): boolean {
  const { EXPLORER, CAUTIOUS, REWARD_SEEKER } = analytics.strategyCounts;
  return analytics.attemptsTotal > 0 || analytics.trainingJobsCompleted > 0 || EXPLORER + CAUTIOUS + REWARD_SEEKER > 0;
}
