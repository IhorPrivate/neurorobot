import { lazy, type ReactElement, Suspense } from 'react';

import { ConnectionBanner } from '@/components/connection/ConnectionBanner';
import { UI_TEXTS } from '@/constants/uiTexts';
import type { ConnectionStatus } from '@/types/network';

import styles from './ScreenDeck.module.scss';

/** The class deck, loaded only when a presentation is on: its code stays out of the screen chunk. */
const LessonDeck = lazy(async () => ({ default: (await import('@/components/guide/LessonDeck')).LessonDeck }));

/** The projector never moves the deck itself: the lecturer's phone does. */
function ignore(): void {
  // view-only
}

/** Props of `ScreenDeck`. */
export interface ScreenDeckProps {
  index: number;
  connection: { status: ConnectionStatus; syncing: boolean };
}

/**
 * The lesson deck on the projector at the slide the server names, view-only (no buttons, no swipe),
 * with the connection banner over its top edge.
 *
 * @param props - `index` the 0-based slide; `connection` the socket state for the banner
 */
export function ScreenDeck({ index, connection }: ScreenDeckProps): ReactElement {
  return (
    <div data-testid="screen-deck" data-slide-index={index}>
      <div className={styles.banner}>
        <ConnectionBanner status={connection.status} syncing={connection.syncing} />
      </div>
      <Suspense fallback={<p role="status">{UI_TEXTS.COMMON.LOADING}</p>}>
        <LessonDeck index={index} onIndexChange={ignore} controls={false} />
      </Suspense>
    </div>
  );
}
