import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/adminBoardTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/adminBoardTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Texts of the teacher's board: participant table, analytics, inspector, leaderboard page. */
export const ADMIN_BOARD_TEXTS: TextShape<typeof uk.ADMIN_BOARD_TEXTS> = D.ADMIN_BOARD_TEXTS;
