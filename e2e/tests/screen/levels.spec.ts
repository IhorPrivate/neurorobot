import { expect, type Locator, type Page, test } from '@playwright/test';

import { ScreenPage } from '../../pages/ScreenPage';
import { settleAnimations, WIDE_FONT_CSS } from '../../support/guide';
import { LANGS, type Lang } from '../../support/language';
import { expectInside, expectMainFits, expectNoOverlap, expectTableFits } from '../../support/layout';

/*
 * Rows P01 to P03 of the feature 29 test plan: the projector's header of the five stages and of the final, at 1024x768.
 * REST and STOMP are stubbed (the SPA alone, as fit.spec.ts does).
 */

const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';
const TOKEN = 'T0kenAbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-';
const PUPILS = 20;
const AVATAR = { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' };
const FONTS = ['default', 'DejaVu Sans'] as const;

interface Texts {
  /** `SCREEN_TEXTS.STAGES[3]` and `[5]` */
  stage3: string;
  stage5: string;
  /** `SCREEN_TEXTS.FINAL(levels)` */
  final: (levels: number) => string;
  /** `SCREEN_TEXTS.PAGE(k, n)` */
  pageOf: (k: number, n: number) => string;
  /** `SCREEN_TEXTS.WINNERS` */
  winners: string;
  worldTitle: string;
  alias: (n: number) => string;
  robot: (n: number) => string;
}
const TEXTS: Readonly<Record<Lang, Texts>> = {
  uk: {
    stage3: 'Етап 3 — Навігатор',
    stage5: 'Етап 5 — Мандрівник',
    final: (levels) => `Фінал · етапів: ${String(levels)}`,
    pageOf: (k, n) => `Сторінка ${String(k)} з ${String(n)}`,
    winners: 'Переможці',
    worldTitle: 'Робот-лабіринт',
    alias: (n) => `Надто довга назва ${String(n).padStart(2, '0')}`,
    robot: (n) => `Робот-дослідницький${String(n % 10)}`,
  },
  en: {
    stage3: 'Stage 3 — Navigator',
    stage5: 'Stage 5 — Traveller',
    final: (levels) => `Final · stages: ${String(levels)}`,
    pageOf: (k, n) => `Page ${String(k)} of ${String(n)}`,
    winners: 'Winners',
    worldTitle: 'Robot maze',
    alias: (n) => `Overlong nickname ${String(n).padStart(2, '0')}`,
    robot: (n) => `Explorer-robot-name${String(n % 10)}`,
  },
};

const places = (count: number): number[] => Array.from({ length: count }, (_v, i) => i + 1);

function board(lang: Lang, final: boolean, stage: number): object {
  const { alias, robot } = TEXTS[lang];
  const entry = (p: number): object => ({ position: p, participantId: `p${String(p)}`, alias: alias(p), robotName: robot(p), avatar: AVATAR });
  return {
    sessionId: SESSION_ID,
    version: 9,
    final,
    preliminary: !final,
    stage,
    generatedAt: '2030-01-01T09:00:00Z',
    overall: places(PUPILS).map((p) => ({ ...entry(p), currentStage: stage, completedStages: 2, overallScore: 100 - p, stageScores: [] })),
    quality: places(8).map((p) => ({ ...entry(p), value: 90 - p })),
    speed: places(8).map((p) => ({ ...entry(p), value: 88 - p })),
  };
}

interface Scene {
  status: 'ACTIVE' | 'FINISHED';
  stage: number;
}

/** Stubs `/api/v1/**` and the STOMP socket and opens the projector. */
async function openScene(page: Page, scene: Scene, lang: Lang): Promise<ScreenPage> {
  const session = {
    id: SESSION_ID,
    code: 'ABC234',
    status: scene.status,
    stage: scene.stage,
    paused: false,
    pauseMessage: null,
    version: 9,
    worldKey: 'robotics',
    worldVersion: '1.1.0',
    startedAt: null,
    endedAt: null,
    expiresAt: '2030-01-01T12:00:00Z',
    elapsedMs: 0,
    effectiveElapsedMs: 0,
    serverTime: '2030-01-01T09:00:00Z',
  };
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    const send = (body: unknown): Promise<void> => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    if (path.endsWith('/session')) {
      return send({ session, joinUrl: 'https://neurorobot.example.org/player/join?code=ABC234', worldTitle: TEXTS[lang].worldTitle, participantCount: PUPILS });
    }
    if (path.endsWith('/leaderboard')) return send(board(lang, scene.status === 'FINISHED', scene.stage));
    return send({});
  });
  await page.routeWebSocket(/\/ws\?/, (ws) => {
    ws.onMessage((message) => {
      if (String(message).startsWith('CONNECT')) ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
    });
  });
  const screen = new ScreenPage(page, lang);
  await screen.open(SESSION_ID, TOKEN, lang);
  return screen;
}

