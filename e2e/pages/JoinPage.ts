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

  /** The heading «Вход в игру». */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1, name: 'Вход в игру' });
  }

  /** The field «Код занятия». */
  code(): Locator {
    return this.page.getByLabel('Код занятия');
  }

  /** The field «Игровой ник». */
  alias(): Locator {
    return this.page.getByLabel('Игровой ник');
  }

  /** The field «Имя робота». */
  robotName(): Locator {
    return this.page.getByLabel('Имя робота');
  }

  /** One choice of the customizer, by the group («Цвет корпуса», «Глаза», «Деталь») and the option text. */
  avatarChoice(group: 'Цвет корпуса' | 'Глаза' | 'Деталь', option: string): Locator {
    return this.page.getByRole('group', { name: group }).getByLabel(option);
  }

  /** The button «Присоединиться». */
  submit(): Locator {
    return this.page.getByRole('button', { name: 'Присоединиться' });
  }

  /** The error line under the form (`role=alert`), for example «Такой ник уже занят. Придумай другой.». */
  error(): Locator {
    return this.page.getByRole('alert');
  }

  /** The link «У меня есть код восстановления». */
  recoverLink(): Locator {
    return this.page.getByRole('link', { name: 'У меня есть код восстановления' });
  }

  /** The line «Ты уже в игре как {alias}.» shown to a live cookie. */
  continueLine(alias: string): Locator {
    return this.page.getByText(`Ты уже в игре как ${alias}.`);
  }

  /** The button «Продолжить игру». */
  continueButton(): Locator {
    return this.page.getByRole('button', { name: 'Продолжить игру' });
  }

  /** The heading «Твой код восстановления» of the notice after joining. */
  recoveryHeading(): Locator {
    return this.page.getByRole('heading', { name: 'Твой код восстановления' });
  }

  /** The recovery code text `XXXX-XXXX` of the notice. */
  recoveryCode(): Locator {
    return this.page.getByText(/^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/);
  }

  /** The button «Начать» of the notice. */
  startButton(): Locator {
    return this.page.getByRole('button', { name: 'Начать', exact: true });
  }

  /** Fills the three fields (the code only when given; the link of the QR code fills it) and presses «Присоединиться». */
  async join(alias: string, robotName: string, code?: string): Promise<void> {
    if (code !== undefined) await this.code().fill(code);
    await this.alias().fill(alias);
    await this.robotName().fill(robotName);
    await this.submit().click();
  }
}
