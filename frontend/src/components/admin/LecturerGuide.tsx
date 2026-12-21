import type { ReactElement, ReactNode } from 'react';
import { Link } from 'react-router';

import { GuideSlideView } from '@/components/guide/GuideSlideView';
import { GUIDE_LESSON_TEXTS } from '@/constants/guideLessonTexts';
import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { ROUTES } from '@/constants/routes';
import type { LecturerNote, UseLecturerGuideResult } from '@/hooks/useLecturerGuide';

import styles from './LecturerGuide.module.scss';

/** Id of the tab panel, for `aria-controls`. */
const PANEL_ID = 'guide-lecturer-panel';

/** Id of a tab, for `aria-labelledby`. */
const tabId = (id: string): string => `guide-lecturer-tab-${id}`;

/** One list of a note under its heading. */
function NoteList({ title, items }: { title: string; items: readonly string[] }): ReactElement {
  return (
    <section className={styles.section}>
      <h2 className={styles.heading}>{title}</h2>
      <ul className={styles.list}>
        {items.map((item) => (
          <li key={item} className={styles.item}>{item}</li>
        ))}
      </ul>
    </section>
  );
}

/** The three lists of a note. */
function Notes({ note }: { note: LecturerNote }): ReactElement {
  return (
    <div className={styles.notes} data-testid="guide-notes">
      <NoteList title={GUIDE_NOTES_TEXTS.VIEW.SAY} items={note.SAY} />
      <NoteList title={GUIDE_NOTES_TEXTS.VIEW.ASK} items={note.ASK} />
      <NoteList title={GUIDE_NOTES_TEXTS.VIEW.SHOW} items={note.SHOW} />
    </div>
  );
}

/**
 * The lecturer's phone view, a full-screen layer over the admin frame: a compact top row (position, slide title, exit),
 * the one-row stopwatch, the `remote` slot, notes or slide, and the two steps.
 */
export function LecturerGuide({
  gestures,
  deck,
  note,
  timer,
  tab,
  tabs,
  onTabsKeyDown,
  layerRef,
  panelRef,
  remote,
}: UseLecturerGuideResult & { remote?: ReactNode }): ReactElement {
  return (
    <div ref={layerRef} className={styles.view} data-testid="guide-lecturer" {...gestures}>
      <div className={styles.column}>
        <header className={styles.head}>
          <span className={styles.position} data-testid="guide-position" aria-hidden="true">
            {deck.positionText}
          </span>
          {/* On the tab «Слайд» the slide's own h1 is the one heading. */}
          <h1 className={styles.title} aria-hidden={tab === 'slide' ? true : undefined}>
            {deck.slide.text.TITLE}
          </h1>
          <Link className={styles.exit} to={ROUTES.ADMIN}>
            {GUIDE_LESSON_TEXTS.EXIT}
          </Link>
        </header>
        <p className={styles.announce} role="status" data-testid="guide-announce">
          {deck.positionLabel}. {deck.slide.text.TITLE}
        </p>

        <section className={styles.timer} role="timer" aria-label={GUIDE_NOTES_TEXTS.TIMER.LABEL} data-state={timer.state}>
          <div className={styles.readings}>
            <p className={styles.reading} data-testid="guide-timer-elapsed">
              <span className={styles.readingLabel}>{GUIDE_NOTES_TEXTS.TIMER.TOTAL}</span>{' '}
              <span className={styles.readingValue}>{timer.elapsed} / {timer.planned}</span>
            </p>
            <p className={styles.reading} data-testid="guide-timer-slide">
              <span className={styles.readingLabel}>{GUIDE_NOTES_TEXTS.TIMER.SLIDE}</span>{' '}
              <span className={styles.readingValue}>{timer.slideElapsed} / {timer.slideBudget}</span>
            </p>
            <p className={styles.state} role="status">{timer.stateText}</p>
          </div>
          <button type="button" className={styles.toggle} onClick={timer.onToggle}>
            {timer.toggleLabel}
          </button>
          <button type="button" className={styles.reset} onClick={timer.onReset}>
            {GUIDE_NOTES_TEXTS.TIMER.RESET}
          </button>
        </section>

        {remote !== undefined && remote !== null && (
          <div className={styles.remote} data-testid="guide-remote">{remote}</div>
        )}

        <div className={styles.tabs} role="tablist" aria-label={GUIDE_NOTES_TEXTS.VIEW.TABS} onKeyDown={onTabsKeyDown}>
          {tabs.map((t) => (
            <button
              key={t.id}
              type="button"
              role="tab"
              id={tabId(t.id)}
              className={styles.tab}
              aria-selected={t.selected}
              aria-controls={PANEL_ID}
              tabIndex={t.selected ? 0 : -1}
              onClick={t.onSelect}
            >
              {t.label}
            </button>
          ))}
        </div>

        <div ref={panelRef} className={styles.panel} role="tabpanel" id={PANEL_ID} aria-labelledby={tabId(tab)} tabIndex={0}>
          {tab === 'notes' ? <Notes note={note} /> : <GuideSlideView key={deck.slide.id} slide={deck.slide} variant="phone" />}
        </div>

        <nav className={styles.steps}>
          <button type="button" className={styles.prev} disabled={!deck.hasPrev} onClick={deck.onPrev}>
            <span aria-hidden="true">←</span> {GUIDE_TEXTS.DECK.PREV}
          </button>
          <button type="button" className={styles.next} disabled={!deck.hasNext} onClick={deck.onNext}>
            {GUIDE_TEXTS.DECK.NEXT} <span aria-hidden="true">→</span>
          </button>
        </nav>
      </div>
    </div>
  );
}
