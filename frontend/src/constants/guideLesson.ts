import type { GuideSlides } from '@/types/guide';

import { GUIDE_LESSON_TEXTS } from './guideLessonTexts';

const S = GUIDE_LESSON_TEXTS.SLIDES;

/** Planned length of the class deck, in seconds (15 minutes). */
export const LESSON_GUIDE_SECONDS = 900;

/** The 13 slides of the class deck «Як проходити гру», in order; `seconds` is the lecturer's budget of each. */
export const LESSON_GUIDE_SLIDES: GuideSlides = [
  { id: 'hello', accent: 'sun', visual: { kind: 'art', art: 'robot' }, seconds: 60, text: S.hello },
  { id: 'join', accent: 'sky', visual: { kind: 'art', art: 'join' }, seconds: 60, text: S.join },
  { id: 'loop', accent: 'mint', visual: { kind: 'art', art: 'loop' }, seconds: 60, text: S.loop },
  { id: 'sensors', accent: 'sky', visual: { kind: 'sensors', showWeights: false }, seconds: 90, text: S.sensors },
  { id: 'network', accent: 'violet', visual: { kind: 'art', art: 'layers' }, seconds: 60, text: S.network },
  { id: 'weights', accent: 'coral', visual: { kind: 'sensors', showWeights: true }, seconds: 90, text: S.weights },
  { id: 'architect', accent: 'mint', visual: { kind: 'art', art: 'architectures' }, seconds: 90, text: S.architect },
  { id: 'run', accent: 'sun', visual: { kind: 'art', art: 'map' }, seconds: 60, text: S.run },
  { id: 'score', accent: 'coral', visual: { kind: 'score' }, seconds: 90, text: S.score },
  { id: 'training', accent: 'violet', visual: { kind: 'training' }, seconds: 90, text: S.training },
  { id: 'trainer', accent: 'sky', visual: { kind: 'art', art: 'strategies' }, seconds: 90, text: S.trainer },
  { id: 'rating', accent: 'mint', visual: { kind: 'art', art: 'podium' }, seconds: 30, text: S.rating },
  { id: 'go', accent: 'sun', visual: { kind: 'art', art: 'attempts' }, seconds: 30, text: S.go },
];
