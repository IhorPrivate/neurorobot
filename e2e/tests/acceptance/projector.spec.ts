import { REF_DIRECT, REF_HAZARD, TURNING, type ReferenceModel } from '../../fixtures/models';
import { PupilApi } from '../../fixtures/pupil';
import { expect, test } from '../../fixtures/roles';
import type { LeaderboardView } from '../../fixtures/types';
import { AdminBoardPage } from '../../pages/AdminBoardPage';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { ScreenPage } from '../../pages/ScreenPage';
import { expectInside, expectMainFits, expectNoSideScroll, expectTableFits } from '../../support/layout';
import { countSockets } from '../../support/net';
import { expectStable, POLL, WAIT } from '../../support/poll';
import { measure } from '../../support/timing';

/*
 * Rows A38-1 to A38-4 of the feature 16 test plan: the projector on the real stack (live updates,
 * fit with 20 pupils and 20-character names, token rotation and the bare link in the browser that
 * holds the teacher's cookie). Scores in the UI have one decimal and a comma: 47 is «47,0».
 */

/** The item at `index`; arrays are indexed under `noUncheckedIndexedAccess`. */
function at<T>(items: readonly T[], index: number): T {
  const item = items[index];
  if (item === undefined) throw new Error(`no item at index ${String(index)}`);
  return item;
}

/** A score as the UI writes it. */
function shown(value: number): string {
  return value.toFixed(1).replace('.', ',');
}

/** The path, query and fragment of a link the panel shows (its host is the stack's public one; the query carries `lang`). */
function pathOf(href: string | null): string {
  if (href === null) throw new Error('the link has no href');
  const url = new URL(href);
  return `${url.pathname}${url.search}${url.hash}`;
}

test.describe('A38-1 the projector is live', () => {
  test.use({ sessionStage: 2, pupilNames: { list: [{ alias: 'Аня' }, { alias: 'Борис' }] } });

  // Red when LeaderboardPublisher publishes only after joins: the row of a settled run shows its score late or never.
  test(
    'A38-1 a settled run, a joining pupil and a better run appear on the projector within the budget',
    { tag: ['@stack', '@acceptance', '@p38'] },
    async ({ projector, pupilApis, teacherApi, session, playwright, baseURL }) => {
      await projector.setViewportSize({ width: 1920, height: 1080 });
      const screen = new ScreenPage(projector);
      const anya = at(pupilApis, 0);
      const boris = at(pupilApis, 1);
      const joined: PupilApi[] = [];
      try {
        await test.step('the board is on screen', async () => {
          await expect(screen.overallTable()).toBeVisible();
          await anya.prepare(REF_DIRECT);
          await boris.prepare(REF_HAZARD);
        });

        await test.step('Аня settles REF_DIRECT: her row shows 47,0 within the budget', async () => {
          const attempt = await anya.runAttempt();
          expect(attempt.combinedScore).toBeCloseTo(94, 2);
          const { ms } = await measure('Аня on the projector after the settle', async () => {
            await expect(screen.row(screen.overallTable(), 'Аня')).toContainText(shown(47), { timeout: WAIT.live });
          });
          expect(ms, 'budget of the live update').toBeLessThanOrEqual(WAIT.live);
        });

        await test.step('Віра joins: a row with 0,0', async () => {
          joined.push(await PupilApi.join(playwright, baseURL ?? '', session.joinCode, { alias: 'Віра' }));
          const row = screen.row(screen.overallTable(), 'Віра');
          await expect(row).toBeVisible({ timeout: WAIT.live });
          await expect(row).toContainText(shown(0));
        });

        await test.step('Борис settles REF_HAZARD: above Аня with 50,0', async () => {
          await boris.runAttempt();
          const rows = screen.rows(screen.overallTable());
          await expect(rows.first()).toContainText('Борис', { timeout: WAIT.live });
          await expect(rows.first()).toContainText(shown(50));
          await expect(rows.nth(1)).toContainText('Аня');
        });

        await test.step('the three tables show the values of the leaderboard route', async () => {
          let board: LeaderboardView | undefined;
          await expect
            .poll(
              async () => {
                board = await teacherApi.leaderboard(session.sessionId);
                return board.overall.find((row) => row.alias === 'Борис')?.overallScore ?? 0;
              },
              { intervals: [...POLL.intervals], timeout: WAIT.live },
            )
            .toBeCloseTo(50, 2);
          if (board === undefined) throw new Error('no leaderboard');
          const tables = [
            { table: screen.overallTable(), rows: board.overall.map((row) => ({ alias: row.alias, value: row.overallScore })) },
            { table: screen.qualityTable(), rows: board.quality.map((row) => ({ alias: row.alias, value: row.value })) },
            { table: screen.speedTable(), rows: board.speed.map((row) => ({ alias: row.alias, value: row.value })) },
          ];
          for (const { table, rows } of tables) {
            expect(rows.length).toBeGreaterThan(0);
            for (const row of rows) await expect(screen.row(table, row.alias)).toContainText(shown(row.value));
          }
        });
      } finally {
        await Promise.all(joined.map((pupil) => pupil.dispose()));
      }
    },
  );
});

