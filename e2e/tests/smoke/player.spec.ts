import { expect, test } from '@playwright/test';

import { SpaPage } from '../../pages/SpaPage';

// The pages of feature 13 (the texts are the contract with the pupil; this project never imports from frontend/).
test.describe('player tree', { tag: '@page' }, () => {
  test('/ redirects to the join page', async ({ page }) => {
    const spa = new SpaPage(page);

    await spa.open('/');

    await expect(page).toHaveURL(/\/player\/join$/);
    await expect(spa.heading()).toHaveText('Вход в игру');
  });

  test('/player/join renders the form with the code of the link after a full page load', async ({ page }) => {
    const spa = new SpaPage(page);

    const response = await spa.open('/player/join?code=ABCD23');

    expect(response?.status()).toBe(200);
    await expect(page).toHaveTitle('NeuroRobot');
    await expect(spa.heading()).toHaveText('Вход в игру');
    await expect(page.getByLabel('Код занятия')).toHaveValue('ABCD23');
    await expect(page.getByText('Не пиши настоящее имя и фамилию — придумай игровой ник.')).toBeVisible();
  });
});

// Needs the backend behind the same origin: its 401 for the snapshot sends a pupil without a cookie to the join page.
test.describe('player session guard', { tag: '@stack' }, () => {
  test('/player/play without a cookie lands on the join page', async ({ page }) => {
    const spa = new SpaPage(page);

    await spa.open('/player/play');

    await expect(page).toHaveURL(/\/player\/join$/);
    await expect(spa.heading()).toHaveText('Вход в игру');
  });
});
