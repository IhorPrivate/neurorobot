import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/trainerTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/trainerTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Names of the three training strategies, as the specification calls them. */
export const STRATEGY_NAMES: TextShape<typeof uk.STRATEGY_NAMES> = D.STRATEGY_NAMES;

/** Why a wallet transaction happened, one text per `WalletReason`. */
export const WALLET_REASON_TEXTS: TextShape<typeof uk.WALLET_REASON_TEXTS> = D.WALLET_REASON_TEXTS;

/** Status line of a training job, one text per `TrainingJobStatus`. */
export const TRAINING_STATUS_TEXTS: TextShape<typeof uk.TRAINING_STATUS_TEXTS> = D.TRAINING_STATUS_TEXTS;

/** Texts of the trainer level (stages 2 and up) and of the training panel (every stage). */
export const TRAINER_TEXTS: TextShape<typeof uk.TRAINER_TEXTS> = D.TRAINER_TEXTS;
