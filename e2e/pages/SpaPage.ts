import type { Locator, Page, Response } from '@playwright/test';

/**
 * The single-page application as any role sees it: locators and intents only, no assertions.
 * Features add a page object per screen beside this file (one file per page).
 */
export class SpaPage {
  constructor(private readonly page: Page) {}

  /** Opens a client-side route by a full page load, as a QR code or a reload does. */
  async open(path: string): Promise<Response | null> {
    return this.page.goto(path);
  }

  /** The `main` landmark every page renders. */
  main(): Locator {
    return this.page.getByRole('main');
  }

  /** The level-1 heading of the current page. */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1 });
  }
}
