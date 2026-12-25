import { readFileSync } from 'node:fs';

import { expect, type Page, test } from '@playwright/test';

import { settleAnimations, WIDE_FONT_CSS } from '../../support/guide';
import { LANGS, type Lang, withLang } from '../../support/language';
import { expectInside, expectNoOverlap, expectNoSideScroll } from '../../support/layout';

/*
 * Feature 28: the play page `/player/play` at levels 3 to 5 on phones, no backend (`vite preview`). Rows P01-P05 of
 * plans/feature-28-player-levels/test-plan.md. The scenes come from docs/contracts/robotics-world-v1.md; the texts are copied from
 * frontend/src/constants (this project never imports from frontend/).
 */

const SIZES = [
  { width: 360, height: 640 },
  { width: 390, height: 844 },
] as const;

const TEXTS = {
  uk: {
    /** `STAGE_TITLES` */
    titles: ['Архітектор', 'Тренер', 'Навігатор', 'Слідопит', 'Мандрівник'],
    /** `SHELL_TEXTS.HEADER.LEVEL` */
    level: (title: string): string => `Рівень: ${title}`,
    /** `UI_TEXTS.MAP.*` */
    wall: 'Стіна',
    hazard: 'Небезпечна зона',
    goalZone: 'Зона датчиків фінішу',
    switcher: 'Карти рівня',
    scored: 'Залікова',
    practice: 'Навчальна 1',
    /** `ARCHITECT_TEXTS.ATTEMPT.START` */
    start: /^Запустити залік/,
    /** `SHELL_TEXTS.FINAL.STAGE_SCORE` */
    stageScore: (title: string): string => `${title}: результат`,
    /** `TRAINER_TEXTS.LAB.HEADING`, `TRAINING.START` and `PLAYER_TAB_LABELS.brain` */
    lab: 'Ручне налаштування ваг',
    train: 'Почати навчання',
    brain: 'Мозок',
    /** `WORLD_TEXTS.robotics.items['train.starter'].title`; en is the server's */
    starter: 'Стартове навчання',
  },
  en: {
    titles: ['Architect', 'Trainer', 'Navigator', 'Pathfinder', 'Traveller'],
    level: (title: string): string => `Level: ${title}`,
    wall: 'Wall',
    hazard: 'Danger zone',
    goalZone: 'Finish sensor zone',
    switcher: 'Maps of the level',
    scored: 'Scored',
    practice: 'Practice 1',
    start: /^Start scored run/,
    stageScore: (title: string): string => `${title}: result`,
    lab: 'Set the weights by hand',
    train: 'Start training',
    brain: 'Brain',
    starter: 'Starter training',
  },
} as const;

interface Cell {
  x: number;
  y: number;
}

const CONTRACT = readFileSync(new URL('../../../docs/contracts/robotics-world-v1.md', import.meta.url), 'utf8');

/** One scene from the `/`-joined rows of a digest string: `#` wall, `!` hazard, `*` bonus, `S` start heading E, `G` goal. */
function sceneOf(joined: string) {
  const rows = joined.split('/');
  const cells = (glyph: string): Cell[] => rows.flatMap((row, y) => row.split('').flatMap((c, x) => (c === glyph ? [{ x, y }] : [])));
  return {
    width: rows[0]?.length ?? 0,
    height: rows.length,
    rows,
    start: { ...(cells('S')[0] ?? { x: 0, y: 0 }), heading: 'E' },
    goal: cells('G')[0] ?? { x: 0, y: 0 },
    walls: cells('#'),
    hazards: cells('!'),
    bonuses: cells('*').map((cell, i) => ({ id: `b${String(i + 1)}`, ...cell })),
  };
}

function sceneOfLevel(stageNo: number) {
  const parts = (CONTRACT.split('\n').find((line) => line.startsWith(`robotics|1.1.0|${String(stageNo)}|`)) ?? '').split('|');
  const range = parts.find((part) => part.startsWith('range-'));
  const practice = parts.find((part) => part.startsWith('practice-'));
  return {
    ...sceneOf(parts[4] ?? ''),
    ...(range === undefined ? {} : { goalSensorRange: Number(range.slice('range-'.length)) }),
    ...(practice === undefined ? {} : { practiceScenes: practice.slice('practice-'.length).split('~').map(sceneOf) }),
  };
}

