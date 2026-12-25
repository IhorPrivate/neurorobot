import { expect, type Locator, type Page, test } from '@playwright/test';

import { AdminHomePage } from '../../pages/AdminHomePage';
import { settleAnimations, WIDE_FONT_CSS } from '../../support/guide';
import { LANGS, withLang, type Lang } from '../../support/language';
import { expectInside, expectNoOverlap, expectNoSideScroll } from '../../support/layout';

/*
 * Rows P04 to P06 of the feature 29 test plan: the teacher's panel of a five-stage lesson. REST and STOMP are stubbed
 * (the SPA alone, as fit.spec.ts does). The server sends the level names in English; the pages translate them.
 */

const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e91';
const PUPILS = 20;
const ELAPSED_MS = 35 * 60_000;
const PLANNED_MS = 30 * 60_000;
const LEVEL_NAMES = ['Architect', 'Trainer', 'Navigator', 'Pathfinder', 'Traveller'];
const AVATAR = { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' };
const FONTS = ['default', 'DejaVu Sans'] as const;

/** What the teacher's home page says (`adminTexts` and `adminBoardTexts` of the dictionaries). */
interface Texts {
  controls: string; // CONTROLS.GROUP
  pause: string; // CONTROLS.PAUSE
  unlockStage: RegExp; // the start of CONTROLS.UNLOCK
  unlock5: string; // CONTROLS.UNLOCK(5, name of level 5)
  finish: string; // CONTROLS.FINISH
  cancel: string; // CONTROLS.CANCEL
  timer: string; // TIMER.GROUP
  elapsed: string; // TIMER.ELAPSED
  remaining: RegExp; // TIMER.REMAINING and TIMER.OVER
  analytics: string; // ANALYTICS.TITLE
  passed: (stageNo: number) => string; // ANALYTICS.STAGE_SUCCESS
  participants: string; // TABLE.TITLE
  stageColumn: string; // TABLE.COLUMN_STAGE
  level5: string; // the level name of stage 5 (`worldTexts`; English is the server's)
  alias: (n: number) => string;
}
const TEXTS: Readonly<Record<Lang, Texts>> = {
  uk: {
    controls: 'Керування заняттям',
    pause: 'Пауза для всіх',
    unlockStage: /^Відкрити етап/,
    unlock5: 'Відкрити етап 5 — Мандрівник',
    finish: 'Завершити заняття',
    cancel: 'Скасувати заняття',
    timer: 'Час заняття',
    elapsed: 'Минуло',
    remaining: /Залишилося|Час вичерпано/,
    analytics: 'Аналітика',
    passed: (n) => `Пройшли етап ${String(n)}`,
    participants: 'Учасники',
    stageColumn: 'Етап',
    level5: 'Мандрівник',
    alias: (n) => `Надто довга назва ${String(n).padStart(2, '0')}`,
  },
  en: {
    controls: 'Lesson controls',
    pause: 'Pause for everyone',
    unlockStage: /^Open stage/,
    unlock5: 'Open stage 5 — Traveller',
    finish: 'Finish lesson',
    cancel: 'Cancel lesson',
    timer: 'Lesson time',
    elapsed: 'Elapsed',
    remaining: /Remaining|Time is up/,
    analytics: 'Analytics',
    passed: (n) => `Passed stage ${String(n)}`,
    participants: 'Participants',
    stageColumn: 'Stage',
    level5: 'Traveller',
    alias: (n) => `Overlong nickname ${String(n).padStart(2, '0')}`,
  },
};

interface Scene {
  stage: number;
  elapsedMs: number;
  pupils: number;
}

/** Stubs `/api/v1/**` and the admin STOMP socket for a logged-in teacher with one active five-stage session, and opens `/admin`. */
async function openHome(page: Page, scene: Scene, lang: Lang): Promise<void> {
  const { stage, elapsedMs, pupils } = scene;
  const session = {
    id: SESSION_ID,
    code: 'ABC234',
    status: 'ACTIVE',
    stage,
    paused: false,
    pauseMessage: null,
    version: 9,
    worldKey: 'robotics',
    worldVersion: '1.1.0',
    startedAt: '2030-01-01T09:00:00Z',
    endedAt: null,
    expiresAt: '2030-01-01T12:00:00Z',
    elapsedMs,
    effectiveElapsedMs: elapsedMs,
    serverTime: '2030-01-01T09:35:00Z',
  };
  const participants = Array.from({ length: pupils }, (_v, i) => ({
    participant: {
      participantId: `p${String(i + 1)}`,
      alias: TEXTS[lang].alias(i + 1),
      robotName: `Robot ${String(i + 1)}`,
      avatar: AVATAR,
      status: 'PLAYING',
      online: true,
      joinedAt: '2030-01-01T09:00:00Z',
      lastSeenAt: null,
    },
    stage,
    stages: [{ stageNo: stage, status: 'OPEN', attemptsUsed: 1, maxAttempts: 3, unlockedAt: null, closedAt: null }],
    walletBalance: 10,
    currentModelId: `m${String(i + 1)}`,
    currentModelRevision: 1,
    hiddenLayerSizes: [3],
    activeAttemptId: null,
    activeTrainingJobId: null,
    lastStrategy: null,
    stageScores: [],
    overallScore: 0,
  }));
  const dashboard = {
    session,
    joinUrl: 'https://neurorobot.example.org/player/join?code=ABC234',
    world: {
      worldKey: 'robotics',
      worldVersion: '1.1.0',
      title: 'Robotics',
      description: '',
      type: 'GRID_NAVIGATION',
      observations: [],
      actions: [],
      levels: LEVEL_NAMES.map((name, i) => ({ stageNo: i + 1, name, scene: null, maxAttempts: 3 })),
      scoring: {},
      strategies: [],
      weightStep: 0.05,
      cta: null,
    },
    timer: { plannedDurationMs: PLANNED_MS, elapsedMs, effectiveElapsedMs: elapsedMs, pauseTotalMs: 0, remainingMs: Math.max(0, PLANNED_MS - elapsedMs) },
    participants,
    leaderboard: { sessionId: SESSION_ID, version: 9, final: false, preliminary: true, stage, generatedAt: '2030-01-01T09:35:00Z', overall: [], quality: [], speed: [] },
    analytics: {
      participantCount: pupils, onlineCount: pupils, readyCount: 0, waitingCount: 0, stage1SuccessCount: 0, stage2SuccessCount: 0,
      stageSuccessCounts: [0, 0, 0, 0, 0],
      attemptsTotal: 0, attemptsSuccessful: 0, collisionsTotal: 0, dangerousDecisionsTotal: 0, otherMistakesTotal: 0, trainingJobsCompleted: 0,
      strategyCounts: { EXPLORER: 0, CAUTIOUS: 0, REWARD_SEEKER: 0 },
    },
    serverTime: '2030-01-01T09:35:00Z',
  };
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    const send = (body: unknown): Promise<void> => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    if (path.endsWith('/admin/me')) return send({ adminId: '11111111-1111-4111-8111-111111111111', username: 'teacher', sessionExpiresAt: '2030-01-01T18:00:00Z' });
    if (path.endsWith('/admin/sessions')) return send({ items: [{ session, worldTitle: 'Robotics', createdAt: '2030-01-01T08:00:00Z' }] });
    if (path.endsWith('/dashboard')) return send(dashboard);
    if (path.endsWith('/admin/worlds')) return send({ items: [] });
    return send({});
  });
  await page.routeWebSocket(/\/ws\?/, (ws) => {
    ws.onMessage((message) => {
      if (String(message).startsWith('CONNECT')) ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
    });
  });
  await page.goto(withLang('/admin', lang));
}

