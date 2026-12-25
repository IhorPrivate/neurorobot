import type { Locator, Page, WebSocketRoute } from '@playwright/test';

import { expectStatus } from '../../fixtures/api';
import { LEVEL_RUNS, REF_DIRECT, STUCK, WALKER, type LevelRun } from '../../fixtures/models';
import { PupilApi } from '../../fixtures/pupil';
import { expect, test } from '../../fixtures/roles';
import type { AttemptDto, AttemptList, AttemptReplay, LeaderboardView, ProblemDetail, SessionStatus } from '../../fixtures/types';
import { AdminBoardPage } from '../../pages/AdminBoardPage';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { HistoryPage } from '../../pages/HistoryPage';
import { PlayPage } from '../../pages/PlayPage';
import { ReplayPage } from '../../pages/ReplayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { withLang, worldTitleUk } from '../../support/language';
import { expectInside, expectNoSideScroll } from '../../support/layout';
import { expectStable, POLL, WAIT } from '../../support/poll';
import { measure } from '../../support/timing';

/*
 * Rows V1, V3, V4 and V5 of the feature 31 test plan: a game of up to five levels on the real stack. Flow waits are hard
 * and read the pupil's REST state; what a row claims is asserted softly with the row id, so that one run shows every red row.
 */

const soft = expect.configure({ soft: true });

const OFFLINE_BANNER = 'Немає інтернету. Усе збережено — продовжимо, коли зв’язок повернеться.';
const PRACTICE_NOTE = 'Робот тренується на цій карті. Заліковий запуск іде на залікову карту.';
/** `SHELL_TEXTS.LEVEL_HINTS` of the Ukrainian dictionary. */
const HINTS = {
  3: 'Це нова карта: мозок, навчений на старій, тут помилятиметься. Навчи його знову; датчик може допомогти.',
  4: 'Датчики фінішу працюють лише в підсвіченій зоні біля фінішу, далі показують 0. Навчи робота діяти в тиші.',
  5: 'Робот навчається на двох навчальних картах, заліковий запуск — на третій. Один маршрут напам’ять не допоможе.',
} as const;
/** The level names by number. */
const TITLES = { 1: 'Архітектор', 2: 'Тренер', 3: 'Навігатор', 4: 'Слідопит', 5: 'Мандрівник' } as const;

type Field = 'combinedScore' | 'qualityScore' | 'speedScore';
type Runs = Partial<Record<2 | 3 | 4 | 5, LevelRun>>;
/** Expected overall, quality and speed of one pupil; `null` quality and speed: not listed in those tables. */
interface Expected {
  alias: string;
  overall: number;
  quality: number | null;
  speed: number | null;
}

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

/** The table value after `L` levels: the sum of the runs of levels 1..L divided by L (no run or a failed one counts 0). */
function mean(runs: Runs, levels: number, field: Field): number {
  const sum = ([2, 3, 4, 5] as const).filter((level) => level <= levels).reduce((total, level) => total + (runs[level]?.[field] ?? 0), 0);
  return sum / levels;
}

function expected(alias: string, runs: Runs, levels: number): Expected {
  return { alias, overall: mean(runs, levels, 'combinedScore'), quality: mean(runs, levels, 'qualityScore'), speed: mean(runs, levels, 'speedScore') };
}

/** A pupil without any successful run. */
function nothing(alias: string): Expected {
  return { alias, overall: 0, quality: null, speed: null };
}

function near(actual: number | null | undefined, value: number): boolean {
  return actual !== null && actual !== undefined && Math.abs(actual - value) <= 0.001 + 1e-9;
}

/** Every value of the three tables that differs from the expected one, and a wrong order of the overall table. */
function differences(board: LeaderboardView, rows: readonly Expected[]): string[] {
  const found: string[] = [];
  const order = board.overall.map((row) => row.alias).join(', ');
  if (order !== rows.map((row) => row.alias).join(', ')) found.push(`order: ${order}`);
  for (const want of rows) {
    const tables: [string, number | null | undefined, number | null][] = [
      ['overall', board.overall.find((row) => row.alias === want.alias)?.overallScore, want.overall],
      ['quality', board.quality.find((row) => row.alias === want.alias)?.value, want.quality],
      ['speed', board.speed.find((row) => row.alias === want.alias)?.value, want.speed],
    ];
    for (const [table, actual, value] of tables) {
      if (value === null ? actual !== undefined : !near(actual, value)) {
        found.push(`${want.alias} ${table}: expected ${String(value)}, got ${String(actual)}`);
      }
    }
  }
  return found;
}

/** Soft: the tables of the leaderboard route reach the expected values. */
async function expectTables(row: string, read: () => Promise<LeaderboardView>, rows: readonly Expected[]): Promise<void> {
  await soft
    .poll(async () => differences(await read(), rows), { intervals: [...POLL.intervals], timeout: WAIT.live * 3, message: `${row} tables` })
    .toEqual([]);
}

