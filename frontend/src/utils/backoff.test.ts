import { describe, expect, it } from 'vitest';

import { backoffDelay } from './backoff';

describe('backoffDelay', () => {
  // Red when the 15 s cap is removed (the fifth failure would wait 16 s and the tenth 512 s).
  it('T15 gives 1000, 2000, 4000, 8000, then 15000 for every later try', () => {
    expect([0, 1, 2, 3].map(backoffDelay)).toEqual([1000, 2000, 4000, 8000]);
    expect([4, 5, 10, 40].map(backoffDelay)).toEqual([15000, 15000, 15000, 15000]);
    expect(backoffDelay(-3)).toBe(1000);
  });
});
