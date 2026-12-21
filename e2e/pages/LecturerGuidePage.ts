import type { Locator, Page, Response } from '@playwright/test';

import { withLang, type Lang } from '../support/language';

/**
 * The texts of the lecturer's view `/admin/guide` in both languages (`GUIDE_NOTES_TEXTS` of the dictionaries, the deck buttons of `GUIDE_TEXTS.DECK`).
 * Copied here because `e2e/` never imports from `frontend/src`.
 */
export const LECTURER_TEXTS = {
  uk: {
    tabs: 'Вигляд',
    tabNotes: 'Нотатки',
    tabSlide: 'Слайд',
    say: 'Що сказати',
    ask: 'Що запитати',
    show: 'Що показати',
    timer: 'Таймер презентації',
    start: 'Старт',
    pause: 'Пауза',
    reset: 'Скинути',
    total: 'Усього',
    slide: 'Слайд',
    idle: 'Таймер не запущено',
    prev: 'Назад',
    next: 'Далі',
    exit: 'Закрити',
  },
  en: {
    tabs: 'View',
    tabNotes: 'Notes',
    tabSlide: 'Slide',
    say: 'Say',
    ask: 'Ask the class',
    show: 'Show',
    timer: 'Presentation timer',
    start: 'Start',
    pause: 'Pause',
    reset: 'Reset',
    total: 'Total',
    slide: 'Slide',
    idle: 'The timer is not running',
    prev: 'Back',
    next: 'Next',
    exit: 'Close',
  },
} as const;

/** The first «what to say» item of the note of slide 1 (`hello`) in Ukrainian: a text that only the lecturer's view holds. */
export const FIRST_NOTE_UK = 'Представтеся і скажіть, що за 30 хвилин кожен збудує маленьку, але справжню нейромережу.';

/** The lecturer's phone view `/admin/guide`: locators and intents only, no assertions. */
export class LecturerGuidePage {
  private readonly t: (typeof LECTURER_TEXTS)[Lang];

  /**
   * @param page - the page
   * @param lang - the interface language of the page (Ukrainian by default); {@link open} carries it in the address
   */
  constructor(
    private readonly page: Page,
    private readonly lang: Lang = 'uk',
  ) {
    this.t = LECTURER_TEXTS[lang];
  }

  /** Opens `/admin/guide` (with the fragment, for example `#3`) by a full page load. */
  async open(fragment = ''): Promise<Response | null> {
    return this.page.goto(`${withLang('/admin/guide', this.lang)}${fragment}`);
  }

  /** The root of the view. */
  view(): Locator {
    return this.page.getByTestId('guide-lecturer');
  }

  /** The block of the three lists of the note. */
  notes(): Locator {
    return this.page.getByTestId('guide-notes');
  }

  /** The timer group. */
  timer(): Locator {
    return this.page.getByRole('timer', { name: this.t.timer });
  }

  /** The `1 / 13` position text. */
  position(): Locator {
    return this.page.getByTestId('guide-position');
  }

  /** The total time reading: `0:00 / 15:00`. */
  elapsed(): Locator {
    return this.page.getByTestId('guide-timer-elapsed');
  }

  /** The slide time reading: `0:00 / 1:00`. */
  slideTime(): Locator {
    return this.page.getByTestId('guide-timer-slide');
  }

  /** The row of the two tabs. */
  tabs(): Locator {
    return this.page.getByRole('tablist', { name: this.t.tabs });
  }

  /** One tab. */
  tab(name: 'notes' | 'slide'): Locator {
    return this.page.getByRole('tab', { name: name === 'notes' ? this.t.tabNotes : this.t.tabSlide });
  }

  /** The panel of the selected tab: the only part of the view that scrolls. */
  panel(): Locator {
    return this.page.getByRole('tabpanel');
  }

  /** The button that starts the timer. */
  start(): Locator {
    return this.page.getByRole('button', { name: this.t.start });
  }

  /** The button that resets the timer. */
  reset(): Locator {
    return this.page.getByRole('button', { name: this.t.reset });
  }

  /** The exit link «Закрити» / «Close» in the top row. */
  exit(): Locator {
    return this.page.getByRole('link', { name: this.t.exit });
  }

  /** The slide title: the level-1 heading of the top row. */
  title(): Locator {
    return this.page.getByRole('heading', { level: 1 });
  }

  /** The button «Назад» / «Back». */
  prev(): Locator {
    return this.page.getByRole('button', { name: new RegExp(`^(←\\s*)?${this.t.prev}$`) });
  }

  /** The button «Далі» / «Next». */
  next(): Locator {
    return this.page.getByRole('button', { name: new RegExp(`^${this.t.next}( →)?$`) });
  }
}
