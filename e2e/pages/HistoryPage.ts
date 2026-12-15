import type { Locator, Page } from '@playwright/test';

/** The pupil's history page `/player/history`: the list of own attempts. */
export class HistoryPage {
  constructor(private readonly page: Page) {}

  /** Opens the page by a full page load. */
  async open(): Promise<void> {
    await this.page.goto('/player/history');
  }

  /** The list section «Мои попытки». */
  list(): Locator {
    return this.page.getByRole('region', { name: 'Мои попытки' });
  }

  /** The rows of the list, one per attempt. */
  rows(): Locator {
    return this.list().getByRole('listitem');
  }

  /** The row that carries the mark «Лучшая». */
  bestRow(): Locator {
    return this.rows().filter({ hasText: 'Лучшая' });
  }

  /** The empty-state text «Попыток пока нет». */
  empty(): Locator {
    return this.page.getByText('Попыток пока нет');
  }

  /** The link «Повтор» of the n-th row (0-based). */
  replayLink(index: number): Locator {
    return this.rows().nth(index).getByRole('link');
  }

  /** The link «К игре». */
  backToGame(): Locator {
    return this.page.getByRole('link', { name: 'К игре' });
  }

  /** Opens the replay of the n-th row. */
  async openReplay(index: number): Promise<void> {
    await this.replayLink(index).click();
  }
}
