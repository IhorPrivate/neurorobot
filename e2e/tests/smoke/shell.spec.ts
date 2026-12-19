import { expect, test } from '@playwright/test';

import { SpaPage } from '../../pages/SpaPage';

// What the web server owes the SPA, whichever feature owns the pages.
test.describe('SPA shell', { tag: '@page' }, () => {
  test('an address outside the role trees shows the not-found page', async ({ page }) => {
    const spa = new SpaPage(page);

    await spa.open('/nowhere');

    await expect(page.getByRole('heading', { name: 'Сторінку не знайдено' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Приєднатися до заняття' })).toHaveAttribute('href', '/player/join');
  });

  test('the page loads without a script error or a missing static file', async ({ page }) => {
    // API calls are not judged here: a page of a later feature may rightly get a 401
    const staticTypes = new Set(['document', 'script', 'stylesheet', 'font', 'image']);
    const problems: string[] = [];
    page.on('pageerror', (error) => problems.push(`page error: ${error.message}`));
    page.on('requestfailed', (request) => {
      if (staticTypes.has(request.resourceType())) problems.push(`request failed: ${request.url()}`);
    });
    page.on('response', (response) => {
      if (response.status() >= 400 && staticTypes.has(response.request().resourceType())) {
        problems.push(`${response.status()}: ${response.url()}`);
      }
    });
    const spa = new SpaPage(page);

    await spa.open('/player/join');
    await expect(spa.main()).toBeVisible();

    expect(problems).toEqual([]);
  });
});

// A property of the web server of the stack (nginx), not of the Vite dev server.
test.describe('static files of the stack', { tag: '@stack' }, () => {
  test('a missing hashed asset is a 404, not the SPA page', async ({ request }) => {
    const response = await request.get('/assets/no-such-file.js');

    expect(response.status()).toBe(404);
  });
});
