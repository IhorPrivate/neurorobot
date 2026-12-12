import { describe, expect, it } from 'vitest';

import { aState, aStep } from '@/test/uiKitBuilders';

import { clampIndex, nextIndex, stateAt } from './replay';

describe('replay', () => {
  // Red when `stateAt` reads `steps[index]`, which is the state after step index+1.
  it('T20 clampIndex, nextIndex at 0 and at total; stateAt(initial, steps, 0) is initial and k is step k state', () => {
    const initial = aState({ x: 0 }, 0);
    const steps = [1, 2, 3].map((n) => aStep({ stepNo: n, state: aState({ x: n }, n) }));

    expect(clampIndex(-3, 3)).toBe(0);
    expect(clampIndex(99, 3)).toBe(3);
    expect(clampIndex(Number.NaN, 3)).toBe(0);
    expect(clampIndex(1.9, 3)).toBe(1);
    expect(nextIndex(0, 3)).toBe(1);
    expect(nextIndex(3, 3)).toBe(3);
    expect(stateAt(initial, steps, 0)).toBe(initial);
    expect(stateAt(initial, steps, 2)).toBe(steps[1]?.state);
    expect(stateAt(initial, steps, 99)).toBe(steps[2]?.state);
  });

  // Red when a missing step makes `stateAt` return undefined instead of the initial state.
  it('T20b stateAt falls back to the initial state for a step that is missing from the list', () => {
    const initial = aState({}, 0);

    expect(stateAt(initial, new Array<ReturnType<typeof aStep>>(3), 2)).toBe(initial);
  });
});
