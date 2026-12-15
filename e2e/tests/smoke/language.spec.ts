import { expect, type Page, type Route, test } from '@playwright/test';

import { ScreenPage } from '../../pages/ScreenPage';
import { SpaPage } from '../../pages/SpaPage';

/*
 * Row E03 of the feature 19 test plan: the page chooses its language from the address or from the stored choice, and the
 * switch is on the pupil's join page and the teacher's login page and never on the projector. The backend is stubbed.
 */

const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';
const TOKEN = 'T0kenAbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-';

const LOBBY = {
  session: {
    id: SESSION_ID,
    code: 'ABC234',
    status: 'LOBBY',
    stage: 0,
    paused: false,
    pauseMessage: null,
    version: 1,
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    startedAt: null,
    endedAt: null,
    expiresAt: '2030-01-01T12:00:00Z',
    elapsedMs: 0,
    effectiveElapsedMs: 0,
    serverTime: '2030-01-01T09:00:00Z',
  },
  joinUrl: 'http://localhost/player/join?code=ABC234',
  worldTitle: 'Robotics',
  participantCount: 3,
};

function problem(route: Route, status: number, code: string): Promise<void> {
  const body = { type: 'urn:neurorobot:problem:x', title: code, status, code };
  return route.fulfill({ status, contentType: 'application/problem+json', body: JSON.stringify(body) });
}

/** Stubs `/api/v1/**`: no teacher session, a lobby for the projector. */
async function stubApi(page: Page): Promise<void> {
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    const json = (body: unknown): Promise<void> => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    if (path.endsWith('/csrf') || path.endsWith('/access')) return json({});
    if (path.endsWith('/session')) return json(LOBBY);
    if (path.endsWith('/admin/me')) return problem(route, 401, 'UNAUTHENTICATED');
    if (path.endsWith('/leaderboard')) return problem(route, 501, 'INTERNAL_ERROR');
    return route.abort();
  });
}

test.describe('language switch', { tag: '@page' }, () => {
  // Red when applyLanguage stores nothing: the plain /player/join after the click opens in Ukrainian.
  test('E03 the join page follows the address and the stored choice; the switch is on the login page and not on the projector', async ({ page }) => {
    await stubApi(page);
    const spa = new SpaPage(page);
    const html = page.locator('html');
    const languageSwitch = page.getByTestId('language-switch');

    await test.step('/player/join is Ukrainian by default', async () => {
      await spa.open('/player/join');
      await expect(spa.heading()).toHaveText('Вхід у гру');
      await expect(html).toHaveAttribute('lang', 'uk');
      await expect(languageSwitch).toBeVisible();
    });

    await test.step('«English» switches the page and puts lang=en in the address', async () => {
      await languageSwitch.getByRole('button', { name: 'English' }).click();
      await expect(page).toHaveURL(/[?&]lang=en(&|#|$)/);
      await expect(spa.heading()).toHaveText('Join the game');
      await expect(html).toHaveAttribute('lang', 'en');
      await expect(languageSwitch.getByRole('button', { name: 'English' })).toHaveAttribute('aria-pressed', 'true');
    });

    await test.step('the plain address opens in English again: the choice is stored', async () => {
      await spa.open('/player/join');
      await expect(spa.heading()).toHaveText('Join the game');
      await expect(html).toHaveAttribute('lang', 'en');
    });

    await test.step('?lang=uk wins over the stored choice and is stored in turn', async () => {
      await spa.open('/player/join?lang=uk');
      await expect(spa.heading()).toHaveText('Вхід у гру');
      await expect(html).toHaveAttribute('lang', 'uk');
      await spa.open('/player/join');
      await expect(spa.heading()).toHaveText('Вхід у гру');
      await expect(html).toHaveAttribute('lang', 'uk');
    });

    await test.step('the teacher\'s login page has the switch', async () => {
      await spa.open('/admin/login');
      await expect(languageSwitch).toBeVisible();
      await expect(languageSwitch.getByRole('button', { name: 'Українська' })).toHaveAttribute('aria-pressed', 'true');
    });

    await test.step('the projector page has none', async () => {
      const screen = new ScreenPage(page);
      await screen.open(SESSION_ID, TOKEN);
      await expect(screen.qrCode()).toBeVisible();
      await expect(languageSwitch).toHaveCount(0);
    });
  });
});
