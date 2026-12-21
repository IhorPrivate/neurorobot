import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { LanguageSwitch } from '@/components/ui/LanguageSwitch';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import type { DeckGestures } from '@/hooks/useDeckNavigation';
import { useGuideDeck } from '@/hooks/useGuideDeck';
import type { GuideSlides, GuideVariant } from '@/types/guide';

import styles from './GuideDeck.module.scss';
import { GuideSlideView } from './GuideSlideView';

/** Props of `GuideDeck`. */
export interface GuideDeckProps {
  slides: GuideSlides;
  index: number;
  onIndexChange: (index: number) => void;
  label: string;
  variant?: GuideVariant;
  gestures?: DeckGestures;
  controls?: boolean;
  exit?: { label: string; to: string };
  finish?: { label: string; to: string };
}

/** Controlled slide deck: top bar with position, progress, language and exit; the slide; the two big step buttons. */
export function GuideDeck({
  slides,
  index,
  onIndexChange,
  label,
  variant = 'phone',
  gestures,
  controls = true,
  exit,
  finish,
}: GuideDeckProps): ReactElement {
  const vm = useGuideDeck({ slides, index, onIndexChange });
  return (
    <div
      className={styles.deck}
      role="region"
      aria-label={label}
      data-testid="guide-deck"
      data-variant={variant}
      data-accent={vm.slide.accent}
      {...gestures}
    >
      <header className={styles.top}>
        <span className={styles.position} data-testid="guide-position" aria-hidden="true">
          {vm.positionText}
        </span>
        <div
          className={styles.progress}
          role="progressbar"
          aria-label={GUIDE_TEXTS.DECK.PROGRESS}
          aria-valuemin={1}
          aria-valuenow={vm.number}
          aria-valuemax={vm.count}
          aria-valuetext={vm.positionLabel}
        >
          <svg className={styles.track} viewBox={`0 0 ${String(vm.count)} 1`} preserveAspectRatio="none" aria-hidden="true">
            <rect className={styles.fill} x="0" y="0" width={vm.number} height="1" />
          </svg>
        </div>
        {controls && (
          <div className={styles.switch}>
            <LanguageSwitch />
          </div>
        )}
        {exit !== undefined && (
          <Link className={styles.exit} to={exit.to}>
            {exit.label}
          </Link>
        )}
      </header>
      <p className={styles.announce} role="status" data-testid="guide-announce">
        {vm.positionLabel}. {vm.slide.text.TITLE}
      </p>
      <main className={styles.stage}>
        <GuideSlideView key={vm.slide.id} slide={vm.slide} variant={variant} />
      </main>
      {controls && (
        <nav className={styles.bottom}>
          <button type="button" className={styles.prev} disabled={!vm.hasPrev} onClick={vm.onPrev}>
            <span aria-hidden="true">←</span> {GUIDE_TEXTS.DECK.PREV}
          </button>
          {finish !== undefined && !vm.hasNext ? (
            <Link className={styles.next} to={finish.to}>
              {finish.label} <span aria-hidden="true">→</span>
            </Link>
          ) : (
            <button type="button" className={styles.next} disabled={!vm.hasNext} onClick={vm.onNext}>
              {GUIDE_TEXTS.DECK.NEXT} <span aria-hidden="true">→</span>
            </button>
          )}
        </nav>
      )}
    </div>
  );
}
