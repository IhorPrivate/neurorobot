import type { Locator, Page } from '@playwright/test';

import type { Lang } from '../support/language';

/** The texts of the join form in both languages (copied from `SHELL_TEXTS.JOIN` of the dictionaries). */
const TEXTS = {
  uk: { heading: 'Вхід у гру', code: 'Код заняття', alias: 'Ігровий нік', robotName: 'Ім’я робота', submit: 'Приєднатися', start: 'Почати', recovery: 'Твій код відновлення' },
  en: { heading: 'Join the game', code: 'Lesson code', alias: 'Nickname', robotName: 'Robot name', submit: 'Join', start: 'Start', recovery: 'Your recovery code' },
} as const;

/**
 * The join page `/player/join` (and the recovery notice that follows a join): locators and intents only.
 * Texts are copied from frontend/src/constants/texts/uk/playerTexts.ts; the form fields and the button also in English.
 */
export class JoinPage {
  private readonly t: (typeof TEXTS)[Lang];

  /**
   * @param page - the page
   * @param lang - the interface language the page is opened in (Ukrainian by default); the path given to {@link open} carries it
   */
  constructor(
    private readonly page: Page,
    private readonly lang: Lang = 'uk',
  ) {
    this.t = TEXTS[this.lang];
  }

  /** Opens a join path (`SessionInfo.joinPath`) by a full page load, as a scanned QR code does. */
  async open(path: string): Promise<void> {
    await this.page.goto(path);
  }

  /** Throws on an English page: this member's texts are Ukrainian only, so a case that needs it in English must add the English text first. */
  private ukOnly(member: string): void {
    if (this.lang !== 'uk') throw new Error(`JoinPage.${member} is not available in English: its texts are Ukrainian only`);
  }

  /** The heading «Вхід у гру». */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1, name: this.t.heading });
  }

  /** The field «Код заняття». */
  code(): Locator {
    return this.page.getByLabel(this.t.code);
  }

  /** The field «Ігровий нік». */
  alias(): Locator {
    return this.page.getByLabel(this.t.alias);
  }

  /** The field «Ім’я робота». */
  robotName(): Locator {
    return this.page.getByLabel(this.t.robotName);
  }

  /** One choice of the customizer, by the group («Колір корпусу», «Очі», «Деталь») and the option text. */
  avatarChoice(group: 'Колір корпусу' | 'Очі' | 'Деталь', option: string): Locator {
    this.ukOnly('avatarChoice');
    return this.page.getByRole('group', { name: group }).getByLabel(option);
  }

  /** The button «Приєднатися». */
  submit(): Locator {
    return this.page.getByRole('button', { name: this.t.submit });
  }

  /** The error line under the form (`role=alert`), for example «Такий нік уже зайнятий. Вигадай інший.». */
  error(): Locator {
    return this.page.getByRole('alert');
  }

  /** The link «У мене є код відновлення». */
  recoverLink(): Locator {
    this.ukOnly('recoverLink');
    return this.page.getByRole('link', { name: 'У мене є код відновлення' });
  }

  /** The line «Ти вже в грі як {alias}.» shown to a live cookie. */
  continueLine(alias: string): Locator {
    this.ukOnly('continueLine');
    return this.page.getByText(`Ти вже в грі як ${alias}.`);
  }

  /** The button «Продовжити гру». */
  continueButton(): Locator {
    this.ukOnly('continueButton');
    return this.page.getByRole('button', { name: 'Продовжити гру' });
  }

  /** The heading «Твій код відновлення» of the notice after joining. */
  recoveryHeading(): Locator {
    return this.page.getByRole('heading', { name: this.t.recovery });
  }

  /** The recovery code text `XXXX-XXXX` of the notice. */
  recoveryCode(): Locator {
    return this.page.getByText(/^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/);
  }

  /** The button «Почати» of the notice. */
  startButton(): Locator {
    return this.page.getByRole('button', { name: this.t.start, exact: true });
  }

  /** Fills the three fields (the code only when given; the link of the QR code fills it) and presses «Приєднатися». */
  async join(alias: string, robotName: string, code?: string): Promise<void> {
    if (code !== undefined) await this.code().fill(code);
    await this.alias().fill(alias);
    await this.robotName().fill(robotName);
    await this.submit().click();
  }
}