/** Soft: every field of a settled run; a failed run by status and end reason only. */
function expectRun(row: string, attempt: AttemptDto, want: LevelRun): void {
  const label = `${row} level ${String(attempt.stageNo)} run`;
  expect.soft(attempt.status, `${label} status`).toBe(want.status);
  expect.soft(attempt.endReason, `${label} end reason`).toBe(want.endReason);
  if (want.status === 'FAILURE') return;
  expect.soft(attempt.simulatedTicks, `${label} ticks`).toBe(want.ticks);
  expect.soft(attempt.collisions, `${label} collisions`).toBe(want.collisions);
  expect.soft(attempt.dangerousDecisions, `${label} dangerousDecisions`).toBe(want.dangerousDecisions);
  expect.soft(attempt.otherMistakes, `${label} otherMistakes`).toBe(want.otherMistakes);
  expect.soft(attempt.bonusesCollected, `${label} bonusesCollected`).toBe(want.bonusesCollected);
  expect.soft(near(attempt.qualityScore, want.qualityScore ?? 0), `${label} quality: got ${String(attempt.qualityScore)}`).toBe(true);
  expect.soft(near(attempt.speedScore, want.speedScore ?? 0), `${label} speed: got ${String(attempt.speedScore)}`).toBe(true);
  expect.soft(near(attempt.combinedScore, want.combinedScore), `${label} combined: got ${String(attempt.combinedScore)}`).toBe(true);
}

function code(result: { body: unknown }): string | undefined {
  return (result.body as ProblemDetail | undefined)?.code;
}

/** Hard: the level is open for every pupil. */
async function waitStage(pupils: readonly PupilApi[], stage: number): Promise<void> {
  for (const pupil of pupils) {
    await expect.poll(async () => (await pupil.snapshot()).stage, { intervals: [...POLL.intervals], timeout: WAIT.live * 3 }).toBe(stage);
  }
}

/** Hard: the pupil sees the session in the status. */
async function waitSession(pupil: PupilApi, status: SessionStatus): Promise<void> {
  await expect.poll(async () => (await pupil.snapshot()).session.status, { intervals: [...POLL.intervals], timeout: 5000 }).toBe(status);
}

/** Hard: the pupil sees the session paused or not. */
async function waitPaused(pupil: PupilApi, paused: boolean): Promise<void> {
  await expect.poll(async () => (await pupil.snapshot()).session.paused, { intervals: [...POLL.intervals], timeout: 5000 }).toBe(paused);
}

/** The teacher opens a level by the button and «Так»; label and dialog are soft claims of the row. */
async function openLevel(
  row: string,
  home: AdminHomePage,
  pupils: readonly PupilApi[],
  stage: 2 | 3 | 4 | 5,
  inDialog?: (dialog: Locator) => Promise<void>,
): Promise<void> {
  await expect.soft(home.unlockButtons(), `${row} unlock label`).toHaveText(`Відкрити етап ${String(stage)} — ${TITLES[stage]}`);
  await home.unlockButtons().click();
  const dialog = home.confirmDialog(`Відкрити етап ${String(stage)}?`);
  await expect.soft(dialog, `${row} dialog`).toBeVisible();
  if (inDialog !== undefined) await inDialog(dialog);
  await home.confirmYes().click();
  await waitStage(pupils, stage);
}

/** The teacher finishes the lesson by the button and «Так». */
async function finishByButton(row: string, home: AdminHomePage, pupil: PupilApi): Promise<void> {
  await home.finish().click();
  await expect.soft(home.confirmDialog('Завершити заняття?'), `${row} dialog`).toBeVisible();
  await home.confirmYes().click();
  await waitSession(pupil, 'FINISHED');
  await expect.soft(home.status('Заняття завершено'), `${row} status`).toBeVisible({ timeout: 5000 });
}

/** Soft: the session is FINISHED with this stage, the table is final and equal on two reads, a start is refused. */
async function expectFinal(row: string, pupil: PupilApi, read: () => Promise<LeaderboardView>, stage: number, rows: readonly Expected[]): Promise<void> {
  const { session } = await pupil.snapshot();
  expect.soft(session.stage, `${row} stage`).toBe(stage);
  expect.soft(session.paused, `${row} paused`).toBe(false);
  await soft.poll(async () => (await read()).final, { intervals: [...POLL.intervals], timeout: 5000, message: `${row} final` }).toBe(true);
  await expectTables(row, read, rows);
  const board = await read();
  expect.soft(await read(), `${row} second read`).toEqual(board);
  expect.soft((await pupil.startAttempt()).status, `${row} start after the finish`).toBe(409);
}

/** The teacher's «Підсумки заняття» shows the values of the overall table. */
async function expectTeacherBoard(row: string, teacher: Page, home: AdminHomePage, values: readonly (readonly [string, string])[]): Promise<void> {
  await home.open();
  await home.status('Заняття завершено').waitFor();
  await teacher.getByRole('link', { name: 'Підсумки заняття' }).click();
  const board = new AdminBoardPage(teacher);
  await expect(board.heading()).toBeVisible();
  for (const [alias, value] of values) await expect.soft(board.score(board.overall(), alias), `${row} board ${alias}`).toHaveText(value);
}

/** A layout check of a row as a soft claim: the helpers of support/layout.ts are hard, and a red one would hide the rows after it. */
async function softly(label: string, check: () => Promise<void>): Promise<void> {
  const failure = await check().then(
    () => '',
    (error: unknown) => String(error),
  );
  expect.soft(failure, label).toBe('');
}

/** Three failed runs of a level and the refused fourth. */
async function threeFailed(row: string, pupil: PupilApi, runs = 3): Promise<void> {
  for (let run = 0; run < runs; run += 1) expectRun(row, await pupil.runAttempt(), LEVEL_RUNS.STUCK[2]);
  const refused = await pupil.startAttempt();
  expect.soft(refused.status, `${row} fourth start`).toBe(409);
  expect.soft(code(refused), `${row} fourth start code`).toBe('STAGE_NOT_OPEN');
}

