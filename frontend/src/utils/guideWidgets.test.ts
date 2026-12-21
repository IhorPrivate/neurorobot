import { describe, expect, it } from 'vitest';

import { GUIDE_ACTION_KEYS, GUIDE_SENSOR_DEMO, GUIDE_SENSOR_KEYS } from '@/constants/guide';
import type { GuideActionKey, GuideSensorKey } from '@/types/guide';

import { chosenAction, demoScore, sensorScores } from './guideWidgets';

const NONE: Record<GuideSensorKey, boolean> = { wall_ahead: false, goal_left: false, goal_right: false };

/** The table of the plan (section 4, bias 0 for every action): sensors on -> scores of forward, left, right -> the chosen action. */
const TABLE: ReadonlyArray<readonly [string, Partial<Record<GuideSensorKey, boolean>>, readonly [number, number, number], GuideActionKey]> = [
  ['nothing', {}, [0, 0, 0], 'forward'],
  ['wall', { wall_ahead: true }, [-1.0, 0.4, 0.3], 'left'],
  ['goal left', { goal_left: true }, [-0.2, 0.9, -0.4], 'left'],
  ['goal right', { goal_right: true }, [-0.2, -0.3, 0.9], 'right'],
  ['wall and goal left', { wall_ahead: true, goal_left: true }, [-1.2, 1.3, -0.1], 'left'],
  ['wall and goal right', { wall_ahead: true, goal_right: true }, [-1.2, 0.1, 1.2], 'right'],
  ['goal left and right', { goal_left: true, goal_right: true }, [-0.4, 0.6, 0.5], 'left'],
  ['all three', { wall_ahead: true, goal_left: true, goal_right: true }, [-1.4, 1.0, 0.8], 'left'],
];

describe('guideWidgets', () => {
  // Red when the sign of the wall weight of `forward` flips: the robot would drive into a wall.
  it.each(TABLE)('D05 sensorScores and chosenAction, %s', (_name, state, [forward, left, right], action) => {
    const scores = sensorScores({ ...NONE, ...state });

    const on = { ...NONE, ...state };
    expect(scores.forward).toBeCloseTo(forward, 9);
    expect(scores.left).toBeCloseTo(left, 9);
    expect(scores.right).toBeCloseTo(right, 9);
    // The same scores computed from the demo constants (bias + the weights of the sensors that are on).
    for (const key of GUIDE_ACTION_KEYS) {
      const demo = GUIDE_SENSOR_DEMO[key];
      const expected = GUIDE_SENSOR_KEYS.reduce((sum, sensor) => sum + (on[sensor] ? demo.weights[sensor] : 0), demo.bias);
      expect(scores[key], key).toBeCloseTo(expected, 9);
    }
    expect(chosenAction(scores)).toBe(action);
  });

  // Red when `total = quality`: the widget would not show the game's mean of quality and speed.
  it('D06 demoScore: (0, 9) 100/100/100; (1, 9) 88/100/94; (0, 12) 100/75/87.5; (4, 18) 52/50/51; (9, 9) quality 0', () => {
    expect(demoScore(0, 9)).toEqual({ quality: 100, speed: 100, total: 100 });
    expect(demoScore(1, 9)).toEqual({ quality: 88, speed: 100, total: 94 });
    expect(demoScore(0, 12)).toEqual({ quality: 100, speed: 75, total: 87.5 });
    expect(demoScore(4, 18)).toEqual({ quality: 52, speed: 50, total: 51 });
    expect(demoScore(9, 9).quality).toBe(0);
    expect(demoScore(0, 0).speed).toBe(100);
  });
});
