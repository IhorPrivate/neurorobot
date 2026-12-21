import type { GuideSlides } from '@/types/guide';

import { GUIDE_PUPIL_TEXTS } from './guidePupilTexts';

const S = GUIDE_PUPIL_TEXTS.SLIDES;

/** Planned length of the pupil's guide, in seconds: three minutes. */
export const PUPIL_GUIDE_SECONDS_MAX = 180;

/** The six slides of the pupil's guide, in order; 180 seconds in all. */
export const PUPIL_GUIDE_SLIDES: GuideSlides = [
  { id: 'goal', accent: 'sun', visual: { kind: 'art', art: 'map' }, seconds: 25, text: S.goal },
  { id: 'sensors', accent: 'sky', visual: { kind: 'sensors', showWeights: false }, seconds: 35, text: S.sensors },
  { id: 'architect', accent: 'mint', visual: { kind: 'art', art: 'architectures' }, seconds: 30, text: S.architect },
  { id: 'trainer', accent: 'violet', visual: { kind: 'training' }, seconds: 35, text: S.trainer },
  { id: 'score', accent: 'coral', visual: { kind: 'score' }, seconds: 35, text: S.score },
  { id: 'start', accent: 'sun', visual: { kind: 'art', art: 'attempts' }, seconds: 20, text: S.start },
];
