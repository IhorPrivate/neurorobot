import { expect, test } from '@playwright/test';

import { SpaPage } from '../../pages/SpaPage';

const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';

// Skeleton state: the screen page is a placeholder. feature/15-screen-app replaces these cases
// with its own when it builds the page (this file is that feature's to change).
test.describe('screen tree', { tag: '@page' }, () => {
  test('/screen/{sessionId} renders its placeholder after a full page load', async ({ page }) => {
    const spa = new SpaPage(page);

    const response = await spa.open(`/screen/${SESSION_ID}#token=not-a-real-token`);

    expect(response?.status()).toBe(200);
    await expect(spa.heading()).toHaveText('NeuroRobot');
    await expect(spa.main()).toContainText('feature/15-screen-app');
  });
});
