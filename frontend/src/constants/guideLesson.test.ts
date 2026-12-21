import { describe, expect, it } from 'vitest';

import { LESSON_GUIDE_SECONDS, LESSON_GUIDE_SLIDES } from './guideLesson';
import { GUIDE_LESSON_TEXTS } from './guideLessonTexts';

/** The ids of the contract, in order. */
const IDS = ['hello', 'join', 'loop', 'sensors', 'network', 'weights', 'architect', 'run', 'score', 'training', 'trainer', 'rating', 'go'] as const;

describe('LESSON_GUIDE_SLIDES', () => {
  // Red when one slide gets `seconds: 120` (the sum is no longer 900), a slide is dropped or two ids swap.
  it('L01 13 unique slides in the order of the contract, their accents, visuals and budgets, seconds summing to LESSON_GUIDE_SECONDS, each text taken from the dictionary', () => {
    expect(LESSON_GUIDE_SLIDES.map((slide) => slide.id)).toEqual(IDS);
    expect(new Set(LESSON_GUIDE_SLIDES.map((slide) => slide.id)).size).toBe(LESSON_GUIDE_SLIDES.length);
    expect(LESSON_GUIDE_SLIDES.reduce((sum, slide) => sum + slide.seconds, 0)).toBe(LESSON_GUIDE_SECONDS);
    for (const slide of LESSON_GUIDE_SLIDES) expect(slide.text, slide.id).toBe(GUIDE_LESSON_TEXTS.SLIDES[slide.id as (typeof IDS)[number]]);

    // Red as well when `showWeights: true` is dropped from `weights`, or a visual, an accent or a budget changes.
    expect(LESSON_GUIDE_SLIDES.map((slide) => [slide.id, slide.accent, slide.visual])).toEqual([
      ['hello', 'sun', { kind: 'art', art: 'robot' }],
      ['join', 'sky', { kind: 'art', art: 'join' }],
      ['loop', 'mint', { kind: 'art', art: 'loop' }],
      ['sensors', 'sky', { kind: 'sensors', showWeights: false }],
      ['network', 'violet', { kind: 'art', art: 'layers' }],
      ['weights', 'coral', { kind: 'sensors', showWeights: true }],
      ['architect', 'mint', { kind: 'art', art: 'architectures' }],
      ['run', 'sun', { kind: 'art', art: 'map' }],
      ['score', 'coral', { kind: 'score' }],
      ['training', 'violet', { kind: 'training' }],
      ['trainer', 'sky', { kind: 'art', art: 'strategies' }],
      ['rating', 'mint', { kind: 'art', art: 'podium' }],
      ['go', 'sun', { kind: 'art', art: 'attempts' }],
    ]);
    expect(LESSON_GUIDE_SLIDES.filter((slide) => slide.visual.kind === 'sensors')).toHaveLength(2);
    expect(LESSON_GUIDE_SLIDES.map((slide) => slide.seconds)).toEqual([60, 60, 60, 90, 60, 90, 90, 60, 90, 90, 90, 30, 30]);
  });
});
