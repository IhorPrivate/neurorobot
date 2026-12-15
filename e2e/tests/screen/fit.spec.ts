import { expect, type Locator, type Page, test } from '@playwright/test';

import { ScreenPage } from '../../pages/ScreenPage';

/*
 * Rows T49 to T53 of the feature 15 test plan: every view of the projector fits the viewport,
 * from 1024x768 (4:3) to 2560x1440, with 20 pupils and 20-character names. Layout needs a real browser.
 * The projector sizes run in the desktop project (a phone viewport is not a projector).
 */

const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';
const TOKEN = 'T0kenAbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-';
const PUPILS = 20;
const SIZES = [
  { width: 1024, height: 768 },
  { width: 1400, height: 1050 },
  { width: 1280, height: 720 },
  { width: 1366, height: 768 },
  { width: 1920, height: 1080 },
  { width: 2560, height: 1440 },
] as const;
const PAUSE_MESSAGE = 'Смотрим на доску: разбираем пример';

const AVATAR = { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' };
const alias = (n: number): string => `Очень длинное имя ${String(n).padStart(2, '0')}`;
const robot = (n: number): string => `Робот-исследователь${String(n % 10)}`;
const places = (count: number): number[] => Array.from({ length: count }, (_v, i) => i + 1);

/**
 * The board of 20 pupils; `tied` puts the first six at places 1, 1, 2, 2, 3, 3. With `successful` only
 * that many pupils have a successful stage; the rest share the next place with a score of 0 (FF-5).
 */
function board(final: boolean, tied: boolean, successful: number = PUPILS): object {
  const row = (p: number): object => ({
    position: p > successful ? Math.max(successful, 0) + 1 : tied && p <= 6 ? Math.ceil(p / 2) : p,
    participantId: `p${String(p)}`,
    alias: alias(p),
    robotName: robot(p),
    avatar: AVATAR,
    currentStage: 3,
    completedStages: p > successful ? 0 : 2,
    overallScore: p > successful ? 0 : 100 - p,
    stageScores: [],
  });
  const nomination = (p: number): object => ({
    position: p,
    participantId: `p${String(p)}`,
    alias: alias(p),
    robotName: robot(p),
    avatar: AVATAR,
    value: 90 - p,
  });
  return {
    sessionId: SESSION_ID,
    version: 9,
    final,
    preliminary: !final,
    stage: 3,
    generatedAt: '2030-01-01T09:00:00Z',
    overall: places(PUPILS).map(row),
    quality: places(8).map(nomination),
    speed: places(8).map(nomination),
  };
}

type Phase = 'LOBBY' | 'ACTIVE' | 'FINISHED';

function screenSession(status: Phase, paused = false): object {
  return {
    session: {
      id: SESSION_ID,
      code: 'ABC234',
      status,
      stage: status === 'LOBBY' ? 0 : status === 'ACTIVE' ? 2 : 3,
      paused,
      pauseMessage: paused ? PAUSE_MESSAGE : null,
      version: 9,
      worldKey: 'robotics',
      worldVersion: '1.0.0',
      startedAt: null,
      endedAt: null,
      expiresAt: '2030-01-01T12:00:00Z',
      elapsedMs: 0,
      effectiveElapsedMs: 0,
      serverTime: '2030-01-01T09:00:00Z',
    },
    joinUrl: 'https://neurorobot.example.org/player/join?code=ABC234',
    worldTitle: 'Робот-лабиринт',
    participantCount: PUPILS,
  };
}

interface Scene {
  status: Phase;
  paused?: boolean;
  tied?: boolean;
  /** Pupils with a successful stage (all by default). */
  successful?: number;
  /** False: the socket is not stubbed and is refused, so the banner `Подключаемся…` shows. */
  socket?: boolean;
  /** `token`: opens with `#token=` and the access call answers `SCREEN_TOKEN_INVALID`; `cookie`: opens without a fragment and the session call answers `UNAUTHENTICATED` (both 401). */
  refuse?: 'token' | 'cookie';
}

/** Stubs `/api/v1/**` (and, unless refused, the STOMP socket) and opens the projector with a fake clock. */
async function openScene(page: Page, scene: Scene): Promise<ScreenPage> {
  const final = scene.status === 'FINISHED';
  await page.clock.install();
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    const send = (body: unknown): Promise<void> =>
      route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    const refuse = (code: string): Promise<void> => {
      const problem = { type: 'urn:neurorobot:problem:x', title: code, status: 401, code };
      return route.fulfill({ status: 401, contentType: 'application/problem+json', body: JSON.stringify(problem) });
    };
    if (scene.refuse === 'token' && path.endsWith('/access')) return refuse('SCREEN_TOKEN_INVALID');
    if (scene.refuse === 'cookie' && path.endsWith('/session')) return refuse('UNAUTHENTICATED');
    if (path.endsWith('/session')) return send(screenSession(scene.status, scene.paused));
    if (path.endsWith('/leaderboard')) return send(board(final, scene.tied === true, scene.successful));
    return send({});
  });
  if (scene.socket !== false) {
    await page.routeWebSocket(/\/ws\?/, (ws) => {
      ws.onMessage((message) => {
        if (String(message).startsWith('CONNECT')) ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
      });
    });
  }
  const screen = new ScreenPage(page);
  await screen.open(SESSION_ID, scene.refuse === 'cookie' ? undefined : TOKEN);
  return screen;
}

