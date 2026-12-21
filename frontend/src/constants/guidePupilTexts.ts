import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/guidePupilTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/guidePupilTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Texts of the pupil's guide «Як проходити гру» in the interface language (feature 22). */
export const GUIDE_PUPIL_TEXTS: TextShape<typeof uk.GUIDE_PUPIL_TEXTS> = D.GUIDE_PUPIL_TEXTS;
