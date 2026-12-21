import type { Locator, Page } from '@playwright/test';

import { withLang, type Lang } from '../support/language';

/** The texts of the projector page in both languages (copied from the dictionaries `screenTexts` and `uiTexts`). */
const TEXTS = {
  uk: {
    qr: 'QR-код для входу в гру',
    overall: /Загальний рейтинг/,
    quality: /Якість/,
    speed: /Швидкість/,
    pageOf: (k: number, n: number): string => `Сторінка ${String(k)} з ${String(n)}`,
    joined: (n: number): string => `Підключилися: ${String(n)}`,
    winners: 'Переможці',
    place: /^\d+ місце$/,
    paused: 'Пауза',
    notConnected: /^Екран не підключено або посилання застаріло/,
    tokenInvalid: /^Посилання для проєктора недійсне/,
    cancelled: 'Вчитель скасував заняття',
    finalPending: 'Підбиваємо підсумки…',
  },
  en: {
    qr: 'QR code to join the game',
    overall: /Overall/,
    quality: /Quality/,
    speed: /Speed/,
    pageOf: (k: number, n: number): string => `Page ${String(k)} of ${String(n)}`,
    joined: (n: number): string => `Joined: ${String(n)}`,
    winners: 'Winners',
    place: /^Place \d+$/,
    paused: 'Paused',
    notConnected: /^The screen is not connected or the link is out of date/,
    tokenInvalid: /^This projector link is no longer valid/,
    cancelled: 'The lesson was cancelled by the teacher',
    finalPending: 'Counting up the results…',
  },
} as const;

/** The projector page `/screen/{sessionId}`: locators and intents only, no assertions. */
export class ScreenPage {
  private readonly t: (typeof TEXTS)[Lang];

  /**
   * @param page - the projector page
   * @param lang - the interface language the page is opened in (Ukrainian by default)
   */
  constructor(
    private readonly page: Page,
    lang: Lang = 'uk',
  ) {
    this.t = TEXTS[lang];
  }

  /**
   * Opens the projector as the teacher's link does (full page load).
   *
   * @param sessionId - id of the session
   * @param token - screen token for the `#token=` fragment; none opens the bare path (a reload)
   * @param lang - opens with `?lang=<lang>`; none keeps the address as it is (the default language)
   */
  async open(sessionId: string, token?: string, lang?: Lang): Promise<void> {
    const path = `/screen/${sessionId}${token === undefined ? '' : `#token=${token}`}`;
    await this.page.goto(lang === undefined ? path : withLang(path, lang));
  }

  /** The level-1 heading. */
  title(): Locator {
    return this.page.getByRole('heading', { level: 1, name: 'NeuroRobot' });
  }

  /** A line of text anywhere on the page. */
  text(text: string): Locator {
    return this.page.getByText(text, { exact: true });
  }

  /** The QR code of the lobby. */
  qrCode(): Locator {
    return this.page.getByRole('img', { name: this.t.qr });
  }

  /** The whole body, for checks on what the page must not show. */
  body(): Locator {
    return this.page.locator('body');
  }
  /** The table «Загальний рейтинг». */
  overallTable(): Locator {
    return this.page.getByRole('table', { name: this.t.overall });
  }

  /** The table «Якість». */
  qualityTable(): Locator {
    return this.page.getByRole('table', { name: this.t.quality });
  }

  /** The table «Швидкість». */
  speedTable(): Locator {
    return this.page.getByRole('table', { name: this.t.speed });
  }

  /** The body rows of one of the tables. */
  rows(table: Locator): Locator {
    return table.locator('tbody tr');
  }

  /** The row of a table that holds the text (an alias). */
  row(table: Locator, text: string): Locator {
    return this.rows(table).filter({ hasText: text });
  }

  /** The page label «Сторінка k з n». */
  pageLabel(k: number, n: number): Locator {
    return this.page.getByText(this.t.pageOf(k, n), { exact: true });
  }

  /** The head count «Підключилися: n» of the lobby. */
  headCount(n: number): Locator {
    return this.text(this.t.joined(n));
  }

  /** The join code of the header or the lobby. */
  joinCode(code: string): Locator {
    return this.page.getByText(code, { exact: true }).first();
  }

  /** The heading «Переможці» of the final podium. */
  winners(): Locator {
    return this.page.getByRole('heading', { name: this.t.winners });
  }

  /** The podium cards (list items under «Переможці»). */
  podiumCards(): Locator {
    return this.page.getByRole('list').filter({ has: this.page.getByText(this.t.place) }).getByRole('listitem');
  }

  /** The pause banner «Пауза». */
  pauseBanner(): Locator {
    return this.page.getByRole('status').filter({ hasText: this.t.paused });
  }

  /** The notice «Екран не підключено або посилання застаріло. …». */
  notConnected(): Locator {
    return this.page.getByText(this.t.notConnected);
  }

  /** The notice «Посилання для проєктора недійсне: …». */
  tokenInvalid(): Locator {
    return this.page.getByText(this.t.tokenInvalid);
  }

  /** The notice «Вчитель скасував заняття». */
  cancelled(): Locator {
    return this.text(this.t.cancelled);
  }

  /** The text «Підбиваємо підсумки…» before the final table is frozen. */
  finalPending(): Locator {
    return this.text(this.t.finalPending);
  }

  /** The class deck of the presentation: the `screen-deck` wrapper (its `data-slide-index` is the 0-based slide). */
  deck(): Locator {
    return this.page.getByTestId('screen-deck');
  }

  /** The position text `k / 13` inside the deck. */
  deckPosition(): Locator {
    return this.deck().getByTestId('guide-position');
  }
}
