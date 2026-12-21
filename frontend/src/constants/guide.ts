import type { AvatarDto } from '@/types';
import type { GuideActionKey, GuideSensorKey } from '@/types/guide';

/** Sensors of the sensors widget, in the order they are shown. */
export const GUIDE_SENSOR_KEYS: readonly GuideSensorKey[] = ['wall_ahead', 'goal_left', 'goal_right'];

/** Actions of the sensors widget, in the order they are shown and tie-broken. */
export const GUIDE_ACTION_KEYS: readonly GuideActionKey[] = ['forward', 'left', 'right'];

/** Bias and sensor weights of one action of the sensors demo. */
export interface GuideActionDemo {
  bias: number;
  weights: Readonly<Record<GuideSensorKey, number>>;
}

/** The tiny network of the sensors widget: score of an action = bias (0 for all) + weights of the sensors that are on. */
export const GUIDE_SENSOR_DEMO: Readonly<Record<GuideActionKey, GuideActionDemo>> = {
  forward: { bias: 0, weights: { wall_ahead: -1.0, goal_left: -0.2, goal_right: -0.2 } },
  left: { bias: 0, weights: { wall_ahead: 0.4, goal_left: 0.9, goal_right: -0.3 } },
  right: { bias: 0, weights: { wall_ahead: 0.3, goal_left: -0.4, goal_right: 0.9 } },
};

/** Demo of the training widget: episodes per press and the success share after 0..4 packs (one honest dip). */
export const GUIDE_TRAINING_DEMO = {
  episodesPerPack: 30,
  successPercent: [10, 35, 30, 60, 85],
} as const;

/** Demo of the score widget: penalty per collision and the ranges of the two steppers. */
export const GUIDE_SCORE_DEMO = {
  collisionPenalty: 12,
  minSteps: 9,
  maxSteps: 18,
  maxCollisions: 4,
} as const;

/** Values the score widget starts with. */
export const GUIDE_SCORE_START = { collisions: 1, steps: 9 } as const;

/** Robot of the `robot` illustration. */
export const GUIDE_ROBOT_AVATAR: AvatarDto = { bodyColor: 'SKY', eyeStyle: 'ROUND', detail: 'ANTENNA' };

/** Shortest horizontal swipe, in CSS px, that turns a slide. */
export const GUIDE_SWIPE_MIN = 48;

/** Sample lesson code of the `join` illustration: six letters and digits, like the game's codes. */
export const GUIDE_JOIN_CODE_DEMO = 'ABCD23';

/** Scores of the three runs of the `attempts` illustration; the second is the best. */
export const GUIDE_ATTEMPTS_DEMO = [72.5, 88, 64] as const;
