import { LANGUAGE } from '@/utils/language';

import * as en from './texts/en/screenTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/screenTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Texts of the projector page (`/screen/:sessionId`). */
export const SCREEN_TEXTS: TextShape<typeof uk.SCREEN_TEXTS> = D.SCREEN_TEXTS;

/** Rows of the overall table on one projector page. */
export const SCREEN_PAGE_SIZE = 10;
/** Rows of the overall table on one page of the final view (the podium sits above it in the same column). */
export const SCREEN_FINAL_PAGE_SIZE = 5;
/** Rows of each nomination table. */
export const SCREEN_NOMINATION_LIMIT = 5;
/** How long one page of the overall table stays on the screen. */
export const SCREEN_PAGE_INTERVAL_MS = 10_000;
/** Refresh period while the socket is not online, never synced, or in the lobby. */
export const SCREEN_POLL_MS = 30_000;
/** Refresh period of a healthy live connection (an event lost between subscribe and fetch). */
export const SCREEN_SAFETY_REFRESH_MS = 300_000;
/** Most winners on the final podium. */
export const SCREEN_WINNERS_MAX = 6;
/** Delays before the 1st, 2nd, 3rd and later retries of the token exchange. */
export const SCREEN_ACCESS_RETRY_MS = [2_000, 5_000, 10_000, 30_000] as const;
/** Waits before the second and the third try of the deck's import (a network blip; a deploy since the page opened never heals). */
export const DECK_IMPORT_RETRY_MS: readonly number[] = [500, 1_500];
