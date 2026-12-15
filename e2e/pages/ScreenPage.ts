import type { Locator, Page } from '@playwright/test';

/** The projector page `/screen/{sessionId}`: locators and intents only, no assertions. */
export class ScreenPage {
  constructor(private readonly page: Page) {}

  /**
   * Opens the projector as the teacher's link does (full page load).
   *
   * @param sessionId - id of the session
   * @param token - screen token for the `#token=` fragment; none opens the bare path (a reload)
   */
  async open(sessionId: string, token?: string): Promise<void> {
    await this.page.goto(`/screen/${sessionId}${token === undefined ? '' : `#token=${token}`}`);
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
    return this.page.getByRole('img', { name: 'QR-код для входа в игру' });
  }

  /** The whole body, for checks on what the page must not show. */
  body(): Locator {
    return this.page.locator('body');
  }
  /** The table «Общий рейтинг». */
  overallTable(): Locator {
    return this.page.getByRole('table', { name: /Общий рейтинг/ });
  }

  /** The table «Качество». */
  qualityTable(): Locator {
    return this.page.getByRole('table', { name: /Качество/ });
  }

  /** The table «Скорость». */
  speedTable(): Locator {
    return this.page.getByRole('table', { name: /Скорость/ });
  }

  /** The body rows of one of the tables. */
  rows(table: Locator): Locator {
    return table.locator('tbody tr');
  }

  /** The row of a table that holds the text (an alias). */
  row(table: Locator, text: string): Locator {
    return this.rows(table).filter({ hasText: text });
  }

  /** The page label «Страница k из n». */
  pageLabel(k: number, n: number): Locator {
    return this.page.getByText(`Страница ${String(k)} из ${String(n)}`, { exact: true });
  }

  /** The head count «Подключились: n» of the lobby. */
  headCount(n: number): Locator {
    return this.text(`Подключились: ${String(n)}`);
  }

  /** The join code of the header or the lobby. */
  joinCode(code: string): Locator {
    return this.page.getByText(code, { exact: true }).first();
  }

  /** The heading «Победители» of the final podium. */
  winners(): Locator {
    return this.page.getByRole('heading', { name: 'Победители' });
  }

  /** The podium cards (list items under «Победители»). */
  podiumCards(): Locator {
    return this.page.getByRole('list').filter({ has: this.page.getByText(/^\d+ место$/) }).getByRole('listitem');
  }

  /** The pause banner «Пауза». */
  pauseBanner(): Locator {
    return this.page.getByRole('status').filter({ hasText: 'Пауза' });
  }

  /** The notice «Экран не подключён или ссылка устарела. …». */
  notConnected(): Locator {
    return this.page.getByText(/^Экран не подключён или ссылка устарела/);
  }

  /** The notice «Ссылка проектора недействительна: …». */
  tokenInvalid(): Locator {
    return this.page.getByText(/^Ссылка проектора недействительна/);
  }

  /** The notice «Занятие отменено учителем». */
  cancelled(): Locator {
    return this.text('Занятие отменено учителем');
  }

  /** The text «Подводим итоги…» before the final table is frozen. */
  finalPending(): Locator {
    return this.text('Подводим итоги…');
  }
}
