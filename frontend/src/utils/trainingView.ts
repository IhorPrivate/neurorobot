import { STRATEGY_NAMES, TRAINER_TEXTS, TRAINING_STATUS_TEXTS } from '@/constants/trainerTexts';
import type {
  ModelDiffResponse,
  ShopItemDto,
  StrategyViewDto,
  TrainingEpisodeDto,
  TrainingJobDto,
  TrainingStrategy,
  TrainingSummaryDto,
} from '@/types';
import { itemBlockReason } from '@/utils/shopView';
import { formatPlain } from '@/utils/numberFormat';
import { formatPercent } from '@/utils/scoreFormat';

/** One training pack as the panel draws it. */
export interface PackView {
  key: string;
  title: string;
  description: string;
  episodesText: string;
  priceText: string;
  selected: boolean;
  /** Why the pack cannot be chosen; null when it can. */
  disabledReason: string | null;
}

/** One strategy as the picker draws it. */
export interface StrategyOptionView {
  strategy: TrainingStrategy;
  /** The specification's name. */
  title: string;
  /** What changes in training, from the world. */
  description: string;
  selected: boolean;
  disabledReason: string | null;
}

/** Progress of a running job. */
export interface ProgressView {
  statusText: string;
  episodesText: string;
  /** 0..100 for the bar. */
  percent: number;
  percentText: string;
  paused: boolean;
}

/** One line of the honest summary. */
export interface SummaryRowView {
  label: string;
  value: string;
}

/** Outcome of a finished job. */
export interface OutcomeView {
  statusText: string;
  /** True for FAILED and CANCELLED. */
  problem: boolean;
  rows: SummaryRowView[];
  /** Always set for a completed job: no promise of improvement. */
  note: string | null;
  noteText: string | null;
}

/**
 * Packs with their selection and reason.
 *
 * @param packs - training packs of the stage
 * @param balance - points the participant has
 * @param selectedKey - the chosen pack, or null
 */
export function buildPackViews(packs: readonly ShopItemDto[], balance: number, selectedKey: string | null): PackView[] {
  return packs.map((pack) => ({
    key: pack.key,
    title: pack.title,
    description: pack.description,
    episodesText: pack.episodes === null ? '' : TRAINER_TEXTS.TRAINING.EPISODES_IN_PACK(pack.episodes),
    priceText: TRAINER_TEXTS.COMMON.POINTS(pack.price),
    selected: pack.key === selectedKey,
    disabledReason: itemBlockReason(pack, balance, null),
  }));
}

/**
 * Strategies with their selection; only the level's allowed ones are enabled.
 *
 * @param strategies - the world's three strategies
 * @param allowed - strategies of the current level
 * @param selected - the chosen strategy, or null
 */
export function buildStrategyViews(
  strategies: readonly StrategyViewDto[],
  allowed: readonly TrainingStrategy[],
  selected: TrainingStrategy | null,
): StrategyOptionView[] {
  return strategies.map((s) => ({
    strategy: s.strategy,
    title: STRATEGY_NAMES[s.strategy],
    description: s.description,
    selected: s.strategy === selected,
    disabledReason: allowed.includes(s.strategy) ? null : TRAINER_TEXTS.TRAINING.STRATEGY_LOCKED,
  }));
}

/**
 * The first pack the participant can take, to preselect.
 *
 * @param packs - pack views
 */
export function firstFreePack(packs: readonly PackView[]): string | null {
  return packs.find((p) => p.disabledReason === null)?.key ?? packs[0]?.key ?? null;
}

/**
 * The first allowed strategy, to preselect.
 *
 * @param options - strategy views
 */
export function firstAllowedStrategy(options: readonly StrategyOptionView[]): TrainingStrategy | null {
  return options.find((o) => o.disabledReason === null)?.strategy ?? null;
}

/**
 * Share of requested episodes done.
 *
 * @param done - completed episodes
 * @param total - requested episodes
 * @returns an integer 0..100
 */
export function progressPercent(done: number, total: number): number {
  if (total <= 0) return 0;
  return Math.min(100, Math.max(0, Math.round((done / total) * 100)));
}

/**
 * Progress texts of an unfinished job.
 *
 * @param status - job status
 * @param done - completed episodes
 * @param total - requested episodes
 */
export function buildProgressView(status: TrainingJobDto['status'], done: number, total: number): ProgressView {
  const percent = progressPercent(done, total);
  return {
    statusText: TRAINING_STATUS_TEXTS[status],
    episodesText: TRAINER_TEXTS.TRAINING.EPISODES(done, total),
    percent,
    percentText: TRAINER_TEXTS.TRAINING.PERCENT(percent),
    paused: status === 'PAUSED',
  };
}