test.describe('V1 a lesson finished during level 1', () => {
  test.use({ sessionStage: 1, pupilCount: 2 });

  // Red when the table divides by 2 while level 1 is open (B1), FINISH stores another stage (B2), or the player page counts the levels as `stage` (F1).
  test(
    'V1 the table is divided by 1, the finish keeps the values and one level is shown',
    { tag: ['@stack', '@acceptance', '@levels'] },
    async ({ teacher, pupils, pupilApis, projector, teacherApi, session }) => {
      const home = new AdminHomePage(teacher);
      const screen = new ScreenPage(projector);
      const read = (): Promise<LeaderboardView> => teacherApi.leaderboard(session.sessionId);

      // set-up: two demo packs and one scored run per pupil
      const runs = await Promise.all(
        pupilApis.map(async (pupil) => {
          for (let pack = 0; pack < 2; pack += 1) {
            const job = expectStatus(await pupil.train('train.demo', 'EXPLORER'), 202, `${pupil.info.alias} trains the demo pack`);
            expect((await pupil.waitJob(job.job.id)).status).toBe('COMPLETED');
          }
          const attempt = await pupil.runAttempt();
          const success = attempt.status === 'SUCCESS';
          return {
            pupil,
            alias: pupil.info.alias,
            overall: success ? (attempt.combinedScore ?? 0) : 0,
            quality: success ? attempt.qualityScore : null,
            speed: success ? attempt.speedScore : null,
          };
        }),
      );
      const rows = [...runs].sort((a, b) => b.overall - a.overall);
      const leader = at(rows, 0);
      expect(leader.overall, 'at least one pupil reached the finish').toBeGreaterThan(0);
      // two pupils without a success, or with equal values, have no fixed order: the rows are compared by alias
      const tables = async (): Promise<LeaderboardView> => {
        const board = await read();
        const order = rows.map((row) => row.alias);
        return { ...board, overall: [...board.overall].sort((a, b) => order.indexOf(a.alias) - order.indexOf(b.alias)) };
      };

      await test.step('V1-01 during level 1 the table is preliminary and every value is the level-1 best divided by 1', async () => {
        await expectTables('V1-01', tables, rows);
        expect.soft((await read()).preliminary, 'V1-01 preliminary').toBe(true);
        for (const row of rows) {
          expect.soft(near((await row.pupil.snapshot()).scores.overallScore, row.overall), `V1-01 own score of ${row.alias}`).toBe(true);
        }
        await expect.soft(screen.row(screen.overallTable(), leader.alias), 'V1-01 projector').toContainText(shown(leader.overall), { timeout: WAIT.live * 3 });
      });

      await test.step('V1-02 finished during level 1: status, stage 2, the same values, no start', async () => {
        await home.open();
        await finishByButton('V1-02', home, leader.pupil);
        await expectFinal('V1-02', leader.pupil, tables, 2, rows);
      });

      await test.step('V1-03 the phone shows one level row and the projector one level', async () => {
        const play = new PlayPage(at(pupils, runs.findIndex((run) => run.alias === leader.alias)));
        await play.open();
        await expect.soft(play.finalStages(), 'V1-03 rows').toHaveText(['Архітектор: результат']);
        await expect.soft(play.finalOverall(), 'V1-03 overall').toContainText(shown(leader.overall));
        await expect.soft(screen.text('Фінал · етапів: 1'), 'V1-03 header').toBeVisible();
        await expect.soft(screen.winners(), 'V1-03 winners').toBeVisible();
      });
    },
  );
});

