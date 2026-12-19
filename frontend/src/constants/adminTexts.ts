import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/adminTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/adminTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Texts of the teacher's login, frame and session panel. */
export const ADMIN_TEXTS: TextShape<typeof uk.ADMIN_TEXTS> = D.ADMIN_TEXTS;