/** Page 1 of the final: the podium in one row, the three tables and the page label, all inside. */
async function expectFinalFits(page: Page, screen: ScreenPage, lang: Lang): Promise<void> {
  const winners: Locator = page.getByRole('heading', { name: TEXTS[lang].winners }).locator('..').getByRole('listitem');
  await expect(winners).toHaveCount(3);
  await settleAnimations(page);
  const tops: number[] = [];
  for (let i = 0; i < 3; i += 1) {
    await expectInside(page, winners.nth(i));
    tops.push(Math.round((await winners.nth(i).boundingBox())?.y ?? -1));
  }
  expect(new Set(tops).size, 'the podium is one row').toBe(1);
  await expectMainFits(page);
  await expectTableFits(page, screen.overallTable(), 5);
  await expectTableFits(page, screen.qualityTable(), 5);
  await expectTableFits(page, screen.speedTable(), 5);
  await expectInside(page, screen.text(TEXTS[lang].pageOf(1, 4)));
}

test.describe('projector header of the five stages', { tag: '@page' }, () => {
  test.skip(({ isMobile }) => isMobile, 'projector sizes run in the desktop project');
  test.use({ viewport: { width: 1024, height: 768 } });

  for (const lang of LANGS) {
    const T = TEXTS[lang];
    const sfx = lang === 'en' ? ' [en]' : '';

    for (const font of FONTS) {
      // Red when the header stops wrapping (`flex-wrap: nowrap`).
      test(`P01 ${font}: stage 5 header with title, world, label and code inside, the table fits${sfx}`, async ({ page }) => {
        const screen = await openScene(page, { status: 'ACTIVE', stage: 5 }, lang);
        await expect(screen.text(T.stage5)).toBeVisible();
        if (font !== 'default') await page.addStyleTag({ content: WIDE_FONT_CSS });
        await settleAnimations(page);

        const code = screen.joinCode('ABC234');
        for (const part of [screen.title(), screen.text(T.worldTitle), screen.text(T.stage5), code]) await expectInside(page, part);
        await expectNoOverlap(screen.text(T.stage5), code.locator('..'));
        await expectMainFits(page);
        await expectTableFits(page, screen.overallTable(), 10);
      });

      // Red when a finished session shows a stage label instead of the final one.
      test(`P02 ${font}: the final header of five stages; podium and tables fit${sfx}`, async ({ page }) => {
        const screen = await openScene(page, { status: 'FINISHED', stage: 6 }, lang);
        await expect(screen.text(T.final(5))).toBeVisible();
        if (font !== 'default') await page.addStyleTag({ content: WIDE_FONT_CSS });

        await expectInside(page, screen.text(T.final(5)));
        await expectFinalFits(page, screen, lang);
      });
    }
  }

  // Red when the number of levels run is off (`stage - 2`), or stage 3 reads as the final.
  test('P03 the final names the levels run; stage 3 while active is a stage, not a final', async ({ page }) => {
    const T = TEXTS.uk;
    await test.step('finished at stage 2 and 4', async () => {
      for (const [stage, levels] of [[2, 1], [4, 3]] as const) {
        const screen = await openScene(page, { status: 'FINISHED', stage }, 'uk');
        await expect(screen.text(T.final(levels))).toBeVisible();
        await page.unrouteAll();
        // The next projector has the same address: leave the page, or only the fragment would be followed.
        await page.goto('about:blank');
      }
    });

    await test.step('active at stage 3', async () => {
      const screen = await openScene(page, { status: 'ACTIVE', stage: 3 }, 'uk');
      await expect(screen.text(T.stage3)).toBeVisible();
      await expect(page.getByText(/^Фінал/)).toHaveCount(0);
    });
  });
});