test.describe('V3 a lesson of three levels, finished from a pause', () => {
  test.use({ sessionStage: 0, pupilNames: { list: [{ alias: 'Walker' }, { alias: 'Direct' }] } });

  // Red when the unlock button names level 2 always (F8), English loses level 3 (F7), a late row is LOCKED (B6), the divisor is 2 (B1),
  // FINISH stores 3 (B2), or the final screens count `stage` levels (F1).
  test(
    'V3 three levels by the teacher buttons, a late pupil, finish from a pause',
    { tag: ['@stack', '@acceptance', '@levels'] },
    async ({ teacher, pupils, pupilApis, projector, teacherApi, session, playwright, baseURL }) => {
      const home = new AdminHomePage(teacher);
      const walker = at(pupilApis, 0);
      const direct = at(pupilApis, 1);
      const read = (): Promise<LeaderboardView> => teacherApi.leaderboard(session.sessionId);
      const late: PupilApi[] = [];
      const afterThree = [expected('Walker', LEVEL_RUNS.WALKER, 3), expected('Direct', LEVEL_RUNS.REF_DIRECT, 3), nothing('Late')];
      let walkerModelId = '';

      try {
        await test.step('V3-01 the teacher starts, opens level 2 and level 3; the level-2 runs', async () => {
          await home.open();
          await home.start().click();
          await waitStage(pupilApis, 1);
          await openLevel('V3-01', home, pupilApis, 2);
          await walker.prepare(WALKER);
          await direct.prepare(REF_DIRECT);
          walkerModelId = (await walker.snapshot()).currentModel.id;
          const [one, two] = await Promise.all([walker.runAttempt(), direct.runAttempt()]);
          expectRun('V3-01', one, LEVEL_RUNS.WALKER[2]);
          expectRun('V3-01', two, LEVEL_RUNS.REF_DIRECT[2]);
          await openLevel('V3-01', home, pupilApis, 3);
        });

        await test.step('V3-02 level names in English on the phone and on the projector', async () => {
          const phone = at(pupils, 0);
          const play = new PlayPage(phone, 'en');
          await play.open();
          await expect.soft(play.level('Навігатор'), 'V3-02 phone').toBeVisible();
          await projector.setViewportSize({ width: 1024, height: 768 });
          await projector.goto(withLang(session.screenPath, 'en'));
          const header = new ScreenPage(projector, 'en').text('Stage 3 — Navigator');
          await expect.soft(header, 'V3-02 projector').toBeVisible({ timeout: WAIT.live * 3 });
          if (await header.isVisible()) await softly('V3-02 header inside', () => expectInside(projector, header));
        });

        const joiner = await test.step('V3-03 a pupil joins at level 3', async () => {
          const pupil = await PupilApi.join(playwright, baseURL ?? '', session.joinCode, { alias: 'Late' });
          late.push(pupil);
          const snapshot = await pupil.snapshot();
          expect.soft(snapshot.stage, 'V3-03 stage').toBe(3);
          expect.soft(snapshot.stages.map((item) => item.status), 'V3-03 rows').toEqual(['CLOSED', 'CLOSED', 'OPEN', 'LOCKED', 'LOCKED']);
          expect.soft(snapshot.attemptsUsed, 'V3-03 attempts used').toBe(0);
          expect.soft(snapshot.stages[2]?.maxAttempts, 'V3-03 attempts allowed').toBe(3);
          await soft
            .poll(async () => {
              const board = await read();
              return {
                overall: board.overall.find((row) => row.alias === 'Late')?.overallScore ?? null,
                quality: board.quality.filter((row) => row.alias === 'Late').length,
              };
            }, { intervals: [...POLL.intervals], timeout: WAIT.live * 3, message: 'V3-03 tables' })
            .toEqual({ overall: 0, quality: 0 });
          return pupil;
        });

        await test.step('V3-04 level 3 with the models brought from level 2', async () => {
          expect.soft((await walker.snapshot()).currentModel.id, 'V3-04 model carried over').toBe(walkerModelId);
          const [one, two] = await Promise.all([walker.runAttempt(), direct.runAttempt()]);
          expect.soft(one.modelId, 'V3-04 model of the run').toBe(walkerModelId);
          expectRun('V3-04', one, LEVEL_RUNS.WALKER[3]);
          expectRun('V3-04', two, LEVEL_RUNS.REF_DIRECT[3]);
          await expectTables('V3-04', read, afterThree);
        });

        await test.step('V3-05 pause for everyone, then finish from the pause', async () => {
          await home.pause().click();
          await waitPaused(walker, true);
          await finishByButton('V3-05', home, walker);
          await expectFinal('V3-05', walker, read, 4, afterThree);
          const standing = (await joiner.snapshot()).scores.finalStanding;
          expect.soft([standing?.overallPosition, standing?.participantCount], 'V3-05 late standing').toEqual([3, 3]);
        });

        await test.step('V3-06 three rows on the phone, the final header, the teacher board', async () => {
          const play = new PlayPage(at(pupils, 1));
          await play.open();
          await expect.soft(play.finalStages(), 'V3-06 rows').toHaveText(['Архітектор: результат', 'Тренер: результат', 'Навігатор: результат']);
          await expect.soft(play.finalPlace('Місце в загальному рейтингу'), 'V3-06 place').toContainText('2 з 3');
          const screen = new ScreenPage(projector, 'en');
          await expect.soft(screen.text('Final · stages: 3'), 'V3-06 header').toBeVisible();
          await expect.soft(screen.winners(), 'V3-06 winners').toBeVisible();
          await expectTeacherBoard('V3-06', teacher, home, [
            ['Walker', shown(at(afterThree, 0).overall)],
            ['Direct', shown(at(afterThree, 1).overall)],
          ]);
        });
      } finally {
        await Promise.all(late.map((pupil) => pupil.dispose()));
      }
    },
  );
});

