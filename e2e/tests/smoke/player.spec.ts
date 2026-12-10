import { expect, test } from '@playwright/test';

import { SpaPage } from '../../pages/SpaPage';

// Skeleton state: the player pages are placeholders. feature/13-player-app replaces these cases
// with its own when it builds the pages (this file is that feature's to change).
test.describe('player tree', { tag: '@page' }, () => {
  test('/ redirects to the join page', async ({ page }) => {
    const spa = new SpaPage(page);

    await spa.open('/');

    await expect(page).toHaveURL(/\/player\/join$/);
    await expect(spa.heading()).toHaveText('Join a session');
  });

  test('/player/join renders its placeholder after a full page load', async ({ page }) => {
    const spa = new SpaPage(page);

    const response = await spa.open('/player/join?code=ABCD23');

    expect(response?.status()).toBe(200);
    await expect(page).toHaveTitle('NeuroRobot');
    await expect(spa.heading()).toHaveText('Join a session');
    await expect(spa.main()).toContainText('feature/13-player-app');
  });
});
