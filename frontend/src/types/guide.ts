/** Types of the guide deck «Як проходити гру» (feature 21): slides are data, one renderer draws them. */

/** Accent colour of one slide; the whole slide is filled with it. */
export type GuideAccent = 'sun' | 'mint' | 'sky' | 'coral' | 'violet';

/** Id of one inline SVG illustration of `GuideArt`. */
export type GuideArtId = 'robot' | 'join' | 'loop' | 'layers' | 'architectures' | 'map' | 'strategies' | 'podium' | 'attempts';

/** A sensor of the sensors widget. */
export type GuideSensorKey = 'wall_ahead' | 'goal_left' | 'goal_right';

/** An action of the sensors widget. */
export type GuideActionKey = 'forward' | 'left' | 'right';

/** What a slide shows beside its text: an illustration or one of the three widgets. */
export type GuideVisual =
  | { kind: 'art'; art: GuideArtId }
  | { kind: 'sensors'; showWeights: boolean }
  | { kind: 'training' }
  | { kind: 'score' };

/** Texts of one slide, taken from a dictionary. */
export interface GuideSlideText {
  TITLE: string;
  LEAD: string;
  POINTS?: readonly string[];
  HINT?: string;
}

/** One slide: id for the DOM and the keys, accent, visual, planned seconds and texts. */
export interface GuideSlide {
  id: string;
  accent: GuideAccent;
  visual: GuideVisual;
  seconds: number;
  text: GuideSlideText;
}

/** A non-empty list of slides. */
export type GuideSlides = readonly [GuideSlide, ...GuideSlide[]];

/** Layout of the deck: a pupil's phone or the class (projector) view. */
export type GuideVariant = 'phone' | 'class';
