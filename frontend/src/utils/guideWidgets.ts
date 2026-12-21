import { GUIDE_ACTION_KEYS, GUIDE_SCORE_DEMO, GUIDE_SENSOR_DEMO, GUIDE_SENSOR_KEYS } from '@/constants/guide';
import type { GuideActionKey, GuideSensorKey } from '@/types/guide';

/** Rounds to two decimals, so that sums like −0.9 compare exactly. */
function round2(value: number): number {
  return Math.round(value * 100) / 100;
}

/**
 * Score of every action of the sensors demo: its bias plus the weights of the sensors that are on, rounded to 0.01.
 *
 * @param on - which sensors are on
 */
export function sensorScores(on: Readonly<Record<GuideSensorKey, boolean>>): Record<GuideActionKey, number> {
  const score = (action: GuideActionKey): number => {
    const { bias, weights } = GUIDE_SENSOR_DEMO[action];
    return round2(GUIDE_SENSOR_KEYS.reduce((sum, sensor) => (on[sensor] ? sum + weights[sensor] : sum), bias));
  };
  return { forward: score('forward'), left: score('left'), right: score('right') };
}

/**
 * The action with the highest score; a tie goes to the first in the order forward, left, right.
 *
 * @param scores - score of every action
 */
export function chosenAction(scores: Readonly<Record<GuideActionKey, number>>): GuideActionKey {
  return GUIDE_ACTION_KEYS.reduce((best, action) => (scores[action] > scores[best] ? action : best), 'forward');
}

/**
 * Score of a demo run: quality max(0, 100 − 12·collisions), speed min(100, 100·9 / steps), total their mean.
 *
 * @param collisions - collisions of the run
 * @param steps - steps of the run
 */
export function demoScore(collisions: number, steps: number): { quality: number; speed: number; total: number } {
  const quality = Math.max(0, 100 - GUIDE_SCORE_DEMO.collisionPenalty * collisions);
  const speed = steps <= 0 ? 100 : Math.min(100, (100 * GUIDE_SCORE_DEMO.minSteps) / steps);
  return { quality, speed, total: (quality + speed) / 2 };
}
