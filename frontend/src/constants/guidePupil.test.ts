import { describe, expect, it } from 'vitest';

import { PUPIL_GUIDE_SECONDS_MAX, PUPIL_GUIDE_SLIDES } from './guidePupil';
import { GUIDE_PUPIL_TEXTS } from './guidePupilTexts';

const IDS = ['goal', 'sensors', 'architect', 'trainer', 'score', 'start'] as const;

describe('PUPIL_GUIDE_SLIDES', () => {
  // Red when a seventh slide is added, an id, accent or visual changes, a text is not the one of its id, or `seconds` stops adding up to 180 (a longer guide).
  it('P01 six slides in the order of the contract, accents and visuals as agreed, 180 seconds in all, each text from the dictionary', () => {
    expect(PUPIL_GUIDE_SLIDES.map((slide) => slide.id)).toEqual(IDS);
    expect(new Set(PUPIL_GUIDE_SLIDES.map((slide) => slide.id)).size).toBe(IDS.length);
    expect(PUPIL_GUIDE_SLIDES.map((slide) => [slide.accent, slide.visual, slide.seconds])).toEqual([
      ['sun', { kind: 'art', art: 'map' }, 25],
      ['sky', { kind: 'sensors', showWeights: false }, 35],
      ['mint', { kind: 'art', art: 'architectures' }, 30],
      ['violet', { kind: 'training' }, 35],
      ['coral', { kind: 'score' }, 35],
      ['sun', { kind: 'art', art: 'attempts' }, 20],
    ]);
    // each widget exactly once
    for (const kind of ['sensors', 'training', 'score']) {
      expect(PUPIL_GUIDE_SLIDES.filter((slide) => slide.visual.kind === kind)).toHaveLength(1);
    }
    const total = PUPIL_GUIDE_SLIDES.reduce((sum, slide) => sum + slide.seconds, 0);
    expect(total).toBe(180);
    expect(total).toBeLessThanOrEqual(PUPIL_GUIDE_SECONDS_MAX);
    for (const slide of PUPIL_GUIDE_SLIDES) {
      expect(slide.text, slide.id).toBe(GUIDE_PUPIL_TEXTS.SLIDES[slide.id as (typeof IDS)[number]]);
    }
  });
});
