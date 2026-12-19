import type { Locator, Page } from '@playwright/test';

/** The pupil's history page `/player/history`: the list of own attempts. */
export class HistoryPage {
  constructor(private readonly page: Page) {}

  /** Opens the page by a full page load. */
  async open(): Promise<void> {
    await this.page.goto('/player/history');
  }

  /** The list section «Мої спроби». */
  list(): Locator {
    return this.page.getByRole('region', { name: 'Мої спроби' });
  }

  /** The rows of the list, one per attempt. */
  rows(): Locator {
    return this.list().getByRole('listitem');
  }

  /** The row that carries the mark «Найкраща». */
  bestRow(): Locator {
    return this.rows().filter({ hasText: 'Найкраща' });
  }

  /** The empty-state text «Спроб поки що немає». */
  empty(): Locator {
    return this.page.getByText('Спроб поки що немає');
  }

  /** The link «Повтор» of the n-th row (0-based). */
  replayLink(index: number): Locator {
    return this.rows().nth(index).getByRole('link');
  }

  /** The link «До гри». */
  backToGame(): Locator {
    return this.page.getByRole('link', { name: 'До гри' });
  }

  /** Opens the replay of the n-th row. */
  async openReplay(index: number): Promise<void> {
    await this.replayLink(index).click();
  }
}
