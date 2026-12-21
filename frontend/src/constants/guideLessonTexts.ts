import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/guideLessonTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/guideLessonTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Texts of the class deck `/guide/lesson` in the interface language (feature 23); no lecturer's notes here. */
export const GUIDE_LESSON_TEXTS: TextShape<typeof uk.GUIDE_LESSON_TEXTS> = D.GUIDE_LESSON_TEXTS;