/** Whether the element lies completely inside the viewport. */
async function expectInside(page: Page, target: Locator): Promise<void> {
  const box = await target.boundingBox();
  const viewport = page.viewportSize();
  expect(box, 'element has a box').not.toBeNull();
  expect(viewport).not.toBeNull();
  if (box === null || viewport === null) return;
  expect(box.x).toBeGreaterThanOrEqual(-0.5);
  expect(box.y).toBeGreaterThanOrEqual(-0.5);
  expect(box.x + box.width).toBeLessThanOrEqual(viewport.width + 0.5);
  expect(box.y + box.height).toBeLessThanOrEqual(viewport.height + 0.5);
}

/** The computed layout: root font size, the columns of `main` (none: empty) and the height of the first overall row. */
interface LayoutFacts {
  rem: number;
  columns: number[];
  rowHeight: number;
}

function layoutFacts(page: Page): Promise<LayoutFacts> {
  return page.evaluate(() => {
    const columns = getComputedStyle(document.querySelector('main') ?? document.body).gridTemplateColumns;
    const row = document.querySelector('table tbody tr');
    return {
      rem: parseFloat(getComputedStyle(document.documentElement).fontSize),
      columns: columns === 'none' ? [] : columns.split(' ').map(parseFloat),
      rowHeight: row?.getBoundingClientRect().height ?? -1,
    };
  });
}

/** `main` neither scrolls nor clips, in both directions. */
async function expectMainFits(page: Page): Promise<void> {
  const over = await page.getByRole('main').evaluate((main) => ({
    y: main.scrollHeight - main.clientHeight,
    x: main.scrollWidth - main.clientWidth,
  }));
  expect(over).toEqual({ y: 0, x: 0 });
}

/** What one table shows: row count and heights, caption against header, cut edge cells. */
interface TableFacts {
  caption: string;
  rows: number;
  rowHeights: number[];
  captionAboveHeader: boolean;
  cutEdgeCells: number;
}

function tableFacts(table: Locator): Promise<TableFacts> {
  return table.evaluate((element) => {
    const t = element as HTMLTableElement;
    const rows = [...t.querySelectorAll('tbody tr')];
    const edge = [...t.querySelectorAll('tr')].flatMap((r) => [r.firstElementChild, r.lastElementChild]);
    return {
      caption: t.caption?.firstChild?.textContent ?? '',
      rows: rows.length,
      rowHeights: rows.map((r) => Math.round(r.getBoundingClientRect().height)),
      captionAboveHeader:
        t.caption !== null && t.tHead !== null && t.caption.getBoundingClientRect().bottom <= t.tHead.getBoundingClientRect().top + 0.5,
      cutEdgeCells: edge.filter((cell) => cell !== null && cell.scrollWidth > cell.clientWidth + 0.5).length,
    };
  });
}

/** Every row of a table inside the viewport, on one line, caption above the header, edge cells whole. */
async function expectTableFits(page: Page, table: Locator, rows: number): Promise<void> {
  const facts = await tableFacts(table);
  expect(facts.rows).toBe(rows);
  expect(facts.captionAboveHeader).toBe(true);
  expect(facts.cutEdgeCells).toBe(0);
  expect(new Set(facts.rowHeights).size, 'every row has the height of the first (one line)').toBe(1);
  const body = table.locator('tbody tr');
  for (let i = 0; i < rows; i += 1) await expectInside(page, body.nth(i));
}

const overall = (page: Page): Locator => page.getByRole('table', { name: /Общий рейтинг/ });
const quality = (page: Page): Locator => page.getByRole('table', { name: /Качество/ });
const speed = (page: Page): Locator => page.getByRole('table', { name: /Скорость/ });

