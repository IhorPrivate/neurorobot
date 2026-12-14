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
}
