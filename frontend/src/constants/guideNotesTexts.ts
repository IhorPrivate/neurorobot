import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/guideNotesTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/guideNotesTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** The lecturer's notes and the labels of `/admin/guide` (feature 23); imported only by the admin tree. */
export const GUIDE_NOTES_TEXTS: TextShape<typeof uk.GUIDE_NOTES_TEXTS> = D.GUIDE_NOTES_TEXTS;
