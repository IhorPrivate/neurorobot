import { expect, type Page, type Route, test } from '@playwright/test';

import { ScreenPage } from '../../pages/ScreenPage';

const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';
const TOKEN = 'T0kenAbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-';

const TOKEN_INVALID =
  'Посилання для проєктора недійсне: вчитель міг видати нове. Відкрийте актуальне посилання в панелі вчителя.';
const NOT_CONNECTED = 'Екран не підключено або посилання застаріло. Відкрийте актуальне посилання для проєктора в панелі вчителя.';

/** What the stubbed backend answers: a body per route, or a problem. */
interface Stub {
  access: { status: number; code?: string };
  session: { status: number; code?: string; body?: unknown };
  leaderboard: { status: number; code?: string };
}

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
  worldTitle: 'Робот-лабіринт',
  participantCount: 3,
};

function answer(route: Route, reply: { status: number; code?: string; body?: unknown }): Promise<void> {
  if (reply.code === undefined) {
    return route.fulfill({ status: reply.status, contentType: 'application/json', body: JSON.stringify(reply.body ?? {}) });
  }
  const problem = { type: 'urn:neurorobot:problem:x', title: reply.code, status: reply.status, code: reply.code };
  return route.fulfill({ status: reply.status, contentType: 'application/problem+json', body: JSON.stringify(problem) });
}

/** Stubs every `/api/v1/**` call; the real backend is not needed for the page tests. */
async function stubApi(page: Page, stub: Stub): Promise<void> {
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    if (path.endsWith('/csrf')) return answer(route, { status: 200 });
    if (path.endsWith('/access')) return answer(route, stub.access);
    if (path.endsWith('/session')) return answer(route, stub.session);
    if (path.endsWith('/leaderboard')) return answer(route, stub.leaderboard);
    return route.abort();
  });
}

test.describe('screen tree', { tag: '@page' }, () => {
  test('T40a a refused token leaves the address bar, shows the invalid-link text and never the token', async ({ page }) => {
    await stubApi(page, {
      access: { status: 401, code: 'SCREEN_TOKEN_INVALID' },
      session: { status: 401, code: 'UNAUTHENTICATED' },
      leaderboard: { status: 401, code: 'UNAUTHENTICATED' },
    });
    const screen = new ScreenPage(page);

    await screen.open(SESSION_ID, TOKEN);

    await expect(screen.text(TOKEN_INVALID)).toBeVisible();
    await expect(screen.title()).toBeVisible();
    expect(page.url()).not.toContain('#');
    expect(page.url()).not.toContain(TOKEN);
    await expect(screen.body()).not.toContainText(TOKEN);
  });

  test('T40b an accepted token shows the lobby with QR code, code and head count while the board is not built', async ({ page }) => {
    await stubApi(page, {
      access: { status: 200 },
      session: { status: 200, body: LOBBY },
      leaderboard: { status: 501, code: 'INTERNAL_ERROR' },
    });
    const screen = new ScreenPage(page);

    await screen.open(SESSION_ID, TOKEN);

    await expect(screen.qrCode()).toBeVisible();
    await expect(screen.text('ABC234')).toBeVisible();
    await expect(screen.text('Підключилися: 3')).toBeVisible();
    expect(page.url()).not.toContain('#');
  });

  test('T40c a reload without the token and without a cookie shows the not-connected text', async ({ page }) => {
    await stubApi(page, {
      access: { status: 401, code: 'SCREEN_TOKEN_INVALID' },
      session: { status: 401, code: 'UNAUTHENTICATED' },
      leaderboard: { status: 401, code: 'UNAUTHENTICATED' },
    });
    const screen = new ScreenPage(page);

    await screen.open(SESSION_ID);

    await expect(screen.text(NOT_CONNECTED)).toBeVisible();
    await expect(screen.title()).toBeVisible();
  });
});
