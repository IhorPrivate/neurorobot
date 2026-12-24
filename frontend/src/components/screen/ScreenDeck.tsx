import { Component, lazy, type ReactElement, type ReactNode, Suspense } from 'react';

import { ConnectionBanner } from '@/components/connection/ConnectionBanner';
import type * as LessonDeckModule from '@/components/guide/LessonDeck';
import { UI_TEXTS } from '@/constants/uiTexts';
import type { ConnectionStatus } from '@/types/network';
import { importDeck } from '@/utils/deckImport';

import styles from './ScreenDeck.module.scss';

type DeckModule = typeof LessonDeckModule;

/** The projector never moves the deck itself: the lecturer's phone does. */
function ignore(): void {
  // view-only
}

/** Props of `DeckBoundary`. */
interface DeckBoundaryProps {
  /** Shown when the deck could not be loaded. */
  fallback: ReactNode;
  /** A new value (the next presentation update) tries the deck again. */
  resetKey: number;
  children: ReactNode;
}

/** Catches a deck that could not be loaded and shows `fallback` until `resetKey` changes. */
class DeckBoundary extends Component<DeckBoundaryProps, { failed: boolean; key: number }> {
  constructor(props: DeckBoundaryProps) {
    super(props);
    this.state = { failed: false, key: props.resetKey };
  }

  static getDerivedStateFromError(): { failed: boolean } {
    return { failed: true };
  }

  static getDerivedStateFromProps(props: DeckBoundaryProps, state: { key: number }): { failed: boolean; key: number } | null {
    return props.resetKey === state.key ? null : { failed: false, key: props.resetKey };
  }

  override render(): ReactNode {
    return this.state.failed ? this.props.fallback : this.props.children;
  }
}

/** A lazy deck whose failed import is forgotten: the next render after a failure (the boundary's reset) imports again. */
function lazyDeck(): typeof LoadedDeck {
  const next = lazy(async () => {
    try {
      return { default: (await importDeck(() => import('@/components/guide/LessonDeck'))).LessonDeck };
    } catch (failure: unknown) {
      LoadedDeck = lazyDeck();
      throw failure;
    }
  });
  return next;
}

/** The class deck, loaded only when a presentation is on: its code stays out of the screen chunk. */
let LoadedDeck: ReturnType<typeof lazy<DeckModule['LessonDeck']>> = lazyDeck();

/** Props of `ScreenDeck`. */
export interface ScreenDeckProps {
  index: number;
  connection: { status: ConnectionStatus; syncing: boolean };
  /** The ordinary projector view, shown when the deck's code cannot be loaded. */
  fallback: ReactNode;
}

/**
 * The lesson deck on the projector at the slide the server names, view-only (no buttons, no swipe),
 * with the connection banner over its top edge. Its code is loaded on first use; when that fails
 * after the retries of `importDeck`, the ordinary view (`fallback`) stays and the next slide tries again.
 *
 * @param props - `index` the 0-based slide; `connection` the socket state for the banner; `fallback` the ordinary view
 */
export function ScreenDeck({ index, connection, fallback }: ScreenDeckProps): ReactElement {
  return (
    <DeckBoundary fallback={fallback} resetKey={index}>
      <div data-testid="screen-deck" data-slide-index={index}>
        <div className={styles.banner}>
          <ConnectionBanner status={connection.status} syncing={connection.syncing} />
        </div>
        <Suspense fallback={<p role="status">{UI_TEXTS.COMMON.LOADING}</p>}>
          <LoadedDeck index={index} onIndexChange={ignore} controls={false} />
        </Suspense>
      </div>
    </DeckBoundary>
  );
}