interface Manifest {
  observations: Record<string, unknown>[];
  actions: Record<string, unknown>[];
  levels: { stageNo: number; name: string; tickLimit: number; allowedArchitectures: number[][]; allowedStrategies: string[] }[];
  strategies: { strategy: string; title: string; description: string }[];
  upgrades: ({ key: string; stages: number[] } & Record<string, unknown>)[];
  scoringPolicy: Record<string, number>;
}
const MANIFEST = JSON.parse(CONTRACT.split('```json')[1]?.split('```')[0] ?? '{}') as Manifest;

const NOW = '2030-01-01T09:00:00Z';
const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e92';
const PARTICIPANT_ID = '44444444-4444-4444-8444-444444444444';
const OBSERVATIONS = ['wall_ahead', 'goal_ahead', 'goal_left', 'goal_right'];
const ACTIONS = ['MOVE_FORWARD', 'MOVE_LEFT', 'MOVE_RIGHT'];
const OK = { allowed: true, reason: null };

const MODEL = {
  id: '11111111-1111-4111-8111-111111111111',
  revision: 1,
  parentModelId: null,
  sourceModelId: null,
  stageNo: 1,
  origin: 'INITIAL',
  architecture: { schemaVersion: 1, observationKeys: OBSERVATIONS, actionKeys: ACTIONS, layers: [{ kind: 'INPUT', units: 4, activation: 'LINEAR' }, { kind: 'OUTPUT', units: 3, activation: 'LINEAR' }] },
  parameters: { schemaVersion: 1, weights: [{ rows: 3, cols: 4, values: [-0.5, 0.6, 0, 0, 0.1, 0, 0.5, 0, 0.1, 0, 0, 0.5] }], biases: [[0.1, 0, 0]] },
  sha256: '0'.repeat(64),
  createdAt: NOW,
};

/** The snapshot of a pupil at `stage`: ACTIVE, or FINISHED after five levels (stage 6). */
function snapshot(stage: number, status: 'ACTIVE' | 'FINISHED' = 'ACTIVE') {
  const finished = status === 'FINISHED';
  return {
    participantId: PARTICIPANT_ID,
    sessionId: SESSION_ID,
    version: 1,
    session: { id: SESSION_ID, code: 'ABCD23', status, stage, paused: false, pauseMessage: null, version: 1, worldKey: 'robotics', worldVersion: '1.1.0', startedAt: NOW, endedAt: finished ? NOW : null, expiresAt: '2030-01-01T12:00:00Z', elapsedMs: 0, effectiveElapsedMs: 0, serverTime: NOW },
    participant: { participantId: PARTICIPANT_ID, alias: 'Anna', robotName: 'Robik', avatar: { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' }, status: 'PLAYING', online: true, joinedAt: NOW, lastSeenAt: NOW },
    stage,
    attemptsUsed: 0,
    stages: [1, 2, 3, 4, 5].map((n) => ({ stageNo: n, status: n < stage ? 'CLOSED' : n === stage ? 'OPEN' : 'LOCKED', attemptsUsed: 0, maxAttempts: 3, unlockedAt: n <= stage ? NOW : null, closedAt: null })),
    walletBalance: 140,
    currentModel: MODEL,
    activeAttempt: null,
    activeTraining: null,
    lastTraining: null,
    ownedUpgradeKeys: [],
    scores: finished
      ? { stages: [1, 2, 3, 4, 5].map((n) => ({ stageNo: n, attemptId: `a${String(n)}`, attemptNo: 1, quality: 100, speed: 100, combined: 100, simulatedTicks: 16 })), overallScore: 100, finalStanding: { participantCount: 30, overallPosition: 12, qualityPosition: 13, speedPosition: 14 } }
      : { stages: [], overallScore: 0, finalStanding: null },
    permissions: { canEditArchitecture: OK, canEditWeights: OK, canTrain: OK, canBuy: OK, canStartAttempt: OK },
    world: {
      worldKey: 'robotics',
      worldVersion: '1.1.0',
      title: 'Robotics',
      description: '',
      type: 'GRID_NAVIGATION',
      observations: MANIFEST.observations,
      actions: MANIFEST.actions,
      levels: MANIFEST.levels.map((level) => ({
        stageNo: level.stageNo,
        name: level.name,
        maxAttempts: 3,
        tickLimit: level.tickLimit,
        tickIntervalMs: 300,
        baseObservationKeys: OBSERVATIONS,
        allowedArchitectures: level.allowedArchitectures.map((hiddenLayerSizes) => ({ hiddenLayerSizes })),
        weightsEditable: level.stageNo > 1,
        allowedStrategies: level.allowedStrategies,
        theoreticalMinTicks: 16,
        scene: sceneOfLevel(level.stageNo),
      })),
      scoring: MANIFEST.scoringPolicy,
      strategies: MANIFEST.strategies.map(({ strategy, title, description }) => ({ strategy, title, description })),
      weightStep: 0.05,
      cta: null,
    },
    serverTime: NOW,
  };
}

/** Stubs the API and the STOMP socket of a pupil with the given snapshot. */
async function stubPlay(page: Page, body: ReturnType<typeof snapshot>): Promise<void> {
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    let answer: unknown = {};
    if (path.endsWith('/player/me/snapshot')) answer = body;
    else if (path.endsWith('/player/attempts')) answer = { items: [] };
    else if (path.endsWith('/player/shop')) {
      const items = MANIFEST.upgrades.filter((u) => u.stages.includes(body.stage)).map((u) => ({ ...u, purchasedAtStage: 0, available: true, unavailableReason: null }));
      answer = { stage: body.stage, walletBalance: body.walletBalance, items };
    } else if (path.endsWith('/player/model/versions')) answer = { items: [{ ...MODEL, hiddenLayerSizes: [], observationKeys: OBSERVATIONS, current: true }] };
    else if (path.endsWith('/player/wallet/transactions')) answer = { balance: body.walletBalance, transactions: [] };
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(answer) });
  });
  await page.routeWebSocket(/\/ws\?/, (ws) => {
    ws.onMessage((message) => {
      if (String(message).startsWith('CONNECT')) ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
    });
  });
}

