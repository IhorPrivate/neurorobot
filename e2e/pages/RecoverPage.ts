import type { Locator, Page } from '@playwright/test';

/** The recovery page `/player/recover`: locators and intents only. */
export class RecoverPage {
  constructor(private readonly page: Page) {}

  /** Opens the page by a full page load. */
  async open(): Promise<void> {
    await this.page.goto('/player/recover');
  }

  /** The heading «Возвращение в игру». */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1, name: 'Возвращение в игру' });
  }

  /** The field «Код занятия». */
  code(): Locator {
    return this.page.getByLabel('Код занятия');
  }

  /** The field «Код восстановления». */
  recoveryCode(): Locator {
    return this.page.getByLabel('Код восстановления');
  }

  /** The button «Вернуться». */
  submit(): Locator {
    return this.page.getByRole('button', { name: 'Вернуться', exact: true });
  }

  /** The link «Вернуться ко входу». */
  backToJoin(): Locator {
    return this.page.getByRole('link', { name: 'Вернуться ко входу' });
  }

  /** The error line (`role=alert`). */
  error(): Locator {
    return this.page.getByRole('alert');
  }

  /** Types both codes and presses «Вернуться». */
  async recover(code: string, recoveryCode: string): Promise<void> {
    await this.code().fill(code);
    await this.recoveryCode().fill(recoveryCode);
    await this.submit().click();
  }
}