test.describe('V4 a pupil who joins at level 4, and a cancelled lesson', () => {
  test.use({ sessionStage: 4, pupilCount: 1 });

  // Red when the unlock loop sends one stage (X1), the scene key of the zone changes (B8), the divisor is 2 (B1) or CANCELLED counts as finished (B11).
  test(
    'V4 a late pupil at level 4: rows, zone, run, cancel',
    { tag: ['@stack', '@acceptance', '@levels'] },
    async ({ pupils, pupilApis, projector, teacherApi, session }) => {
      const pupil = at(pupilApis, 0);
      const page = at(pupils, 0);
      const play = new PlayPage(page);
      const screen = new ScreenPage(projector);
      const read = (): Promise<LeaderboardView> => teacherApi.leaderboard(session.sessionId);
      const only = expected(pupil.info.alias, { 4: LEVEL_RUNS.WALKER[4] }, 4);

      await test.step('V4-01 the pupil joined at level 4', async () => {
        const snapshot = await pupil.snapshot();
        expect.soft(snapshot.stage, 'V4-01 stage').toBe(4);
        expect.soft(snapshot.stages.map((item) => item.status), 'V4-01 rows').toEqual(['CLOSED', 'CLOSED', 'CLOSED', 'OPEN', 'LOCKED']);
        await play.open();
        await expect.soft(play.level('Слідопит'), 'V4-01 phone').toBeVisible();
      });

      const attempt = await test.step('V4-03 WALKER at level 4 by a pupil who never played levels 1 to 3', async () => {
        await pupil.prepare(WALKER);
        const settled = await pupil.runAttempt();
        expectRun('V4-03', settled, LEVEL_RUNS.WALKER[4]);
        await expectTables('V4-03', read, [only]);
        expect.soft((await read()).preliminary, 'V4-03 preliminary').toBe(true);
        return settled;
      });

      await test.step('V4-02 the zone of the goal sensors and the hint of level 4; the replay scene', async () => {
        await expect.soft(play.goalZone(), 'V4-02 zone').toBeVisible();
        await expect.soft(play.levelHint(), 'V4-02 hint').toHaveText(HINTS[4]);
        const replay = expectStatus(await pupil.get<AttemptReplay>(`/player/attempts/${attempt.id}/replay`), 200, 'replay');
        expect.soft(replay.scene.goalSensorRange, 'V4-02 goalSensorRange').toBe(4);
      });

      await test.step('V4-04 the teacher cancels', async () => {
        // The cancel revokes the pupil cookies, so the next heartbeat (every 15 s) answers 401 and the phone leaves for the join form.
        // A heartbeat that fails on the network does nothing: it is blocked for this page to keep the cancelled view on screen.
        await page.route('**/api/v1/player/heartbeat', (route) => route.abort('failed'));
        const cancelled = expectStatus(await teacherApi.command(session.sessionId, 'cancel'), 200, 'cancel');
        await expect.soft(play.cancelled(), 'V4-04 phone').toBeVisible({ timeout: 5000 });
        await expect.soft(play.finalStages(), 'V4-04 no rows').toHaveCount(0);
        await expect.soft(screen.cancelled(), 'V4-04 projector').toBeVisible({ timeout: 5000 });
        expect.soft([cancelled.status, cancelled.stage], 'V4-04 session').toEqual(['CANCELLED', 4]);
        await expectTables('V4-04', read, [only]);
        expect.soft((await read()).final, 'V4-04 final').toBe(false);
        expect.soft((await pupil.get('/player/me/snapshot')).status, 'V4-04 pupil request after the cancel').toBe(401);
      });
    },
  );
});