/** The three tables of a live or final page, the label and (when paused) the banner, all inside. */
async function expectBoardFits(page: Page, overallRows: number, label: string): Promise<void> {
  await expectMainFits(page);
  await expectTableFits(page, overall(page), overallRows);
  await expectTableFits(page, quality(page), 5);
  await expectTableFits(page, speed(page), 5);
  await expectInside(page, page.getByText(label, { exact: true }));
}

test.describe('projector fit', { tag: '@page' }, () => {
  test.skip(({ isMobile }) => isMobile, 'projector sizes run in the desktop project');

  for (const size of SIZES) {
    test.describe(`${String(size.width)}x${String(size.height)}`, () => {
      test.use({ viewport: size });

      test('T49 the lobby fits: QR code, code, head count and waiting text inside', async ({ page }) => {
        const screen = await openScene(page, { status: 'LOBBY' });

        await expect(screen.qrCode()).toBeVisible();
        await expectMainFits(page);
        await expectInside(page, screen.qrCode());
        for (const text of ['ABC234', 'Подключились: 20', 'Ждём начала занятия']) await expectInside(page, screen.text(text));
      });

      test('T50 the live board fits on page 1 and page 2: 10 + 5 + 5 rows, one line each', async ({ page }) => {
        const screen = await openScene(page, { status: 'ACTIVE' });

        await expect(screen.text('Страница 1 из 2')).toBeVisible();
        await expectBoardFits(page, 10, 'Страница 1 из 2');
        await page.clock.fastForward(10_000);
        await expect(screen.text('Страница 2 из 2')).toBeVisible();
        await expectBoardFits(page, 10, 'Страница 2 из 2');
      });

      // Red when the size gets the phone layout (16 px root, no grid) or the grid, padding or row height move.
      test('F20-01 the live board has the projector sizes: rem, two columns, one-line rows', async ({ page }) => {
        const screen = await openScene(page, { status: 'ACTIVE' });

        await expect(screen.text('Страница 1 из 2')).toBeVisible();
        const facts = await layoutFacts(page);
        const rem = Math.min(size.height / 76, size.width / 120);
        const inner = size.width - 8 * rem;
        expect(facts.rem).toBeCloseTo(rem, 2);
        expect(facts.columns).toHaveLength(2);
        expect(facts.columns[0] ?? -1).toBeCloseTo((inner * 2) / 3, 1);
        expect(facts.columns[1] ?? -1).toBeCloseTo(inner / 3, 1);
        expect(facts.rowHeight).toBeCloseTo(3.75 * rem + 1, 0);
      });

      for (const refuse of ['token', 'cookie'] as const) {
        // Red when the notice leaves projector type (font-size is not 3 x rem) or overflows `main`.
        test(`F20-03 the "${refuse === 'token' ? 'link invalid' : 'not connected'}" notice fits in projector type`, async ({ page }) => {
          const screen = await openScene(page, { status: 'ACTIVE', refuse });
          const notice = refuse === 'token' ? screen.tokenInvalid() : screen.notConnected();

          await expect(notice).toBeVisible();
          await expectMainFits(page);
          await expectInside(page, notice);
          await expectInside(page, screen.title());
          const { rem } = await layoutFacts(page);
          const fontSize = await notice.evaluate((element) => parseFloat(getComputedStyle(element).fontSize));
          expect(fontSize).toBeCloseTo(3 * rem, 1);
        });
      }

      for (const socket of [true, false]) {
        test(`T51 the paused board fits with the pause banner${socket ? '' : ' and the refused-socket banner'}`, async ({ page }) => {
          const screen = await openScene(page, { status: 'ACTIVE', paused: true, socket });

          await expect(screen.text('Пауза')).toBeVisible();
          await expect(screen.text(PAUSE_MESSAGE)).toBeVisible();
          if (!socket) await expect(screen.text('Подключаемся…')).toBeVisible();
          await expectInside(page, screen.text('Пауза'));
          await expectInside(page, screen.text(PAUSE_MESSAGE));
          await expectBoardFits(page, 10, 'Страница 1 из 2');
          await page.clock.fastForward(10_000);
          await expect(screen.text('Страница 2 из 2')).toBeVisible();
          await expectBoardFits(page, 10, 'Страница 2 из 2');
        });
      }

      for (const tied of [false, true]) {
        test(`T52 the final fits on four pages with ${tied ? '6 tied' : '3'} winners in one row`, async ({ page }) => {
          const screen = await openScene(page, { status: 'FINISHED', tied });
          const winners = page.getByRole('list').filter({ has: page.getByRole('listitem') }).first().getByRole('listitem');
          const seen = new Set<string>();

          await expect(screen.text('Победители')).toBeVisible();
          await expect(winners).toHaveCount(tied ? 6 : 3);
          const tops: number[] = [];
          for (let i = 0; i < (tied ? 6 : 3); i += 1) {
            await expectInside(page, winners.nth(i));
            tops.push(Math.round((await winners.nth(i).boundingBox())?.y ?? -1));
          }
          expect(new Set(tops).size, 'the podium is one row').toBe(1);

          for (let k = 1; k <= 4; k += 1) {
            const label = `Страница ${String(k)} из 4`;
            await expect(screen.text(label)).toBeVisible();
            await expectBoardFits(page, 5, label);
            for (const cell of await overall(page).locator('tbody tr td:nth-child(2)').allTextContents()) seen.add(cell);
            await page.clock.fastForward(10_000);
          }
          expect(seen.size).toBe(PUPILS);
        });
      }
    });
  }

  for (const size of SIZES) {
    test.describe(`${String(size.width)}x${String(size.height)} follow-ups`, () => {
      test.use({ viewport: size });

      for (const status of ['ACTIVE', 'FINISHED'] as const) {
        for (const font of ['default', 'DejaVu Sans'] as const) {
          // Red when the robot column of the nominations is shown again: the alias cells lose characters.
          test(`FT-9 ${status} ${font}: no robot column in the quality and speed tables, 20-character aliases uncut, overall keeps «Робот»`, async ({ page }) => {
            const screen = await openScene(page, { status });
            if (font !== 'default') await page.addStyleTag({ content: `* { font-family: "${font}" !important; }` });
            const label = status === 'ACTIVE' ? 'Страница 1 из 2' : 'Страница 1 из 4';
            await expect(screen.text(label)).toBeVisible();

            await expect(overall(page).getByRole('columnheader', { name: 'Робот' })).toHaveCount(1);
            for (const nomination of [quality(page), speed(page)]) {
              await expect(nomination.getByRole('columnheader', { name: 'Робот' })).toHaveCount(0);
              const cut = await nomination.evaluate((element) => {
                const cells = [...element.querySelectorAll('tbody tr td:nth-child(2)')];
                return { count: cells.length, cut: cells.filter((c) => c.scrollWidth > c.clientWidth + 0.5).length, long: cells.every((c) => c.textContent.length === 20) };
              });
              expect(cut).toEqual({ count: 5, cut: 0, long: true });
            }
            await expectBoardFits(page, status === 'ACTIVE' ? 10 : 5, label);
          });
        }
      }

      for (const successful of [0, 1, 2, 3]) {
        // Red when pupils without a success fill the podium (6 cards for 0 and 2) or the empty podium keeps its heading.
        test(`FT-12 the final with ${String(successful)} successful pupils shows ${String(successful)} podium cards and fits`, async ({ page }) => {
          const screen = await openScene(page, { status: 'FINISHED', successful });
          const cards = page.getByRole('heading', { name: 'Победители' }).locator('..').getByRole('listitem');

          await expect(screen.text('Страница 1 из 4')).toBeVisible();
          if (successful === 0) await expect(page.getByRole('heading', { name: 'Победители' })).toHaveCount(0);
          else await expect(cards).toHaveCount(successful);
          await expectBoardFits(page, 5, 'Страница 1 из 4');
        });
      }
    });
  }

  test.describe('1023x768 below the breakpoint', () => {
    test.use({ viewport: { width: 1023, height: 768 } });

    // Red when the breakpoint moves below 1024 px: the root font size and the grid change.
    test('F20-02 one column and 16 px type below 1024 px', async ({ page }) => {
      const screen = await openScene(page, { status: 'ACTIVE' });

      await expect(screen.text('Страница 1 из 2')).toBeVisible();
      const facts = await layoutFacts(page);
      expect(facts.rem).toBe(16);
      expect(facts.columns).toEqual([]);
    });
  });

  test.describe('phone 390x844', () => {
    test.use({ viewport: { width: 390, height: 844 } });

    test('T53 the caption of every table is above its header row', async ({ page }) => {
      const screen = await openScene(page, { status: 'ACTIVE' });

      await expect(screen.text('Страница 1 из 2')).toBeVisible();
      for (const table of [overall(page), quality(page), speed(page)]) {
        expect((await tableFacts(table)).captionAboveHeader).toBe(true);
      }
    });
  });
});
