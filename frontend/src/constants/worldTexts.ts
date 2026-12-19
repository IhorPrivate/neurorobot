import { LANGUAGE } from '@/utils/language';

import type { WorldTexts } from './texts/shape';
import * as uk from './texts/uk/worldTexts';

/** Ukrainian overrides of the server's English world texts, keyed by world; empty in English (the server texts show as they are). */
export const WORLD_TEXTS: Readonly<Record<string, WorldTexts>> = LANGUAGE === 'uk' ? uk.WORLD_TEXTS : {};
