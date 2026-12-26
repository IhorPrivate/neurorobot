import { expect, type Locator, type Page, test } from '@playwright/test';

import { LANGS, withLang, type Lang } from '../../support/language';

/*
 * Row T62 of the feature 14 test plan: the three tables of the teacher's leaderboard page fit the
 * page at laptop sizes with 20 pupils and 20-character names. Layout needs a real browser; REST and
 * STOMP are stubbed (the SPA alone, as e2e/tests/screen/fit.spec.ts does).
 */

const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e91';
const PUPILS = 20;
const SIZES = [
  { width: 1366, height: 768 },
  { width: 1280, height: 720 },
] as const;

const AVATAR = { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' };
// 20 of the widest letter: the longest name a pupil may have, so the cells are as wide as they get.
const alias = (n: number): string => `${'W'.repeat(18)}${String(n).padStart(2, '0')}`;
const robot = (n: number): string => `${'W'.repeat(19)}${String(n % 10)}`;
const places = Array.from({ length: PUPILS }, (_v, i) => i + 1);

const SESSION = {
  id: SESSION_ID,
  code: 'ABC234',
  status: 'ACTIVE',
  stage: 2,
  paused: false,
  pauseMessage: null,
  version: 9,
  worldKey: 'robotics',
  worldVersion: '1.0.0',
  startedAt: '2030-01-01T09:00:00Z',
  endedAt: null,
  expiresAt: '2030-01-01T12:00:00Z',
  elapsedMs: 600_000,
  effectiveElapsedMs: 600_000,
  serverTime: '2030-01-01T09:10:00Z',
};

const ENTRY = { participantId: '', alias: '', robotName: '', avatar: AVATAR };

const DASHBOARD = {
  session: SESSION,
  joinUrl: 'https://neurorobot.example.org/player/join?code=ABC234',
  world: {
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    title: 'Робот-лабіринт',
    description: '',
    type: 'GRID_NAVIGATION',
    observations: [],
    actions: [],
    levels: [],
    scoring: {},
    strategies: [],
    weightStep: 0.05,
    cta: null,
  },
  timer: { plannedDurationMs: 1_800_000, elapsedMs: 600_000, effectiveElapsedMs: 600_000, pauseTotalMs: 0, remainingMs: 1_200_000 },
  participants: [],
  leaderboard: {
    sessionId: SESSION_ID,
    version: 9,
    final: false,
    preliminary: true,
    stage: 2,
    generatedAt: '2030-01-01T09:10:00Z',
    overall: places.map((p) => ({ ...ENTRY, position: p, participantId: `p${String(p)}`, alias: alias(p), robotName: robot(p), currentStage: 2, completedStages: 1, overallScore: 100 - p, stageScores: [] })),
    quality: places.map((p) => ({ ...ENTRY, position: p, participantId: `p${String(p)}`, alias: alias(p), robotName: robot(p), value: 95 - p })),
    speed: places.map((p) => ({ ...ENTRY, position: p, participantId: `p${String(p)}`, alias: alias(p), robotName: robot(p), value: 90 - p })),
  },
  analytics: {
    participantCount: PUPILS, onlineCount: PUPILS, readyCount: 0, waitingCount: 0, stage1SuccessCount: 0, stage2SuccessCount: 0, stageSuccessCounts: [0, 0],
    attemptsTotal: 0, attemptsSuccessful: 0, collisionsTotal: 0, dangerousDecisionsTotal: 0, otherMistakesTotal: 0, trainingJobsCompleted: 0,
    strategyCounts: { EXPLORER: 0, CAUTIOUS: 0, REWARD_SEEKER: 0 },
  },
  serverTime: '2030-01-01T09:10:00Z',
};

/** Stubs `/api/v1/**` for a logged-in teacher with one active session, and the admin STOMP socket. */
async function stubStack(page: Page, logoutStatus = 200): Promise<void> {
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    if (path.endsWith('/admin/logout')) return route.fulfill({ status: logoutStatus, contentType: 'application/json', body: '{}' });
    const send = (body: unknown): Promise<void> => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    if (path.endsWith('/admin/me')) return send({ adminId: '11111111-1111-4111-8111-111111111111', username: 'teacher', sessionExpiresAt: '2030-01-01T18:00:00Z' });
    if (path.endsWith('/admin/sessions')) return send({ items: [{ session: SESSION, worldTitle: 'Робот-лабіринт', createdAt: '2030-01-01T08:00:00Z' }] });
    if (path.endsWith('/dashboard')) return send(DASHBOARD);
    if (path.endsWith('/admin/worlds')) return send({ items: [] });
    return send({});
  });
  await page.routeWebSocket(/\/ws\?/, (ws) => {
    ws.onMessage((message) => {
      if (String(message).startsWith('CONNECT')) ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
    });
  });
}

const table = (page: Page, name: RegExp): Locator => page.getByRole('table', { name });