test.describe('V5 a lesson of five levels', () => {
  test.use({ sessionStage: 0, pupilNames: { list: [{ alias: 'Walker' }, { alias: 'Direct' }, { alias: 'Stuck' }] }, pupilViewport: { width: 360, height: 640 } });

  // Red under the sabotages of its rows: the timer and unlock texts (F12, F6, F5), attempts and packs (B12, B4, B13), the table (B1),
  // the pause (B7), the phone (F10, F2, F3, F11), training scenes (B10), the last level (F4, B3), analytics (B5, F9), the finish (B2, F1).
  test(
    'V5 five levels: start, four unlocks, limits, pause, reconnect, finish, history',
    { tag: ['@stack', '@acceptance', '@levels'] },
    async ({ teacher, pupils, pupilApis, projector, teacherApi, session }) => {
      test.setTimeout(240_000);
      const home = new AdminHomePage(teacher);
      const screen = new ScreenPage(projector);
      const phone = at(pupils, 0);
      const play = new PlayPage(phone);
      const walker = at(pupilApis, 0);
      const direct = at(pupilApis, 1);
      const stuck = at(pupilApis, 2);
      const read = (): Promise<LeaderboardView> => teacherApi.leaderboard(session.sessionId);
      const table = (levels: number, walked: number = levels, directed: number = levels): Expected[] => {
        // the runs of the levels up to `last` are settled; the later levels count 0
        const of = (alias: string, runs: Runs, last: number): Expected =>
          expected(alias, Object.fromEntries(Object.entries(runs).filter(([level]) => Number(level) <= last)), levels);
        return [of('Walker', LEVEL_RUNS.WALKER, walked), of('Direct', LEVEL_RUNS.REF_DIRECT, directed), nothing('Stuck')];
      };
      let walkerModelId = '';
      let trained: LevelRun | undefined;

      // the phone's STOMP socket is routed before the page opens, so that V5-13 can cut it
      const socket: { down: boolean; open: { page: WebSocketRoute; server: WebSocketRoute }[] } = { down: false, open: [] };
      await phone.routeWebSocket(/\/ws(\?|$)/, (route) => {
        if (socket.down) {
          void route.close();
          return;
        }
        const server = route.connectToServer();
        socket.open.push({ page: route, server });
      });

      await measure('five levels', async () => {
        await projector.setViewportSize({ width: 1024, height: 768 });
        await home.open();

        await test.step('V5-01 the lesson starts as today', async () => {
          await home.start().click();
          await waitStage(pupilApis, 1);
          await play.open();
          await expect.soft(home.status(/Триває/), 'V5-01 status').toBeVisible();
          await expect.soft(play.level('Архітектор'), 'V5-01 phone').toBeVisible();
          await expect.soft(screen.text('Етап 1 — Архітектор'), 'V5-01 projector').toBeVisible({ timeout: WAIT.live * 3 });
          await expect.soft(home.remaining(), 'V5-01 timer').toContainText('Залишилося');
          await expect.soft(home.unlockButtons(), 'V5-01 unlock label').toHaveText('Відкрити етап 2 — Тренер');
          await expect.soft(home.controlButtons(), 'V5-01 controls').toHaveCount(4);
        });

        await test.step('V5-02 the unlock dialog of level 2', async () => {
          await openLevel('V5-02', home, pupilApis, 2, async (dialog) => {
            await expect.soft(dialog, 'V5-02 closes').toContainText('Поточний етап закриється');
            await expect.soft(dialog, 'V5-02 scores').toContainText('Бали в таблицях рейтингу зменшаться');
          });
        });

        await test.step('V5-03 level 2: two runs, three failed attempts and a refused fourth', async () => {
          await walker.prepare(WALKER);
          await direct.prepare(REF_DIRECT);
          await stuck.prepare(STUCK);
          walkerModelId = (await walker.snapshot()).currentModel.id;
          await Promise.all([
            (async () => {
              expectRun('V5-03', await walker.runAttempt(), LEVEL_RUNS.WALKER[2]);
            })(),
            (async () => {
              expectRun('V5-03', await direct.runAttempt(), LEVEL_RUNS.REF_DIRECT[2]);
            })(),
            threeFailed('V5-03', stuck),
          ]);
          await expectTables('V5-03', read, table(2));
          await expect.soft(home.remaining(), 'V5-03 timer').toContainText('Залишилося');
        });

        await test.step('V5-04 level 3 opens: the values fall', async () => {
          await openLevel('V5-04', home, pupilApis, 3);
          await expectTables('V5-04', read, table(3, 2, 2));
          await expect.soft(screen.row(screen.overallTable(), 'Walker'), 'V5-04 projector').toContainText(shown(mean({ 2: LEVEL_RUNS.WALKER[2] }, 3, 'combinedScore')), { timeout: WAIT.live * 3 });
        });

        await test.step('V5-05 level 3: no lesson total, the labels of level 3', async () => {
          await expect.soft(home.elapsed(), 'V5-05 elapsed').toBeVisible();
          await expect.soft(home.remaining(), 'V5-05 no remaining').toHaveCount(0);
          const header = screen.text('Етап 3 — Навігатор');
          await expect.soft(header, 'V5-05 projector').toBeVisible();
          if (await header.isVisible()) await softly('V5-05 header inside', () => expectInside(projector, header));
          await expect.soft(home.participant('Walker'), 'V5-05 teacher row').toContainText('Навігатор');
        });

        await test.step('V5-06 the phone at level 3', async () => {
          await expect.soft(play.level('Навігатор'), 'V5-06 level').toBeVisible();
          await expect.soft(play.attempts(), 'V5-06 attempts').toHaveText('0 з 3');
          await expect.soft(play.levelHint(), 'V5-06 hint').toHaveText(HINTS[3]);
          await play.openTab('Мозок');
          await expect.soft(play.pack(new RegExp(`^${worldTitleUk('items', 'train.starter')}`)), 'V5-06 starter pack').toBeVisible();
          await play.openTab('Карта');
        });

        await test.step('V5-07 the starter pack is free and sold once per level', async () => {
          const before = (await stuck.snapshot()).walletBalance;
          const first = expectStatus(await stuck.train('train.starter', 'CAUTIOUS'), 202, 'Stuck trains the starter pack');
          const job = await stuck.waitJob(first.job.id);
          expect.soft(job.status, 'V5-07 job').toBe('COMPLETED');
          expect.soft(job.stageNo, 'V5-07 job level').toBe(3);
          expect.soft((await stuck.snapshot()).walletBalance, 'V5-07 balance').toBe(before);
          const second = await stuck.train('train.starter', 'CAUTIOUS');
          expect.soft(second.status, 'V5-07 second purchase').toBe(422);
          expect.soft(code(second), 'V5-07 second purchase code').toBe('PACK_LIMIT_REACHED');
          if (second.status === 202) await stuck.waitJob(second.body.job.id);
        });

        await test.step('V5-08 level 3: the model of level 2, a failed level, three attempts', async () => {
          expect.soft((await walker.snapshot()).currentModel.id, 'V5-08 model carried over').toBe(walkerModelId);
          await stuck.prepare(STUCK);
          await Promise.all([
            (async () => {
              const attempt = await walker.runAttempt();
              expect.soft(attempt.modelId, 'V5-08 model of the run').toBe(walkerModelId);
              expectRun('V5-08', attempt, LEVEL_RUNS.WALKER[3]);
            })(),
            (async () => {
              expectRun('V5-08', await direct.runAttempt(), LEVEL_RUNS.REF_DIRECT[3]);
            })(),
            threeFailed('V5-08', stuck),
          ]);
          await expectTables('V5-08', read, table(3));
        });

        await test.step('V5-09 level 4 opens: table, zone, hint, labels', async () => {
          await openLevel('V5-09', home, pupilApis, 4);
          await expectTables('V5-09', read, table(4, 3, 3));
          await expect.soft(play.level('Слідопит'), 'V5-09 phone').toBeVisible();
          await expect.soft(play.levelHint(), 'V5-09 hint').toHaveText(HINTS[4]);
          await expect.soft(play.goalZone(), 'V5-09 zone').toBeVisible();
          await softly('V5-09 no sideways scroll', () => expectNoSideScroll(phone));
          await expect.soft(screen.text('Етап 4 — Слідопит'), 'V5-09 projector').toBeVisible({ timeout: WAIT.live * 3 });
          await expect.soft(home.controlButtons(), 'V5-09 controls').toHaveCount(4);
        });

        await test.step('V5-10 level 4: the starter pack again, a failed level, three attempts', async () => {
          const bought = await stuck.train('train.starter', 'EXPLORER');
          expect.soft(bought.status, 'V5-10 starter pack').toBe(202);
          if (bought.status === 202) {
            const job = await stuck.waitJob(bought.body.job.id);
            expect.soft(job.status, 'V5-10 job').toBe('COMPLETED');
            expect.soft(job.requestedEpisodes, 'V5-10 episodes').toBe(60);
          }
          await stuck.prepare(STUCK);
          await Promise.all([
            (async () => {
              expectRun('V5-10', await direct.runAttempt(), LEVEL_RUNS.REF_DIRECT[4]);
            })(),
            threeFailed('V5-10', stuck),
          ]);
        });

        await test.step('V5-11 a pause during level 4 freezes the run and loses nothing', async () => {
          const started = expectStatus(await walker.startAttempt(), 201, 'Walker starts');
          const serverSteps = async (): Promise<number> => (await walker.snapshot()).activeAttempt?.stepNo ?? -1;
          await expect.poll(serverSteps, { intervals: [...POLL.intervals], timeout: WAIT.live, message: 'the run has stepped' }).toBeGreaterThanOrEqual(3);
          await home.pause().click();
          await waitPaused(walker, true);
          expect.soft(await serverSteps(), 'V5-11 the run was still going when the pause landed').toBeGreaterThanOrEqual(3);
          const moved = await expectStable(serverSteps, 5 * started.tickIntervalMs).then(
            () => false,
            () => true,
          );
          expect.soft(moved, 'V5-11 the step number moved during the pause').toBe(false);
          await expect.soft(play.pauseOverlay(), 'V5-11 phone').toBeVisible({ timeout: WAIT.live });
          const refused = await direct.startAttempt();
          expect.soft(refused.status, 'V5-11 start in a pause').toBe(409);
          expect.soft(code(refused), 'V5-11 start in a pause code').toBe('SESSION_PAUSED');
          await home.resume().click();
          await waitPaused(walker, false);
          expectRun('V5-11', await walker.waitAttempt(started.attempt.id), LEVEL_RUNS.WALKER[4]);
          await expectTables('V5-11', read, table(4));
        });

        await test.step('V5-12 level 5: table, labels, the switcher of the maps', async () => {
          await openLevel('V5-12', home, pupilApis, 5);
          await expectTables('V5-12', read, table(5, 4, 4));
          await expect.soft(screen.text('Етап 5 — Мандрівник'), 'V5-12 projector').toBeVisible({ timeout: WAIT.live * 3 });
          await expect.soft(play.level('Мандрівник'), 'V5-12 phone').toBeVisible();
          await expect.soft(play.levelHint(), 'V5-12 hint').toHaveText(HINTS[5]);
          await expect.soft(play.mapSwitcher().getByRole('button'), 'V5-12 buttons').toHaveText(['Залікова', 'Навчальна 1', 'Навчальна 2']);
          const practice = play.mapChoice('Навчальна 2');
          if (await practice.isVisible()) {
            await expect.soft(play.mapChoice('Залікова'), 'V5-12 scored pressed').toHaveAttribute('aria-pressed', 'true');
            await practice.click();
            await expect.soft(practice, 'V5-12 practice pressed').toHaveAttribute('aria-pressed', 'true');
            await expect.soft(play.mapNote(), 'V5-12 note').toHaveText(PRACTICE_NOTE);
          }
        });

        await test.step('V5-13 the network is lost during the scored run at level 5, then a reload', async () => {
          await expect(play.startAttempt()).toBeEnabled();
          await play.startAttempt().click();
          await expect(play.running()).toBeVisible();
          const scored = play.mapChoice('Залікова');
          if (await scored.isVisible()) await expect.soft(scored, 'V5-13 the run is on the scored map').toHaveAttribute('aria-pressed', 'true');

          socket.down = true;
          await phone.context().setOffline(true);
          for (const { page: route, server } of socket.open.splice(0)) {
            await server.close();
            await route.close();
          }
          await expect(phone.getByRole('status').filter({ hasText: OFFLINE_BANNER })).toBeVisible();

          const list = expectStatus(await walker.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
          const started = list.items.find((item) => item.stageNo === 5);
          if (started === undefined) throw new Error('the started attempt is not listed');
          expectRun('V5-13', await walker.waitAttempt(started.id), LEVEL_RUNS.WALKER[5]);

          socket.down = false;
          await phone.context().setOffline(false);
          const expectShown = async (when: string): Promise<void> => {
            // the client reconnects with a back-off of 1 s to 10 s, then fetches the snapshot
            await expect.soft(play.score('Бали'), `V5-13 result ${when}`).toContainText(shown(LEVEL_RUNS.WALKER[5].combinedScore), { timeout: 20_000 });
            await expect.soft(play.attempts(), `V5-13 attempts ${when}`).toHaveText('1 з 3');
            await expect.soft(play.level('Мандрівник'), `V5-13 level ${when}`).toBeVisible();
          };
          await expectShown('back online');
          await phone.reload();
          await expectShown('after a reload');
          expectRun('V5-13', await direct.runAttempt(), LEVEL_RUNS.REF_DIRECT[5]);
        });

        await test.step('V5-14 training on the practice maps, a run on the scored map, three attempts', async () => {
          const bought = await stuck.train('train.starter', 'REWARD_SEEKER');
          expect.soft(bought.status, 'V5-14 starter pack').toBe(202);
          let runsLeft = 3;
          if (bought.status === 202) {
            const job = await stuck.waitJob(bought.body.job.id);
            expect.soft(job.status, 'V5-14 job').toBe('COMPLETED');
            expect.soft(job.stageNo, 'V5-14 job level').toBe(5);
            const attempt = await stuck.runAttempt();
            runsLeft = 2;
            expect.soft(attempt.status, 'V5-14 the trained run settles').toMatch(/^(SUCCESS|FAILURE)$/);
            if (attempt.status === 'SUCCESS') {
              trained = {
                ...LEVEL_RUNS.STUCK[5],
                status: 'SUCCESS',
                qualityScore: attempt.qualityScore,
                speedScore: attempt.speedScore,
                combinedScore: attempt.combinedScore ?? 0,
              };
            }
            const replay = expectStatus(await stuck.get<AttemptReplay>(`/player/attempts/${attempt.id}/replay`), 200, 'replay');
            expect.soft(replay.scene.practiceScenes, 'V5-14 practice scenes').toHaveLength(2);
            expect.soft(replay.steps.filter((step) => (step.state.data.map ?? 0) !== 0), 'V5-14 steps off the scored map').toHaveLength(0);
          }
          await stuck.prepare(STUCK);
          await threeFailed('V5-14', stuck, runsLeft);
        });

        await test.step('V5-15 nothing to open after level 5', async () => {
          await expect.soft(home.unlockButtons(), 'V5-15 no unlock button').toHaveCount(0);
          await expect.soft(home.controlButtons(), 'V5-15 controls').toHaveCount(3);
          const again = await teacherApi.command(session.sessionId, 'unlock', { stage: 5 });
          expect.soft(again.status, 'V5-15 unlock of stage 5').toBe(409);
          expect.soft(code(again), 'V5-15 unlock of stage 5 code').toBe('ILLEGAL_TRANSITION');
          const beyond = await teacherApi.command(session.sessionId, 'unlock', { stage: 6 });
          expect.soft([400, 409], 'V5-15 unlock of stage 6').toContain(beyond.status);
          const snapshot = await walker.snapshot();
          expect.soft([snapshot.session.status, snapshot.stage], 'V5-15 session').toEqual(['ACTIVE', 5]);
        });

        await test.step('V5-16 analytics per level', async () => {
          const counts = [0, 2, 1, 1, trained === undefined ? 2 : 3];
          await soft
            .poll(async () => (await teacherApi.dashboard(session.sessionId)).analytics.stageSuccessCounts, {
              intervals: [...POLL.intervals],
              timeout: WAIT.live * 3,
              message: 'V5-16 stageSuccessCounts',
            })
            .toEqual(counts);
          await home.open();
          for (const label of ['Пройшли етап 3', 'Пройшли етап 4']) {
            await expect.soft(home.analyticsLine(label), `V5-16 ${label}`).toHaveText(new RegExp(`${label}\\s*1$`), { timeout: WAIT.live * 3 });
          }
          await expect.soft(home.analytics().getByText(/^Пройшли етап \d$/), 'V5-16 lines').toHaveCount(5);
        });

        const final = [
          ...table(5).slice(0, 2),
          trained === undefined ? nothing('Stuck') : expected('Stuck', { 5: trained }, 5),
        ];

        await test.step('V5-17 finished at level 5: the final table over five levels', async () => {
          await finishByButton('V5-17', home, walker);
          await expectFinal('V5-17', walker, read, 6, final);
        });

        await test.step('V5-18 the three roles read one final state', async () => {
          await expect.soft(play.finalStages(), 'V5-18 rows').toHaveText(Object.values(TITLES).map((title) => `${title}: результат`), { timeout: 5000 });
          await expect.soft(play.finalOverall(), 'V5-18 overall').toContainText(shown(at(final, 0).overall));
          await expect.soft(play.finalPlace('Місце в загальному рейтингу'), 'V5-18 place').toContainText('1 з 3');
          const header = screen.text('Фінал · етапів: 5');
          await expect.soft(header, 'V5-18 header').toBeVisible({ timeout: 5000 });
          if (await header.isVisible()) await softly('V5-18 header inside', () => expectInside(projector, header));
          await expect.soft(screen.winners(), 'V5-18 winners').toBeVisible();
          await expect.soft(screen.row(screen.overallTable(), 'Walker'), 'V5-18 projector Walker').toContainText(shown(at(final, 0).overall));
          await expect.soft(screen.row(screen.overallTable(), 'Direct'), 'V5-18 projector Direct').toContainText(shown(at(final, 1).overall));
          await expectTeacherBoard('V5-18', teacher, home, [
            ['Walker', shown(at(final, 0).overall)],
            ['Direct', shown(at(final, 1).overall)],
          ]);
        });

        await test.step('V5-19 the history of five levels and the zone in a replay', async () => {
          const history = new HistoryPage(phone);
          await history.open();
          await expect.soft(history.rows(), 'V5-19 rows').toHaveCount(4);
          for (const title of [TITLES[2], TITLES[3], TITLES[4], TITLES[5]]) {
            await expect.soft(history.rows().filter({ hasText: `${title}: Спроба 1` }), `V5-19 ${title}`).toHaveCount(1);
          }
          const link = history.rows().filter({ hasText: `${TITLES[4]}: Спроба 1` }).getByRole('link');
          if (await link.isVisible()) {
            await link.click();
            await expect.soft(new ReplayPage(phone).heading(), 'V5-19 replay').toHaveText('Спроба 1');
            await expect.soft(play.goalZone(), 'V5-19 zone').toBeVisible();
          }
        });
      });
    },
  );
});
