import { renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { GUIDE_TEXTS } from '@/constants/guideTexts';
import type { GuideSlide, GuideSlides } from '@/types/guide';

import { useGuideDeck } from './useGuideDeck';

function slide(id: string): GuideSlide {
  return { id, accent: 'sun', visual: { kind: 'art', art: 'robot' }, seconds: 30, text: { TITLE: `title ${id}`, LEAD: `lead ${id}` } };
}
const SLIDES: GuideSlides = [slide('a'), slide('b'), slide('c'), slide('d'), slide('e'), slide('f')];

describe('useGuideDeck', () => {
  // Red when `hasNext` is always true: the last slide would offer a step that goes nowhere.
  it('D11 number, count, position 2 / 6, no previous on the first, no next on the last, onNext calls onIndexChange(index + 1), an index past the end shows the last slide', () => {
    const onIndexChange = vi.fn();
    const second = renderHook(() => useGuideDeck({ slides: SLIDES, index: 1, onIndexChange })).result.current;

    expect(second).toMatchObject({ number: 2, count: 6, positionText: '2 / 6', positionLabel: GUIDE_TEXTS.DECK.POSITION(2, 6), hasPrev: true, hasNext: true });
    expect(second.slide.id).toBe('b');
    second.onNext();
    expect(onIndexChange).toHaveBeenLastCalledWith(2);
    second.onPrev();
    expect(onIndexChange).toHaveBeenLastCalledWith(0);

    const first = renderHook(() => useGuideDeck({ slides: SLIDES, index: 0, onIndexChange })).result.current;
    expect(first.hasPrev).toBe(false);
    onIndexChange.mockClear();
    first.onPrev();
    expect(onIndexChange).not.toHaveBeenCalled();
    const last = renderHook(() => useGuideDeck({ slides: SLIDES, index: 5, onIndexChange })).result.current;
    expect(last.hasNext).toBe(false);
    onIndexChange.mockClear();
    last.onNext();
    expect(onIndexChange).not.toHaveBeenCalled();

    const past = renderHook(() => useGuideDeck({ slides: SLIDES, index: 99, onIndexChange })).result.current;
    expect(past.slide.id).toBe('f');
    expect(past.number).toBe(6);
    expect(renderHook(() => useGuideDeck({ slides: SLIDES, index: Number.NaN, onIndexChange })).result.current.slide.id).toBe('a');
  });
});
