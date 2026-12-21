import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { GUIDE_TEXTS } from '@/constants/guideTexts';

import { useSensorsWidget } from './useSensorsWidget';

const { ACTION, CHOSEN } = GUIDE_TEXTS.SENSORS;

describe('useSensorsWidget', () => {
  // Red when a toggle always sets `true`: a second press would not switch the sensor off.
  it('D12 nothing on chooses Вперед; wall on chooses Ліворуч; a second press switches off; scores carry a sign and a decimal comma', () => {
    const { result } = renderHook(() => useSensorsWidget());
    expect(result.current.resultText).toBe(CHOSEN(ACTION.forward));
    expect(result.current.sensors.map((sensor) => sensor.on)).toEqual([false, false, false]);
    expect(result.current.actions.map((action) => action.scoreText)).toEqual(['0,0', '0,0', '0,0']);

    act(() => {
      result.current.sensors[0]?.onToggle();
    });
    expect(result.current.sensors[0]?.on).toBe(true);
    expect(result.current.resultText).toBe(CHOSEN(ACTION.left));
    expect(result.current.actions.map((action) => action.scoreText)).toEqual(['−1,0', '+0,4', '+0,3']);

    act(() => {
      result.current.sensors[0]?.onToggle();
    });
    expect(result.current.sensors[0]?.on).toBe(false);
    expect(result.current.resultText).toBe(CHOSEN(ACTION.forward));
  });
});
