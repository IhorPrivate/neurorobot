import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { GUIDE_TEXTS } from '@/constants/guideTexts';

import { useTrainingWidget } from './useTrainingWidget';

const { EPISODES, SUCCESS } = GUIDE_TEXTS.TRAINING;

describe('useTrainingWidget', () => {
  // Red when the cap of 4 packs is removed: a fifth press would run past the demo curve.
  it('D13 0 episodes 10 %; four presses give 30/35, 60/30, 90/60, 120/85; a fifth changes nothing and canTrain is false; reset returns to 0', () => {
    const { result } = renderHook(() => useTrainingWidget());
    expect(result.current.episodesText).toBe(EPISODES(0));
    expect(result.current.successText).toBe(SUCCESS(10));
    expect(result.current.canTrain).toBe(true);
    expect(result.current.canReset).toBe(false);

    for (const [episodes, success] of [[30, 35], [60, 30], [90, 60], [120, 85]] as const) {
      act(() => {
        result.current.onTrain();
      });
      expect(result.current.episodesText).toBe(EPISODES(episodes));
      expect(result.current.successText).toBe(SUCCESS(success));
    }
    expect(result.current.canTrain).toBe(false);

    act(() => {
      result.current.onTrain();
    });
    expect(result.current.episodesText).toBe(EPISODES(120));
    expect(result.current.successText).toBe(SUCCESS(85));

    act(() => {
      result.current.onReset();
    });
    expect(result.current.episodesText).toBe(EPISODES(0));
    expect(result.current.successText).toBe(SUCCESS(10));
    expect(result.current.canTrain).toBe(true);
  });
});
