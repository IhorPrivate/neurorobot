import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { useScoreWidget } from './useScoreWidget';

describe('useScoreWidget', () => {
  // Red when the lower bound is removed: the steps would go below the 9 of a perfect run.
  it('D14 collisions 0..4 and steps 9..18 are bounded; canLess is false at the minimum, canMore at the maximum; bars 88,0 / 100,0 / 94,0 after one collision', () => {
    const { result } = renderHook(() => useScoreWidget());
    const [collisions, steps] = [0, 1] as const;
    const stepper = (i: 0 | 1) => {
      const found = result.current.steppers[i];
      if (found === undefined) throw new Error('no stepper');
      return found;
    };

    expect(result.current.bars.map((bar) => bar.valueText)).toEqual(['88,0', '100,0', '94,0']);
    expect(stepper(collisions).valueText).toBe('1');
    expect(stepper(steps).valueText).toBe('9');
    expect(stepper(steps).canLess).toBe(false);

    act(() => {
      stepper(steps).onLess();
    });
    expect(stepper(steps).valueText).toBe('9');
    for (let i = 0; i < 12; i += 1) {
      act(() => {
        stepper(steps).onMore();
      });
    }
    expect(stepper(steps).valueText).toBe('18');
    expect(stepper(steps).canMore).toBe(false);

    act(() => {
      stepper(collisions).onLess();
    });
    act(() => {
      stepper(collisions).onLess();
    });
    expect(stepper(collisions).valueText).toBe('0');
    expect(stepper(collisions).canLess).toBe(false);
    for (let i = 0; i < 6; i += 1) {
      act(() => {
        stepper(collisions).onMore();
      });
    }
    expect(stepper(collisions).valueText).toBe('4');
    expect(stepper(collisions).canMore).toBe(false);
  });
});
