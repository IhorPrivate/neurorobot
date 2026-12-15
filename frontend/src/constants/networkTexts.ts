import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/networkTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/networkTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Texts of the network graph, the weight editor and the connection banner. */
export const NETWORK_TEXTS: TextShape<typeof uk.NETWORK_TEXTS> = D.NETWORK_TEXTS;
