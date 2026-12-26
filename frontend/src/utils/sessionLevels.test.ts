import { describe, expect, it } from 'vitest';

import type { SessionStatus } from '@/types';

import { isSessionOver, levelsRun } from './sessionLevels';

describe('sessionLevels', () => {
  // red when: levelsRun returns `stage` for FINISHED
  it('F01 levelsRun answers the eight lines of the table of L', () => {
    const table: Array<[SessionStatus, number, number]> = [
      ['LOBBY', 0, 0],
      ['ACTIVE', 1, 1],
      ['ACTIVE', 5, 5],
      ['FINISHED', 2, 1],
      ['FINISHED', 3, 2],
      ['FINISHED', 6, 5],
      ['CANCELLED', 0, 0],
      ['CANCELLED', 3, 3],
    ];

    for (const [status, stage, expected] of table) expect(levelsRun(status, stage), `${status} ${String(stage)}`).toBe(expected);
  });

  // red when: CANCELLED is no longer over
  it('F02 isSessionOver is true for FINISHED and CANCELLED, false for LOBBY and ACTIVE', () => {
    expect(isSessionOver('FINISHED')).toBe(true);
    expect(isSessionOver('CANCELLED')).toBe(true);
    expect(isSessionOver('LOBBY')).toBe(false);
    expect(isSessionOver('ACTIVE')).toBe(false);
  });
});