function rate(value: number | null): string {
  return value === null ? TRAINER_TEXTS.SUMMARY.NO_DATA : formatPercent(value);
}

/**
 * Rows of the honest summary: success of the first and the last quarter, no verdict.
 *
 * @param summary - aggregate of the job
 */
export function buildSummaryRows(summary: TrainingSummaryDto): SummaryRowView[] {
  const steps = summary.meanSteps === null ? TRAINER_TEXTS.SUMMARY.NO_DATA : formatPlain(summary.meanSteps, 1);
  return [
    { label: TRAINER_TEXTS.SUMMARY.FIRST_QUARTER, value: rate(summary.firstQuarterSuccessRate) },
    { label: TRAINER_TEXTS.SUMMARY.LAST_QUARTER, value: rate(summary.lastQuarterSuccessRate) },
    { label: TRAINER_TEXTS.SUMMARY.SUCCESS, value: rate(summary.successRate) },
    { label: TRAINER_TEXTS.SUMMARY.MEAN_STEPS, value: steps },
  ];
}

/**
 * Text and rows for a finished job. A failed job and one stopped at a stage change
 * got the price back; a job of a finished session did not.
 *
 * @param job - the last finished job
 */
export function buildOutcomeView(job: TrainingJobDto): OutcomeView {
  const refunded = job.status === 'FAILED' || (job.status === 'CANCELLED' && job.errorCode === 'STAGE_CLOSED');
  let statusText: string = TRAINING_STATUS_TEXTS[job.status];
  if (job.status === 'COMPLETED' && job.completedEpisodes < job.requestedEpisodes) {
    // Time limit or the stage closed (note of 11): not a plain completion (R1-19).
    statusText = TRAINER_TEXTS.TRAINING.STOPPED_EARLY(job.completedEpisodes, job.requestedEpisodes);
  } else if (job.status === 'FAILED') {
    statusText = refunded ? TRAINER_TEXTS.TRAINING.FAILED(job.cost) : TRAINER_TEXTS.TRAINING.FAILED_NO_REFUND;
  } else if (job.status === 'CANCELLED') {
    statusText = refunded ? TRAINER_TEXTS.TRAINING.CANCELLED(job.cost) : TRAINER_TEXTS.TRAINING.CANCELLED_NO_REFUND;
  }
  const completed = job.status === 'COMPLETED';
  return {
    statusText,
    problem: job.status === 'FAILED' || job.status === 'CANCELLED',
    rows: completed ? buildSummaryRows(job.summary) : [],
    note: completed ? TRAINER_TEXTS.TRAINING.NO_GUARANTEE : null,
    noteText: completed ? TRAINER_TEXTS.TRAINING.NO_GUARANTEE_NOTE : null,
  };
}

/**
 * Line under a before/after diff.
 *
 * @param diff - the difference between two versions
 */
export function diffSummaryText(diff: ModelDiffResponse): string {
  // `comparable: false` carries no weights and `changedCount` 0: that is not "nothing changed" (R1-05).
  if (!diff.comparable) return TRAINER_TEXTS.TRAINING.NOT_COMPARABLE;
  return diff.changedCount === 0 ? TRAINER_TEXTS.TRAINING.NOTHING_CHANGED : TRAINER_TEXTS.TRAINING.CHANGED(diff.changedCount);
}

/** Episodes per point of the curve read from `getTrainingJob` (the checkpoint interval of feature 11). */
export const CURVE_WINDOW = 10;

/** One point of the reward chart. */
export interface CurvePoint {
  toEpisode: number;
  meanReward: number;
  successRate: number;
}

/**
 * The reward chart of a job from its stored episodes: one point per `CURVE_WINDOW` episodes
 * (mean reward and share of successes of the window), in episode order.
 *
 * @param episodes - `TrainingJobDto.episodes` of `getTrainingJob`
 */
export function curveFromEpisodes(episodes: readonly TrainingEpisodeDto[]): CurvePoint[] {
  const sorted = [...episodes].sort((a, b) => a.episodeNo - b.episodeNo);
  const points: CurvePoint[] = [];
  for (let i = 0; i < sorted.length; i += CURVE_WINDOW) {
    const window = sorted.slice(i, i + CURVE_WINDOW);
    const reward = window.reduce((sum, e) => sum + e.totalReward, 0);
    const successes = window.filter((e) => e.success).length;
    points.push({
      toEpisode: window.at(-1)?.episodeNo ?? 0,
      meanReward: reward / window.length,
      successRate: successes / window.length,
    });
  }
  return points;
}

/**
 * Whether a job status means the job still runs (the finished job stays in the live state until the next one).
 *
 * @param status - job status
 */
export function isUnfinishedStatus(status: TrainingJobDto['status']): boolean {
  return status === 'QUEUED' || status === 'RUNNING' || status === 'PAUSED';
}
