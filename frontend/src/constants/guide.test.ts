import { describe, expect, it } from 'vitest';

import { GUIDE_ACTION_KEYS, GUIDE_SENSOR_DEMO, GUIDE_SENSOR_KEYS, GUIDE_TRAINING_DEMO } from './guide';

describe('guide constants', () => {
  // Red when a weight is deleted: the sensors widget would show `NaN` for that pair.
  it('D26 the demo data is whole: 3 sensor and 3 action keys, 5 success values in 0..100 with exactly one drop, a weight for every pair', () => {
    expect(GUIDE_SENSOR_KEYS).toEqual(['wall_ahead', 'goal_left', 'goal_right']);
    expect(GUIDE_ACTION_KEYS).toEqual(['forward', 'left', 'right']);
    for (const action of GUIDE_ACTION_KEYS) {
      expect(typeof GUIDE_SENSOR_DEMO[action].bias, action).toBe('number');
      for (const sensor of GUIDE_SENSOR_KEYS) expect(Number.isFinite(GUIDE_SENSOR_DEMO[action].weights[sensor]), `${action} ${sensor}`).toBe(true);
    }

    const shares: readonly number[] = GUIDE_TRAINING_DEMO.successPercent;
    expect(shares).toHaveLength(5);
    for (const share of shares) expect(share >= 0 && share <= 100).toBe(true);
    const drops = shares.filter((share, i) => i > 0 && share < (shares[i - 1] ?? 0));
    expect(drops).toHaveLength(1);
  });
});