test.describe('A38-2 fit with real data', () => {
  const PUPILS = 20;
  const alias = (n: number): string => `${'W'.repeat(18)}${String(n).padStart(2, '0')}`;
  const robot = (n: number): string => `${'W'.repeat(19)}${String(n % 10)}`;
  test.use({
    pupilCount: PUPILS,
    pupilNames: { list: Array.from({ length: PUPILS }, (_unused, index) => ({ alias: alias(index + 1), robotName: robot(index + 1) })) },
  });

  // Red under the sabotages of 15's T50 (ScreenBoard row sizing) and 14's T62 (AdminBoard three equal columns).
  test(
    'A38-2 20 pupils with 20-character names fit the projector and the teacher board at every size',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ projector, teacher, pupilApis, session, teacherApi }) => {
      test.setTimeout(180_000);
      const screen = new ScreenPage(projector);
      const projectorSizes = [
        { width: 1280, height: 720 },
        { width: 1920, height: 1080 },
      ];

      await test.step('the lobby fits at both projector sizes', async () => {
        for (const size of projectorSizes) {
          await projector.setViewportSize(size);
          await expect(screen.headCount(PUPILS)).toBeVisible({ timeout: WAIT.live * 2 });
          await expect(screen.qrCode()).toBeVisible();
          await expectMainFits(projector);
          await expectInside(projector, screen.qrCode());
          for (const text of [session.joinCode, `Підключилися: ${String(PUPILS)}`, 'Чекаємо на початок заняття']) {
            await expectInside(projector, screen.text(text));
          }
        }
      });

      await test.step('the lesson starts and six pupils settle level-2 runs', async () => {
        expect((await teacherApi.command(session.sessionId, 'start')).status).toBe(200);
        expect((await teacherApi.command(session.sessionId, 'unlock')).status).toBe(200);
        const models: ReferenceModel[] = [REF_DIRECT, REF_HAZARD, TURNING, REF_DIRECT, REF_HAZARD, TURNING];
        await Promise.all(
          models.map(async (model, index) => {
            const pupil = at(pupilApis, index);
            await pupil.prepare(model);
            await pupil.runAttempt();
          }),
        );
      });

      await test.step('the live board fits on both pages at both sizes', async () => {
        for (const size of projectorSizes) {
          await projector.setViewportSize(size);
          for (const page of [1, 2]) {
            await expect(screen.pageLabel(page, 2)).toBeVisible({ timeout: 15_000 });
            await expectMainFits(projector);
            await expectTableFits(projector, screen.overallTable(), 10);
            await expectTableFits(projector, screen.qualityTable(), 5);
            await expectTableFits(projector, screen.speedTable(), 5);
            await expectInside(projector, screen.pageLabel(page, 2));
          }
        }
      });

      await test.step("the teacher's leaderboard page fits at 1366x768 and 1280x720", async () => {
        const board = new AdminBoardPage(teacher);
        for (const size of [
          { width: 1366, height: 768 },
          { width: 1280, height: 720 },
        ]) {
          await teacher.setViewportSize(size);
          await board.open();
          await expect(board.heading()).toBeVisible();
          await expect(board.rows(board.overall())).toHaveCount(PUPILS);
          await expectNoSideScroll(teacher);
          const mainOver = await teacher.getByRole('main').evaluate((main) => main.scrollWidth - main.clientWidth);
          expect(mainOver).toBeLessThanOrEqual(0);
          const boxes = [];
          for (const table of [board.overall(), board.quality(), board.speed()]) {
            const box = await table.boundingBox();
            expect(box).not.toBeNull();
            if (box !== null) boxes.push(box);
          }
          for (const [index, box] of boxes.entries()) {
            expect(box.x).toBeGreaterThanOrEqual(-0.5);
            expect(box.x + box.width).toBeLessThanOrEqual(size.width + 0.5);
            const next = boxes[index + 1];
            if (next !== undefined) expect(box.x + box.width).toBeLessThanOrEqual(next.x + 0.5);
          }
          const cut = await teacher.evaluate(
            () =>
              [...document.querySelectorAll('table')]
                .flatMap((table) => [...table.querySelectorAll('tr')].flatMap((row) => [row.firstElementChild, row.lastElementChild]))
                .filter((cell) => cell !== null && cell.scrollWidth > cell.clientWidth + 0.5).length,
          );
          expect(cut, 'cut place or score cells').toBe(0);
          const last = board.rows(board.overall()).last().getByRole('cell').last();
          const box = await last.boundingBox();
          expect(box).not.toBeNull();
          if (box !== null) expect(box.x + box.width).toBeLessThanOrEqual(size.width + 0.5);
        }
      });
    },
  );
});

