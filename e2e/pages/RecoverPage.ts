import type { Locator, Page } from '@playwright/test';

/** The recovery page `/player/recover`: locators and intents only. */
export class RecoverPage {
  constructor(private readonly page: Page) {}

  /** Opens the page by a full page load. */
  async open(): Promise<void> {
    await this.page.goto('/player/recover');
  }

  /** The heading «Повернення в гру». */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1, name: 'Повернення в гру' });
  }

  /** The field «Код заняття». */
  code(): Locator {
    return this.page.getByLabel('Код заняття');
  }

  /** The field «Код відновлення». */
  recoveryCode(): Locator {
    return this.page.getByLabel('Код відновлення');
  }

  /** The button «Повернутися». */
  submit(): Locator {
    return this.page.getByRole('button', { name: 'Повернутися', exact: true });
  }

  /** The link «Повернутися до входу». */
  backToJoin(): Locator {
    return this.page.getByRole('link', { name: 'Повернутися до входу' });
  }

  /** The error line (`role=alert`). */
  error(): Locator {
    return this.page.getByRole('alert');
  }

  /** Types both codes and presses «Повернутися». */
  async recover(code: string, recoveryCode: string): Promise<void> {
    await this.code().fill(code);
    await this.recoveryCode().fill(recoveryCode);
    await this.submit().click();
  }
}
