import { describe, expect, it } from 'vitest';

import { STRATEGY_NAMES, TRAINER_TEXTS, TRAINING_STATUS_TEXTS } from '@/constants/trainerTexts';
import { aPlayerWorld, aShopItem, aTrainingJob } from '@/test/playerBuilders';
import { aDiff } from '@/test/uiKitBuilders';

import {
  buildOutcomeView,
  buildPackViews,
  buildProgressView,
  curveFromEpisodes,
  buildStrategyViews,
  buildSummaryRows,
  diffSummaryText,
  isUnfinishedStatus,
  firstAllowedStrategy,
  firstFreePack,
  progressPercent,
} from './trainingView';

const PACKS = [
  aShopItem({ key: 'pack-50', kind: 'TRAINING_PACK', title: 'Малий', price: 10, episodes: 50, stages: [1, 2], observationKey: null }),
  aShopItem({ key: 'pack-500', kind: 'TRAINING_PACK', title: 'Великий', price: 90, episodes: 500, stages: [1, 2], observationKey: null }),
];
const NO_DATA = TRAINER_TEXTS.SUMMARY.NO_DATA;

describe('trainingView', () => {
  // Red when a null rate is shown as 0 % instead of "—"/no data, or the percent is not of the requested episodes.
  it('T65 trainingView: percent of episodes, packs of the stage, honest summary with "—" for null rates', () => {
    expect(progressPercent(20, 100)).toBe(20);
    expect(progressPercent(1, 3)).toBe(33);
    expect(progressPercent(150, 100)).toBe(100);
    expect(progressPercent(-5, 100)).toBe(0);
    expect(progressPercent(5, 0)).toBe(0);
    const progress = buildProgressView('PAUSED', 40, 100);
    expect(progress).toMatchObject({ percent: 40, paused: true, statusText: TRAINING_STATUS_TEXTS.PAUSED });
    expect(progress.episodesText).toBe(TRAINER_TEXTS.TRAINING.EPISODES(40, 100));
    expect(buildProgressView('RUNNING', 1, 10).paused).toBe(false);

    // Packs of the stage: priced, selectable only when the balance covers the price.
    const views = buildPackViews(PACKS, 50, 'pack-50');
    expect(views.map((v) => [v.key, v.selected, v.disabledReason])).toEqual([
      ['pack-50', true, null],
      ['pack-500', false, TRAINER_TEXTS.SHOP.NOT_ENOUGH],
    ]);
    expect(views[0]?.priceText).toBe(TRAINER_TEXTS.COMMON.POINTS(10));
    expect(views[0]?.episodesText).toBe(TRAINER_TEXTS.TRAINING.EPISODES_IN_PACK(50));
    expect(buildPackViews([aShopItem({ kind: 'TRAINING_PACK', episodes: null })], 99, null)[0]?.episodesText).toBe('');
    expect(firstFreePack(buildPackViews(PACKS, 5, null))).toBe('pack-50');
    expect(firstFreePack(buildPackViews(PACKS.slice(1), 5, null))).toBe('pack-500');
    expect(firstFreePack([])).toBeNull();

    // Strategies: the specification's names, only the level's allowed ones are open.
    const strategies = buildStrategyViews(aPlayerWorld().strategies, ['EXPLORER'], 'EXPLORER');
    expect(strategies.map((s) => s.title)).toEqual([STRATEGY_NAMES.EXPLORER, STRATEGY_NAMES.CAUTIOUS, STRATEGY_NAMES.REWARD_SEEKER]);
    expect(strategies.map((s) => s.disabledReason)).toEqual([null, TRAINER_TEXTS.TRAINING.STRATEGY_LOCKED, TRAINER_TEXTS.TRAINING.STRATEGY_LOCKED]);
    expect(firstAllowedStrategy(strategies)).toBe('EXPLORER');
    expect(firstAllowedStrategy(buildStrategyViews(aPlayerWorld().strategies, [], null))).toBeNull();

    // Honest summary: a null rate is "no data", never 0 %.
    const rows = buildSummaryRows({ meanReward: null, successRate: null, firstQuarterSuccessRate: null, lastQuarterSuccessRate: 0.75, meanSteps: null });
    expect(rows.map((r) => r.value)).toEqual([NO_DATA, '75 %', NO_DATA, NO_DATA]);
    expect(buildSummaryRows({ meanReward: 1, successRate: 0, firstQuarterSuccessRate: 0.2, lastQuarterSuccessRate: 0.6, meanSteps: 12.34 }).map((r) => r.value)).toEqual(['20 %', '60 %', '0 %', '12,3']);
    const completed = buildOutcomeView(aTrainingJob({ status: 'COMPLETED', completedEpisodes: 100, outputModelId: 'out', summary: { meanReward: 1, successRate: 0.5, firstQuarterSuccessRate: 0.2, lastQuarterSuccessRate: 0.6, meanSteps: 9 } }));
    expect(completed).toMatchObject({ statusText: TRAINING_STATUS_TEXTS.COMPLETED, problem: false, note: TRAINER_TEXTS.TRAINING.NO_GUARANTEE, noteText: TRAINER_TEXTS.TRAINING.NO_GUARANTEE_NOTE });
    expect(completed.rows).toHaveLength(4);

    // Failed and cancelled jobs: refund text when the price came back.
    const failed = buildOutcomeView(aTrainingJob({ status: 'FAILED', cost: 30, errorCode: 'INTERNAL' }));
    expect(failed).toMatchObject({ problem: true, statusText: TRAINER_TEXTS.TRAINING.FAILED(30), rows: [], note: null });
    expect(buildOutcomeView(aTrainingJob({ status: 'CANCELLED', cost: 30, errorCode: 'STAGE_CLOSED' })).statusText).toBe(TRAINER_TEXTS.TRAINING.CANCELLED(30));
    expect(buildOutcomeView(aTrainingJob({ status: 'CANCELLED', cost: 30, errorCode: 'SESSION_FINISHED' })).statusText).toBe(TRAINER_TEXTS.TRAINING.CANCELLED_NO_REFUND);
    expect(buildOutcomeView(aTrainingJob({ status: 'RUNNING' }))).toMatchObject({ problem: false, rows: [], note: null });

    expect(diffSummaryText(aDiff({ changedCount: 0 }))).toBe(TRAINER_TEXTS.TRAINING.NOTHING_CHANGED);
    expect(diffSummaryText(aDiff({ comparable: false, changedCount: 0 }))).toBe(TRAINER_TEXTS.TRAINING.NOT_COMPARABLE);
    expect(diffSummaryText(aDiff({ changedCount: 4 }))).toBe(TRAINER_TEXTS.TRAINING.CHANGED(4));
  });

  // Red when a finished status counts as unfinished, so a finished job would stay in the live state.
  it('T117 isUnfinishedStatus: QUEUED, RUNNING, PAUSED true; COMPLETED, FAILED, CANCELLED false', () => {
    expect((['QUEUED', 'RUNNING', 'PAUSED'] as const).map(isUnfinishedStatus)).toEqual([true, true, true]);
    expect((['COMPLETED', 'FAILED', 'CANCELLED'] as const).map(isUnfinishedStatus)).toEqual([false, false, false]);
  });

  // Red when the window is divided by the fixed 10 instead of its length, episodes are not sorted, or the last window is dropped.
  it('T133 curveFromEpisodes: 25 unsorted episodes give 3 points (to 10, 20, 25) with mean reward and share of successes of each window; no episodes give []', () => {
    const episodes = Array.from({ length: 25 }, (_v, i) => ({ episodeNo: i + 1, totalReward: i < 10 ? 1 : i < 20 ? 3 : 5, steps: 9, success: i % 2 === 0 && i >= 10 }));

    const points = curveFromEpisodes([...episodes].reverse());

    expect(points).toEqual([
      { toEpisode: 10, meanReward: 1, successRate: 0 },
      { toEpisode: 20, meanReward: 3, successRate: 0.5 },
      { toEpisode: 25, meanReward: 5, successRate: 3 / 5 },
    ]);
    expect(curveFromEpisodes([])).toEqual([]);
  });

  // Red when a COMPLETED job that stopped before its episodes is told as a plain completion.
  it('T146 buildOutcomeView: COMPLETED with completedEpisodes < requestedEpisodes gives STOPPED_EARLY(done, total)', () => {
    const early = buildOutcomeView(aTrainingJob({ status: 'COMPLETED', completedEpisodes: 60, requestedEpisodes: 100, outputModelId: 'out' }));
    const full = buildOutcomeView(aTrainingJob({ status: 'COMPLETED', completedEpisodes: 100, requestedEpisodes: 100, outputModelId: 'out' }));

    expect(early.statusText).toBe(TRAINER_TEXTS.TRAINING.STOPPED_EARLY(60, 100));
    expect(early.rows).toHaveLength(4);
    expect(full.statusText).toBe(TRAINING_STATUS_TEXTS.COMPLETED);
  });
});
