import { LANGUAGE } from '@/utils/language';

import type { ModelOrigin, ProblemCode } from '@/types';

import * as en from './texts/en/playerTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/playerTexts';

/*
 * Texts of the player application (feature 13) in the interface language. Kind and without a punishing tone
 * (specification 14.2). The dictionaries are `texts/uk/playerTexts.ts` and `texts/en/playerTexts.ts`.
 */

const D = LANGUAGE === 'en' ? en : uk;

/** What the pupil reads for each problem code of the contract; the code decides, never the server text. */
export const PROBLEM_TEXTS: Record<ProblemCode, string> = D.PROBLEM_TEXTS;

/** Texts of the one command pattern (`usePlayerCommand`). */
export const COMMAND_TEXTS: TextShape<typeof uk.COMMAND_TEXTS> = D.COMMAND_TEXTS;

/** Why every mutation control is locked right now. */
export const LOCK: TextShape<typeof uk.LOCK> = D.LOCK;

/** What a model version came from. */
export const MODEL_ORIGIN_TEXTS: Record<ModelOrigin, string> = D.MODEL_ORIGIN_TEXTS;

/** Names of the two levels. */
export const STAGE_TITLES: TextShape<typeof uk.STAGE_TITLES> = D.STAGE_TITLES;

/** Name of the game currency. */
export const CURRENCY: TextShape<typeof uk.CURRENCY> = D.CURRENCY;

/** Texts of the shell: join, recovery, lobby, play page, waiting and final views. */
export const SHELL_TEXTS: TextShape<typeof uk.SHELL_TEXTS> = D.SHELL_TEXTS;

/** Names of the avatar choices of the customizer. */
export const AVATAR_TEXTS: TextShape<typeof uk.AVATAR_TEXTS> = D.AVATAR_TEXTS;
