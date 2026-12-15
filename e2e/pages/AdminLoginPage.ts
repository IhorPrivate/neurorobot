import type { Locator, Page } from '@playwright/test';

import type { Lang } from '../support/language';

/** The texts of the login page in both languages (`ADMIN_TEXTS.LOGIN` of the dictionaries). */
const TEXTS = {
  uk: { heading: 'Вхід для вчителя', username: 'Логін', password: 'Пароль', submit: 'Увійти' },
  en: { heading: 'Teacher login', username: 'Username', password: 'Password', submit: 'Log in' },
} as const;

/**
 * The teacher's login page: locators and intents only, no assertions.
 * The texts are copied here because `e2e/` never imports from `frontend/src`.
 */
export class AdminLoginPage {
  private readonly t: (typeof TEXTS)[Lang];

  /**
   * @param page - the page
   * @param lang - the interface language of the page (Ukrainian by default); the path given to {@link open} carries it
   */
  constructor(
    private readonly page: Page,
    lang: Lang = 'uk',
  ) {
    this.t = TEXTS[lang];
  }

  /** Opens a path of the admin tree by a full page load. */
  async open(path: string): Promise<void> {
    await this.page.goto(path);
  }

  /** The level-1 heading «Вхід для вчителя». */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1, name: this.t.heading });
  }

  /** The field «Логін». */
  username(): Locator {
    return this.page.getByLabel(this.t.username);
  }

  /** The field «Пароль». */
  password(): Locator {
    return this.page.getByLabel(this.t.password);
  }

  /** The button «Увійти». */
  submit(): Locator {
    return this.page.getByRole('button', { name: this.t.submit });
  }

  /** The live region that carries the error text. */
  status(): Locator {
    return this.page.getByRole('status');
  }

  /** Types the credentials and presses «Увійти». */
  async signIn(username: string, password: string): Promise<void> {
    await this.username().fill(username);
    await this.password().fill(password);
    await this.submit().click();
  }
}
