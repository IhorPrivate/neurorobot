import { expect, test } from '@playwright/test';

import { SpaPage } from '../../pages/SpaPage';

// Skeleton state: the admin pages are placeholders. feature/14-admin-app replaces these cases
// with its own when it builds the pages (this file is that feature's to change).
test.describe('admin tree', { tag: '@page' }, () => {
  test('/admin renders its placeholder after a full page load', async ({ page }) => {
    const spa = new SpaPage(page);

    const response = await spa.open('/admin');

    expect(response?.status()).toBe(200);
    await expect(spa.heading()).toHaveText('Session');
    await expect(spa.main()).toContainText('feature/14-admin-app');
  });

  test('/admin/login renders its placeholder', async ({ page }) => {
    const spa = new SpaPage(page);

    await spa.open('/admin/login');

    await expect(spa.heading()).toHaveText('Teacher login');
  });
});