/** Opens the play page in `lang`, optionally with the wide font, and waits for the header. */
async function open(page: Page, lang: Lang, wide: boolean): Promise<void> {
  await page.goto(withLang('/player/play', lang));
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Robik');
  if (wide) await page.addStyleTag({ content: WIDE_FONT_CSS });
  await settleAnimations(page);
}

/** Neither the page nor `main`, which scrolls by itself, scrolls sideways. */
async function expectNothingSideways(page: Page): Promise<void> {
  await expectNoSideScroll(page);
  expect(await page.getByRole('main').evaluate((main) => main.scrollWidth - main.clientWidth), 'horizontal overflow of main in pixels').toBeLessThanOrEqual(0);
}

/** Level 4 on the map tab: the level line, the 11 x 8 map with its walls and zone, no side scroll, the start button on screen. */
async function expectLevelFour(page: Page, lang: Lang): Promise<void> {
  const t = TEXTS[lang];
  const map = page.locator('figure > svg');
  await map.scrollIntoViewIfNeeded();
  await expectInside(page, map);
  await expect(page.getByLabel(t.wall, { exact: true })).toHaveCount(20);
  const zone = page.getByLabel(t.goalZone, { exact: true });
  await expect(zone).toBeVisible();
  const boxes = await page.evaluate(() => {
    const svg = document.querySelector('figure > svg')?.getBoundingClientRect();
    const path = document.querySelector('[data-zone="goal-sensors"]')?.getBoundingClientRect();
    if (svg === undefined || path === undefined) return null;
    return {
      ratioOff: Math.abs(svg.width - (svg.height * 11) / 8) <= 1,
      zoneInside: path.left >= svg.left && path.top >= svg.top && path.right <= svg.right && path.bottom <= svg.bottom,
    };
  });
  expect(boxes).toEqual({ ratioOff: true, zoneInside: true });
  await expectNothingSideways(page);
  await expectInside(page, page.getByRole('button', { name: t.start }));
}

