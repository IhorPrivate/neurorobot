import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/architectTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/architectTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Texts of the Architect level, the scored attempt panel, the history and the replay. */
export const ARCHITECT_TEXTS: TextShape<typeof uk.ARCHITECT_TEXTS> = D.ARCHITECT_TEXTS;
