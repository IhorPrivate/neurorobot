import type { Locator, Page } from '@playwright/test';

/**
 * The join page `/player/join` (and the recovery notice that follows a join): locators and intents only.
 * Texts are copied from frontend/src/constants/playerTexts.ts.
 */
export class JoinPage {
  constructor(private readonly page: Page) {}

  /** Opens a join path (`SessionInfo.joinPath`) by a full page load, as a scanned QR code does. */
  async open(path: string): Promise<void> {
    await this.page.goto(path);
  }

  /** The heading «Вхід у гру». */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1, name: 'Вхід у гру' });
  }

  /** The field «Код заняття». */
  code(): Locator {
    return this.page.getByLabel('Код заняття');
  }

  /** The field «Ігровий нік». */
  alias(): Locator {
    return this.page.getByLabel('Ігровий нік');
  }

  /** The field «Ім’я робота». */
  robotName(): Locator {
    return this.page.getByLabel('Ім’я робота');
  }

  /** One choice of the customizer, by the group («Колір корпусу», «Очі», «Деталь») and the option text. */
  avatarChoice(group: 'Колір корпусу' | 'Очі' | 'Деталь', option: string): Locator {
    return this.page.getByRole('group', { name: group }).getByLabel(option);
  }

  /** The button «Приєднатися». */
  submit(): Locator {
    return this.page.getByRole('button', { name: 'Приєднатися' });
  }

  /** The error line under the form (`role=alert`), for example «Такий нік уже зайнятий. Вигадай інший.». */
  error(): Locator {
    return this.page.getByRole('alert');
  }

  /** The link «У мене є код відновлення». */
  recoverLink(): Locator {
    return this.page.getByRole('link', { name: 'У мене є код відновлення' });
  }

  /** The line «Ти вже в грі як {alias}.» shown to a live cookie. */
  continueLine(alias: string): Locator {
    return this.page.getByText(`Ти вже в грі як ${alias}.`);
  }

  /** The button «Продовжити гру». */
  continueButton(): Locator {
    return this.page.getByRole('button', { name: 'Продовжити гру' });
  }

  /** The heading «Твій код відновлення» of the notice after joining. */
  recoveryHeading(): Locator {
    return this.page.getByRole('heading', { name: 'Твій код відновлення' });
  }

  /** The recovery code text `XXXX-XXXX` of the notice. */
  recoveryCode(): Locator {
    return this.page.getByText(/^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/);
  }

  /** The button «Почати» of the notice. */
  startButton(): Locator {
    return this.page.getByRole('button', { name: 'Почати', exact: true });
  }

  /** Fills the three fields (the code only when given; the link of the QR code fills it) and presses «Приєднатися». */
  async join(alias: string, robotName: string, code?: string): Promise<void> {
    if (code !== undefined) await this.code().fill(code);
    await this.alias().fill(alias);
    await this.robotName().fill(robotName);
    await this.submit().click();
  }
}