for (const size of SIZES) {
  const label = `${String(size.width)}x${String(size.height)}`;

  test.describe(`levels 3 to 5 at ${label}`, { tag: '@page' }, () => {
    test.use({ viewport: size, hasTouch: true, isMobile: true });

    // Red when the map of 11 columns is wider than the phone (a fixed `min-width` on the svg) or the zone is not drawn.
    test(`P01 ${label}: level 4 names the level, fits the 11 x 8 map with 20 walls and the zone, and keeps the start button on screen, in uk and en`, async ({ page }) => {
      await stubPlay(page, snapshot(4));
      for (const lang of LANGS) {
        await test.step(lang, async () => {
          await open(page, lang, false);
          await expect(page.getByText(TEXTS[lang].level(TEXTS[lang].titles[3]), { exact: true })).toBeVisible();
          await expectLevelFour(page, lang);
        });
      }
    });

    // Red when a wider font cuts the level line or the hint, or widens the page.
    test(`P02 ${label}: level 4 with a wide font forced keeps the same facts, and the level line and the hint are not cut, in uk and en`, async ({ page }) => {
      await stubPlay(page, snapshot(4));
      for (const lang of LANGS) {
        await test.step(lang, async () => {
          await open(page, lang, true);
          await expectLevelFour(page, lang);
          const t = TEXTS[lang];
          for (const target of [page.getByText(t.level(t.titles[3]), { exact: true }), page.getByTestId('level-hint')]) {
            expect(await target.evaluate((element) => element.scrollWidth - element.clientWidth)).toBeLessThanOrEqual(0);
          }
        });
      }
    });

    // Red when the switcher does not wrap, its buttons are under 44 px, or a tap does not change the map.
    test(`P03 ${label}: level 5 has three 44 px switcher buttons on screen without overlap; a tap shows practice map 1 with its note, the scored one again, in uk and en, default and wide font`, async ({ page }) => {
      test.setTimeout(60_000);
      await stubPlay(page, snapshot(5));
      for (const lang of LANGS) {
        for (const wide of [false, true]) {
          await test.step(`${lang}${wide ? ' wide font' : ''}`, async () => {
            const t = TEXTS[lang];
            await open(page, lang, wide);
            const buttons = page.getByRole('group', { name: t.switcher }).getByRole('button');
            await expect(buttons).toHaveCount(3);
            await buttons.first().scrollIntoViewIfNeeded();
            for (let i = 0; i < 3; i += 1) {
              await expectInside(page, buttons.nth(i));
              expect((await buttons.nth(i).boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(44);
              const lines = await buttons.nth(i).evaluate((button) => {
                const range = document.createRange();
                range.selectNodeContents(button);
                return range.getClientRects().length;
              });
              expect(lines, `lines of the label of button ${String(i)}`).toBe(1);
              for (let j = i + 1; j < 3; j += 1) await expectNoOverlap(buttons.nth(i), buttons.nth(j));
            }
            await expectNothingSideways(page);
            const hazards = page.getByLabel(t.hazard, { exact: true });
            await page.getByRole('button', { name: t.practice, exact: true }).tap();
            await expect(hazards).toHaveCount(4);
            await expect(page.getByTestId('map-note')).toBeVisible();
            await page.getByRole('button', { name: t.scored, exact: true }).tap();
            await expect(hazards).toHaveCount(3);
            await expect(page.getByTestId('map-note')).toHaveCount(0);
          });
        }
      }
    });
  });
}

test.describe('the final screen after five levels at 360x640', { tag: '@page' }, () => {
  test.use({ viewport: SIZES[0], hasTouch: true, isMobile: true });

  // Red when the three badges of a row do not wrap on the smallest phone, or a row is missing.
  test('P04 five level headings, the last reachable by scrolling, no side scroll and no overlapping badges, wide font, in uk and en', async ({ page }) => {
    await stubPlay(page, snapshot(6, 'FINISHED'));
    for (const lang of LANGS) {
      await test.step(lang, async () => {
        const t = TEXTS[lang];
        await open(page, lang, true);
        const headings = t.titles.map((title) => page.getByRole('heading', { name: t.stageScore(title), exact: true }));
        for (const heading of headings) await expect(heading).toHaveCount(1);
        const last = headings[4] ?? page.getByRole('heading');
        await last.scrollIntoViewIfNeeded();
        await expectInside(page, last);
        await expectNothingSideways(page);
        for (const heading of headings) {
          const badges = page.getByRole('listitem').filter({ has: heading }).locator('div > span');
          await expect(badges).toHaveCount(3);
          await expectNoOverlap(badges.nth(0), badges.nth(1));
          await expectNoOverlap(badges.nth(1), badges.nth(2));
          await expectNoOverlap(badges.nth(0), badges.nth(2));
        }
      });
    }
  });
});

test.describe('the Brain tab of level 3 at 360x640', { tag: '@page' }, () => {
  test.use({ viewport: SIZES[0], hasTouch: true, isMobile: true });

  // Red when the levels 3 to 5 lose the trainer page: the Brain tab would show the Architect's panel.
  test('P05 the weight lab, the free starter pack chosen and the training start on screen, in uk and en', async ({ page }) => {
    await stubPlay(page, snapshot(3));
    for (const lang of LANGS) {
      await test.step(lang, async () => {
        const t = TEXTS[lang];
        await open(page, lang, false);
        await page.getByRole('tab', { name: t.brain }).tap();
        await expect(page.getByRole('heading', { name: t.lab })).toBeVisible();
        await expect(page.getByRole('radio', { name: new RegExp(`^${t.starter}`) })).toBeChecked();
        const train = page.getByRole('button', { name: t.train });
        await expect(train).toBeEnabled();
        await train.scrollIntoViewIfNeeded();
        await expectInside(page, train);
      });
    }
  });
});
