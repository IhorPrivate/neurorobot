import { describe, expect, it } from 'vitest';

import { clampedItem, guideExitPath, keyStep, slideIndexOfHash, swipeStep } from './guideDeck';

describe('guideDeck', () => {
  // Red when the index is not shifted by one (`n` instead of `n - 1`): a deep link `#3` would open the fourth slide.
  it('D01 slideIndexOfHash: #3 of 6 is 2; empty, #, #abc, #2.5, #0, #-1 are 0; #99 is 5', () => {
    expect(slideIndexOfHash('#3', 6)).toBe(2);
    for (const hash of ['', '#', '#abc', '#2.5', '#0', '#-1']) expect(slideIndexOfHash(hash, 6), hash).toBe(0);
    expect(slideIndexOfHash('#99', 6)).toBe(5);
  });

  // Red when the `2 * |dy|` check is dropped: a mostly vertical scroll would turn the slide.
  it('D02 swipeStep: (-60, 5) is 1; (60, 5) is -1; (-47, 0) is 0; (-60, 40) is 0', () => {
    expect(swipeStep(-60, 5)).toBe(1);
    expect(swipeStep(60, 5)).toBe(-1);
    expect(swipeStep(-47, 0)).toBe(0);
    expect(swipeStep(-60, 40)).toBe(0);
  });

  // Red when `PageDown` is removed: a presentation clicker would not turn the slide.
  it('D03 keyStep: ArrowRight, PageDown, Space are 1; ArrowLeft, PageUp are -1; Home, End; a is null', () => {
    expect(['ArrowRight', 'PageDown', ' '].map(keyStep)).toEqual([1, 1, 1]);
    expect(['ArrowLeft', 'PageUp'].map(keyStep)).toEqual([-1, -1]);
    expect(keyStep('Home')).toBe('first');
    expect(keyStep('End')).toBe('last');
    expect(keyStep('a')).toBeNull();
  });

  // Red when `state.from` is returned unchecked: the exit link could lead out of the application.
  it('D04 guideExitPath: /player/join?code=ABC234 and /admin pass; an outside address, //x, 5, null and no from give the fallback', () => {
    const fallback = '/fallback';

    expect(guideExitPath({ from: '/player/join?code=ABC234' }, fallback)).toBe('/player/join?code=ABC234');
    expect(guideExitPath({ from: '/admin' }, fallback)).toBe('/admin');
    expect(guideExitPath({ from: 'https://x.example' }, fallback)).toBe(fallback);
    expect(guideExitPath({ from: '//x' }, fallback)).toBe(fallback);
    expect(guideExitPath({ from: 5 }, fallback)).toBe(fallback);
    expect(guideExitPath(null, fallback)).toBe(fallback);
    expect(guideExitPath({}, fallback)).toBe(fallback);
  });

  // Red when the clamp is removed: an index past the end or below 0 would pick no slide.
  it('D38 clampedItem: below range gives the first, in range the item, above range the last, a non-integer the first', () => {
    const list = ['a', 'b', 'c'] as const;

    expect(clampedItem(list, -3)).toEqual({ index: 0, item: 'a' });
    expect(clampedItem(list, 1)).toEqual({ index: 1, item: 'b' });
    expect(clampedItem(list, 99)).toEqual({ index: 2, item: 'c' });
    expect(clampedItem(list, 1.5)).toEqual({ index: 0, item: 'a' });
    expect(clampedItem(list, Number.NaN)).toEqual({ index: 0, item: 'a' });
  });
});