const controls = (page: Page, lang: Lang): Locator => page.getByRole('region', { name: TEXTS[lang].controls });
const timer = (page: Page, lang: Lang): Locator => page.getByRole('region', { name: TEXTS[lang].timer });
const passedRows = (page: Page, lang: Lang): Locator =>
  page.getByRole('region', { name: TEXTS[lang].analytics }).getByText(new RegExp(`^${TEXTS[lang].passed(1).replace('1', '\\d')}$`));

test.describe('admin panel of the five stages', { tag: '@page' }, () => {
  test.skip(({ isMobile }) => isMobile, 'projector sizes run in the desktop project');

  test.describe('1024x768', () => {
    test.use({ viewport: { width: 1024, height: 768 } });

    for (const lang of LANGS) {
      const T = TEXTS[lang];
      const sfx = lang === 'en' ? ' [en]' : '';

      for (const font of FONTS) {
        // Red when the buttons stop wrapping (`flex-wrap: nowrap`: their labels break inside them), or the plan is still shown above stage 2.
        test(`P04 ${font}: at stage 4 the four buttons fit uncut, no remaining time, four stage rows${sfx}`, async ({ page }) => {
          await openHome(page, { stage: 4, elapsedMs: ELAPSED_MS, pupils: PUPILS }, lang);
          const group = controls(page, lang);
          const buttons = [T.pause, T.unlock5, T.finish, T.cancel].map((name) => group.getByRole('button', { name, exact: true }));
          await expect(group.getByRole('button', { name: T.unlock5, exact: true })).toBeEnabled();
          if (font !== 'default') await page.addStyleTag({ content: WIDE_FONT_CSS });
          await settleAnimations(page);

          await test.step('buttons inside the viewport, apart and uncut', async () => {
            await expect(group.getByRole('button')).toHaveCount(4);
            await group.scrollIntoViewIfNeeded();
            for (const [i, button] of buttons.entries()) {
              await expectInside(page, button);
              for (const other of buttons.slice(i + 1)) await expectNoOverlap(button, other);
              const fits = await button.evaluate((node) => {
                const style = getComputedStyle(node);
                const oneLine = node.clientHeight < 2 * parseFloat(style.lineHeight) + parseFloat(style.paddingTop) + parseFloat(style.paddingBottom);
                return { x: node.scrollWidth <= node.clientWidth, y: node.scrollHeight <= node.clientHeight, oneLine };
              });
              expect(fits).toEqual({ x: true, y: true, oneLine: true });
            }
          });

          await test.step('elapsed time only, and one row per stage run', async () => {
            await expect(timer(page, lang).getByRole('paragraph').filter({ hasText: T.elapsed })).toHaveText(new RegExp(`${T.elapsed} 35:\\d\\d`));
            await expect(timer(page, lang).getByText(T.remaining)).toHaveCount(0);
            await expect(passedRows(page, lang)).toHaveText([1, 2, 3, 4].map((n) => T.passed(n)));
            await expectNoSideScroll(page);
          });
        });
      }

      // Red when the unlock is offered at the last stage, or the table cuts the stage name.
      test(`P05 at stage 5 there is no unlock, finish works and the table names stage 5 uncut${sfx}`, async ({ page }) => {
        await openHome(page, { stage: 5, elapsedMs: ELAPSED_MS, pupils: PUPILS }, lang);
        const group = controls(page, lang);
        const table = page.getByRole('table', { name: T.participants });
        await expect(table.locator('tbody tr')).toHaveCount(PUPILS);
        await expect(group.getByRole('button', { name: T.finish })).toBeEnabled();
        await expect(group.getByRole('button', { name: T.unlockStage })).toHaveCount(0);
        // An unlock without a next level would have an empty name: count the buttons too (pause, finish, cancel).
        await expect(group.getByRole('button')).toHaveCount(3);
        await settleAnimations(page);

        const facts = await table.evaluate((node, column) => {
          const heads = [...node.querySelectorAll('thead th')].map((th) => th.textContent);
          const at = heads.indexOf(column);
          const cells = [...node.querySelectorAll('tr > *')];
          return {
            stages: [...new Set([...node.querySelectorAll('tbody tr')].map((row) => row.children[at]?.textContent))],
            cut: cells.filter((c) => c.scrollWidth > c.clientWidth || c.scrollHeight > c.clientHeight).length,
          };
        }, T.stageColumn);
        expect(facts).toEqual({ stages: [T.level5], cut: 0 });
      });
    }
  });

  test.describe('1366x768', () => {
    test.use({ viewport: { width: 1366, height: 768 } });

    // Red when the Ukrainian button no longer reads «Відкрити етап 2», which the acceptance page object looks for.
    test('P06 at stage 1 the page object finds the unlock, the dialog, the remaining time and one stage row', async ({ page }) => {
      await openHome(page, { stage: 1, elapsedMs: 600_000, pupils: 2 }, 'uk');
      const home = new AdminHomePage(page);

      await home.unlock().click();
      await expect(home.confirmDialog('Відкрити етап 2?')).toBeVisible();
      await expect(home.remaining()).toBeVisible();
      await expect(passedRows(page, 'uk')).toHaveText([TEXTS.uk.passed(1)]);
    });
  });
});
