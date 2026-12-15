import type { Locator, Page } from '@playwright/test';

/** The teacher's leaderboard page `/admin/leaderboard`: the three tables. */
export class AdminBoardPage {
  constructor(private readonly page: Page) {}

  /** Opens the page by a full page load. */
  async open(): Promise<void> {
    await this.page.goto('/admin/leaderboard');
  }

  /** The heading «Рейтинг заняття». */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1, name: 'Рейтинг заняття' });
  }

  /** The link «На головну». */
  home(): Locator {
    return this.page.getByRole('link', { name: 'На головну' });
  }

  /** The table «Загальний рейтинг». */
  overall(): Locator {
    return this.page.getByRole('table', { name: /Загальний рейтинг/ });
  }

  /** The table «Якість». */
  quality(): Locator {
    return this.page.getByRole('table', { name: /Якість/ });
  }

  /** The table «Швидкість». */
  speed(): Locator {
    return this.page.getByRole('table', { name: /Швидкість/ });
  }

  /** The body rows of a table. */
  rows(table: Locator): Locator {
    return table.locator('tbody tr');
  }

  /** The row of a table that holds the alias. */
  row(table: Locator, alias: string): Locator {
    return this.rows(table).filter({ hasText: alias });
  }

  /** The score cell (last cell) of the row that holds the alias. */
  score(table: Locator, alias: string): Locator {
    return this.row(table, alias).getByRole('cell').last();
  }

  /** The label «Попередньо» or «Підсумок» in a table caption. */
  label(table: Locator): Locator {
    return table.locator('caption');
  }
}