test.describe('A38-3 token rotation, the old link dead outside the teacher browser', () => {
  test.use({ pupilCount: 1 });

  // Red when rotation does not invalidate the old screen token: a browser without the teacher cookie still gets the board.
  test(
    'A38-3 after "Нове посилання для проєктора" the old link is dead without the teacher cookie, the new link shows the board and a live update',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ teacher, session, pupilApis, browser, playwright, baseURL }) => {
      // The head count is of joined pupils: the fixture is requested so that exactly one pupil is in the lobby.
      expect(pupilApis).toHaveLength(1);
      // On purpose one context for the panel and both projector tabs (plan D9): the defect is about the shared cookie jar.
      const context = teacher.context();
      const home = new AdminHomePage(teacher);
      const joined: PupilApi[] = [];
      try {
        const oldTab = await context.newPage();
        const oldScreen = new ScreenPage(oldTab);
        await test.step('tab 1 the panel, tab 2 the projector from the link', async () => {
          await home.open();
          await expect(home.rotate()).toBeEnabled();
          await oldTab.goto(session.screenPath);
          try {
            await expect(oldScreen.headCount(1)).toBeVisible({ timeout: WAIT.live * 2 });
          } catch (error) {
            const shown = await oldTab.locator('body').innerText();
            throw new Error(`the projector tab shows: ${shown}`, { cause: error });
          }
        });

        const newPath = await test.step('the teacher rotates the link', async () => {
          await home.rotate().click();
          await expect(home.confirmDialog('Видати нове посилання для проєктора?')).toBeVisible();
          await home.confirmYes().click();
          await expect(home.screenLink()).toBeVisible();
          const path = pathOf(await home.screenLink().getAttribute('href'));
          expect(path).not.toBe(session.screenPath);
          return path;
        });

        // In the panel's own browser the screen REST routes also accept the teacher cookie (CookieAuthenticationFilter.rolesFor), so the
        // old tab there keeps a board and catches up by the 30 s poll: a known limit, nothing is asserted about that tab. What the
        // rotation must guarantee is that the old link is dead everywhere else: a fresh browser context without the teacher cookie.
        await test.step('the old link in a browser without the teacher cookie shows the invalid-link text and no board', async () => {
          const stranger = await browser.newContext();
          try {
            const strangerTab = await stranger.newPage();
            const strangerScreen = new ScreenPage(strangerTab);
            await strangerTab.goto(session.screenPath);
            await expect(strangerScreen.tokenInvalid()).toBeVisible({ timeout: 15_000 });
            await expect(strangerScreen.headCount(1)).toBeHidden();
          } finally {
            await stranger.close();
          }
        });

        await test.step('the new link shows the board and gets a live update', async () => {
          const newTab = await context.newPage();
          const newScreen = new ScreenPage(newTab);
          await newTab.goto(newPath);
          await expect(newScreen.headCount(1)).toBeVisible({ timeout: WAIT.live * 2 });
          joined.push(await PupilApi.join(playwright, baseURL ?? '', session.joinCode, { alias: 'Новачок' }));
          await expect(newScreen.headCount(2)).toBeVisible({ timeout: 5000 });
        });
      } finally {
        await Promise.all(joined.map((pupil) => pupil.dispose()));
      }
    },
  );
});

test.describe('A38-4 the bare projector link in the browser that holds the teacher cookie', () => {
  test.use({ pupilCount: 1 });

  // Known limit, documented (runbook: open the projector from the panel's link): the page is authorised by REST with the admin
  // cookie, the socket needs the screen cookie and is refused in a loop (backoff 1 s to 10 s, realtimeClient.ts), so the board
  // refreshes only by the 30 s poll of useScreenKeepAlive and the page never says "not connected".
  // Red when the reconnect delay is cut to 100 ms: far more than 9 /ws handshakes in 40 s.
  test(
    'A38-4 the bare link shows the joining pupil through the 30 s poll, no not-connected text, the sockets stay bounded',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ teacher, session, pupilApis, playwright, baseURL }) => {
      // The head count is of joined pupils: the fixture is requested so that one pupil is in the lobby.
      expect(pupilApis).toHaveLength(1);
      // On purpose the teacher's context (plan D9): the page carries the admin cookie and no screen cookie.
      const sockets = countSockets(teacher, /\/ws/);
      const screen = new ScreenPage(teacher);
      const joined: PupilApi[] = [];
      try {
        const opened = Date.now();
        await test.step('the bare link is opened and shows the lobby', async () => {
          await teacher.goto(`/screen/${session.sessionId}`);
          await expect(screen.headCount(1)).toBeVisible({ timeout: WAIT.live * 2 });
        });

        await test.step('a pupil joins: «Підключилися: 2» comes by the poll within 40 s, the page never says not connected', async () => {
          joined.push(await PupilApi.join(playwright, baseURL ?? '', session.joinCode, { alias: 'Гість' }));
          await expect(screen.headCount(2)).toBeVisible({ timeout: 40_000 });
          await expect(screen.notConnected()).toBeHidden();
        });

        await test.step('40 s after the opening: at most 9 handshakes (backoff 1, 2, 4, 8, 10, 10 s)', async () => {
          const remaining = Math.max(1000, 40_000 - (Date.now() - opened));
          await expectStable(() => Promise.resolve(sockets.count() <= 9), remaining);
          expect(sockets.count(), '/ws handshakes in 40 s').toBeLessThanOrEqual(9);
        });
      } finally {
        await Promise.all(joined.map((pupil) => pupil.dispose()));
      }
    },
  );
});
