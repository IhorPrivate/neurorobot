import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/guideTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/guideTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Texts of the guide deck and its widgets in the interface language (feature 21). */
export const GUIDE_TEXTS: TextShape<typeof uk.GUIDE_TEXTS> = D.GUIDE_TEXTS;
