import type { Locator, Page } from '@playwright/test';

/**
 * The teacher's login page: locators and intents only, no assertions.
 * The texts are copied here because `e2e/` never imports from `frontend/src`.
 */
export class AdminLoginPage {
  constructor(private readonly page: Page) {}

  /** Opens a path of the admin tree by a full page load. */
  async open(path: string): Promise<void> {
    await this.page.goto(path);
  }

  /** The level-1 heading «Вход для преподавателя». */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1, name: 'Вход для преподавателя' });
  }

  /** The field «Логин». */
  username(): Locator {
    return this.page.getByLabel('Логин');
  }

  /** The field «Пароль». */
  password(): Locator {
    return this.page.getByLabel('Пароль');
  }

  /** The button «Войти». */
  submit(): Locator {
    return this.page.getByRole('button', { name: 'Войти' });
  }

  /** The live region that carries the error text. */
  status(): Locator {
    return this.page.getByRole('status');
  }

  /** Types the credentials and presses «Войти». */
  async signIn(username: string, password: string): Promise<void> {
    await this.username().fill(username);
    await this.password().fill(password);
    await this.submit().click();
  }
}
