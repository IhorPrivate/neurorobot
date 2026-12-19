import { expect, test } from '@playwright/test';

import { AdminLoginPage } from '../../pages/AdminLoginPage';

const WRONG_PASSWORD_TEXT = 'Неправильний логін або пароль';
// The login limit is 5 per minute per address: one attempt per run, with a user that does not exist.
const UNKNOWN_USER = 'no-such-teacher';
const PASSWORD = 'not-the-password-1';

const problem = (status: number, code: string, title: string): string =>
  JSON.stringify({ type: `urn:neurorobot:problem:${code.toLowerCase().replaceAll('_', '-')}`, title, status, code });

test.describe('admin login against the stack', { tag: '@stack' }, () => {
  test('/admin without a login ends on the login page with its heading and both fields', async ({ page }) => {
    const login = new AdminLoginPage(page);

    await test.step('open /admin by a full page load', async () => {
      await login.open('/admin');
    });

    await test.step('land on the login page', async () => {
      await expect(page).toHaveURL(/\/admin\/login$/);
      await expect(login.heading()).toBeVisible();
      await expect(login.username()).toBeVisible();
      await expect(login.password()).toBeVisible();
    });
  });

  test('a wrong password shows the error text', async ({ page }) => {
    const login = new AdminLoginPage(page);

    await test.step('open the login page', async () => {
      await login.open('/admin/login');
      await expect(login.heading()).toBeVisible();
    });
    await test.step('sign in once with a user that does not exist', async () => {
      await login.signIn(UNKNOWN_USER, PASSWORD);
    });
    await test.step('see the error and stay on the page', async () => {
      await expect(login.status()).toHaveText(WRONG_PASSWORD_TEXT);
      await expect(page).toHaveURL(/\/admin\/login$/);
    });
  });
});

// The same two cases with the three API calls answered by the page, so that the SPA alone can be
// checked (the Vite dev server, `--grep @page`); the stack job runs the cases above.
test.describe('admin login with a stubbed API', { tag: '@page' }, () => {
  test.beforeEach(async ({ page }) => {
    await page.route('**/api/v1/csrf', (route) =>
      route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ token: 't', headerName: 'X-XSRF-TOKEN', cookieName: 'XSRF-TOKEN' }) }),
    );
    await page.route('**/api/v1/admin/me', (route) =>
      route.fulfill({ status: 401, contentType: 'application/problem+json', body: problem(401, 'UNAUTHENTICATED', 'Unauthenticated') }),
    );
    await page.route('**/api/v1/admin/login', (route) =>
      route.fulfill({ status: 401, contentType: 'application/problem+json', body: problem(401, 'INVALID_CREDENTIALS', 'Invalid credentials') }),
    );
  });

  test('/admin ends on the login page with its heading and both fields', async ({ page }) => {
    const login = new AdminLoginPage(page);

    await login.open('/admin');

    await expect(page).toHaveURL(/\/admin\/login$/);
    await expect(login.heading()).toBeVisible();
    await expect(login.username()).toBeVisible();
    await expect(login.password()).toBeVisible();
  });

  test('a wrong password shows the error text', async ({ page }) => {
    const login = new AdminLoginPage(page);

    await login.open('/admin/login');
    await login.signIn(UNKNOWN_USER, PASSWORD);

    await expect(login.status()).toHaveText(WRONG_PASSWORD_TEXT);
  });
});