/** What the teacher's pages say in each language (`adminBoardTexts`, `uiTexts`, `adminTexts` of the dictionaries). */
const TEXTS: Readonly<Record<Lang, { heading: string; overall: RegExp; quality: RegExp; speed: RegExp; logout: string }>> = {
  uk: { heading: 'Рейтинг заняття', overall: /Загальний рейтинг/, quality: /Якість/, speed: /Швидкість/, logout: 'Вийти' },
  en: { heading: 'Lesson rankings', overall: /Overall/, quality: /Quality/, speed: /Speed/, logout: 'Log out' },
};

test.describe('admin leaderboard fit', { tag: '@page' }, () => {
  test.skip(({ isMobile }) => isMobile, 'laptop sizes run in the desktop project');

  for (const lang of LANGS) {
    const T = TEXTS[lang];
    /** English cases carry ` [en]` at the end of their titles; the Ukrainian titles stay as they were. */
    const sfx = lang === 'en' ? ' [en]' : '';

    for (const size of SIZES) {
      test.describe(`${String(size.width)}x${String(size.height)}`, () => {
        test.use({ viewport: size });

        test(`T62 the three tables fit the page: no sideways scroll, each inside its column, last score cell in the viewport${sfx}`, async ({ page }) => {
          await test.step('open the leaderboard page of 20 pupils', async () => {
            await stubStack(page);
            await page.goto(withLang('/admin/leaderboard', lang));
            await expect(page.getByRole('heading', { level: 1, name: T.heading })).toBeVisible();
            await expect(table(page, T.speed).locator('tbody tr')).toHaveCount(PUPILS);
          });

          await test.step('the page and main do not scroll sideways', async () => {
            const over = await page.evaluate(() => {
              const main = document.querySelector('main');
              return {
                main: main === null ? -1 : main.scrollWidth - main.clientWidth,
                page: document.documentElement.scrollWidth - window.innerWidth,
              };
            });
            expect(over.main).toBeLessThanOrEqual(0);
            expect(over.page).toBeLessThanOrEqual(0);
          });

          await test.step('each table lies inside the viewport and does not overlap its neighbour', async () => {
            const boxes = [];
            for (const name of [T.overall, T.quality, T.speed]) {
              const box = await table(page, name).boundingBox();
              expect(box, `${String(name)} has a box`).not.toBeNull();
              if (box !== null) boxes.push(box);
            }
            for (const [i, box] of boxes.entries()) {
              expect(box.x).toBeGreaterThanOrEqual(-0.5);
              expect(box.x + box.width).toBeLessThanOrEqual(size.width + 0.5);
              const next = boxes[i + 1];
              if (next !== undefined) expect(box.x + box.width).toBeLessThanOrEqual(next.x + 0.5);
            }
          });

          await test.step('place and score cells are not cut', async () => {
            const cut = await page.evaluate(() =>
              [...document.querySelectorAll('table')].flatMap((t) =>
                [...t.querySelectorAll('tr')].flatMap((r) => [r.firstElementChild, r.lastElementChild]),
              ).filter((cell) => cell !== null && cell.scrollWidth > cell.clientWidth + 0.5).length,
            );
            expect(cut).toBe(0);
            const score = table(page, T.speed).locator('tbody tr').last().locator('td').last();
            const box = await score.boundingBox();
            expect(box).not.toBeNull();
            if (box !== null) expect(box.x + box.width).toBeLessThanOrEqual(size.width + 0.5);
          });
        });
      });
    }
  }
});

/*
 * Row FT-8 of the frontend follow-ups test plan (FF-4): the logout-error region of the header stays in
 * the accessibility tree while empty, adds no height, and shows its text after a failed logout.
 */
test.describe('admin header logout region', { tag: '@page' }, () => {
  test.skip(({ isMobile }) => isMobile, 'laptop sizes run in the desktop project');

  for (const lang of LANGS) {
    const T = TEXTS[lang];
    /** English cases carry ` [en]` at the end of their titles; the Ukrainian titles stay as they were. */
    const sfx = lang === 'en' ? ' [en]' : '';

    for (const size of SIZES) {
      test.describe(`${String(size.width)}x${String(size.height)}`, () => {
        test.use({ viewport: size });

        // Red when the region is `display: none` while empty (it leaves the accessibility tree).
        test(`FT-8 the empty status region is in the accessibility tree and adds no height; a failed logout shows its text${sfx}`, async ({ page }) => {
          await stubStack(page, 500);
          await page.goto(withLang('/admin', lang));
          const logout = page.getByRole('button', { name: T.logout });
          await expect(logout).toBeVisible();
          const header = logout.locator('..');
          const region = header.getByRole('status');

          await test.step('empty: counted by the default (hidden-excluding) locator, height as without it', async () => {
            await expect(region).toHaveCount(1);
            await expect(region).toBeEmpty();
            const heights = await header.evaluate((node) => {
              const withRegion = node.getBoundingClientRect().height;
              const span = node.querySelector('[role="status"]');
              span?.remove();
              return { withRegion, without: node.getBoundingClientRect().height };
            });
            expect(heights.withRegion).toBe(heights.without);
          });

          await test.step('a logout answered 500 shows the text in that region', async () => {
            await page.reload();
            await expect(logout).toBeVisible();
            await logout.click();
            await expect(header.getByRole('status')).toHaveText(/\S/);
          });
        });
      });
    }
  }
});
