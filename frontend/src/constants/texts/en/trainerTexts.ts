import type { TrainingJobStatus, TrainingStrategy, WalletReason } from '@/types';

import { plural } from '../shape';

/** Names of the three training strategies, as the glossary calls them. */
export const STRATEGY_NAMES = {
  EXPLORER: 'Explorer',
  CAUTIOUS: 'Cautious',
  REWARD_SEEKER: 'Reward seeker',
} as const satisfies Record<TrainingStrategy, string>;

/** Why a wallet transaction happened, one text per `WalletReason`. */
export const WALLET_REASON_TEXTS = {
  START_BUDGET: 'Starting points',
  ATTEMPT_PARTICIPATION: 'Taking part in a scored run',
  FIRST_SUCCESS: 'First success',
  PERSONAL_BEST: 'Personal best',
  BONUS_COLLECTED: 'Bonus collected',
  TRAINING_PURCHASE: 'Training bought',
  UPGRADE_PURCHASE: 'Sensor bought',
  REFUND: 'Points returned',
} as const satisfies Record<WalletReason, string>;

/** Status line of a training job, one text per `TrainingJobStatus`. */
export const TRAINING_STATUS_TEXTS = {
  QUEUED: 'Training is waiting in the queue',
  RUNNING: 'Training is in progress',
  PAUSED: 'Training is paused',
  COMPLETED: 'Training is complete',
  FAILED: 'Training did not work out',
  CANCELLED: 'Training was stopped',
} as const satisfies Record<TrainingJobStatus, string>;

/** English texts of the trainer level (stage 2) and of the training panel (stages 1 and 2). */
export const TRAINER_TEXTS = {
  LAB: {
    HEADING: 'Set the weights by hand',
    HINT: 'Tap a connection or a neuron to change its weight or bias.',
    GRAPH_TITLE: 'Diagram of the robot’s neural network',
    SHEET_TITLE: 'Change a value',
    NO_MODEL: 'The model has not loaded yet',
    NOT_EDITABLE: 'You cannot change weights by hand at this stage',
    /** `Unsaved changes: {n}`. */
    DRAFT: (n: number): string => `Unsaved changes: ${String(n)}`,
    NO_DRAFT: 'No unsaved changes',
  },
  TRAINING: {
    HEADING: 'Training',
    PACKS: 'Training pack',
    STRATEGIES: 'Training strategy',
    START: 'Start training',
    NO_PACKS: 'No training packs are available right now',
    NO_PACK_CHOSEN: 'Choose a pack',
    NO_STRATEGY_CHOSEN: 'Choose a strategy',
    STRATEGY_LOCKED: 'not available at this stage',
    BUSY: 'Training is already in progress',
    NOT_ENOUGH: 'not enough points',
    /** `{n} episodes`. */
    EPISODES_IN_PACK: (n: number): string => `${String(n)} ${plural(n, { one: 'episode', few: 'episodes', many: 'episodes' }, 'en')}`,
    /** `Episodes {done} of {total}`. */
    EPISODES: (done: number, total: number): string => `Episodes ${String(done)} of ${String(total)}`,
    /** Progress bar label, `{n} %`. */
    PERCENT: (n: number): string => `${String(n)} %`,
    PAUSED: 'Training is paused',
    /** `Training did not work out — points returned: {n}`. */
    FAILED: (n: number): string => `Training did not work out — points returned: ${String(n)}`,
    FAILED_NO_REFUND: 'Training did not work out',
    /** Stopped because the stage closed. */
    CANCELLED: (n: number): string => `Training was stopped — points returned: ${String(n)}`,
    CANCELLED_NO_REFUND: 'Training was stopped',
    CHART_TITLE: 'Reward and successes during training',
    NO_GUARANTEE: 'The result is not guaranteed',
    NO_GUARANTEE_NOTE: 'The robot may have learned better or worse: test it in a scored run.',
    BEFORE_AFTER: 'What changed in the weights',
    /** `Values changed: {n}`. */
    CHANGED: (n: number): string => `Values changed: ${String(n)}`,
    NOTHING_CHANGED: 'The weights did not change',
    NOT_COMPARABLE: 'These versions cannot be compared by weights: they have a different number of inputs or neurons',
    /** A COMPLETED job with fewer episodes than bought: `Training stopped early: {done} of {total} episodes done`. */
    STOPPED_EARLY: (done: number, total: number): string =>
      `Training stopped early: ${String(done)} of ${String(total)} episodes done`,
    CHART_LOADING: 'Loading the training chart…',
    DIFF_GRAPH_TITLE: 'Robot diagram: what changed after training',
  },
  SUMMARY: {
    HEADING: 'Training summary',
    FIRST_QUARTER: 'Success rate in the first quarter of episodes',
    LAST_QUARTER: 'Success rate in the last quarter of episodes',
    SUCCESS: 'Success rate over the whole training',
    MEAN_STEPS: 'Average number of steps',
    NO_DATA: 'no data',
  },
  SHOP: {
    HEADING: 'Sensor shop',
    EMPTY: 'There are no sensors in the shop right now',
    BUY: 'Buy',
    BOUGHT: 'Bought',
    NOT_ENOUGH: 'not enough points',
    NOT_AVAILABLE: 'Not available right now',
    LOADING: 'Loading the shop…',
    BALANCE: 'Your balance',
  },
  VERSIONS: {
    HEADING: 'Model versions',
    EMPTY: 'No versions yet',
    LOADING: 'Loading versions…',
    CURRENT: 'Current',
    ROLLBACK: 'Go back to this version',
    COMPARE: 'Compare',
    HIDE_COMPARE: 'Hide comparison',
    FREE: 'Going back is free: earlier versions are kept.',
    COMPARE_TITLE: 'Before → after: this version and the current one',
    COMPARE_GRAPH_TITLE: 'Robot diagram: how the current version differs from the chosen one',
    LOADING_DIFF: 'Working out the difference…',
    DIFF_ERROR: 'The versions could not be compared',
    /** `Version {n}`. */
    REVISION: (n: number): string => `Version ${String(n)}`,
    /** `hidden layers: 3, 2`, or `no hidden layers`. */
    HIDDEN: (sizes: readonly number[]): string =>
      sizes.length === 0 ? 'no hidden layers' : `${sizes.length === 1 ? 'hidden layer' : 'hidden layers'}: ${sizes.join(', ')}`,
    /** `inputs: {n}`. */
    INPUTS: (n: number): string => `inputs: ${String(n)}`,
  },
  WALLET: {
    HEADING: 'Points history',
    EMPTY: 'No transactions yet',
    LOADING: 'Loading the history…',
    /** `Balance: {n}`. */
    BALANCE: (n: number): string => `Balance: ${String(n)}`,
    /** `after: {n}`. */
    AFTER: (n: number): string => `after: ${String(n)}`,
  },
  COMMON: {
    /** `{n} point` / `{n} points`. */
    POINTS: (n: number): string => `${String(n)} ${plural(n, { one: 'point', few: 'points', many: 'points' }, 'en')}`,
  },
} as const;
