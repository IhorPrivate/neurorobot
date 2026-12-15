import { expectStatus } from '../../fixtures/api';
import { REF_DIRECT, SLOW_CLEAN } from '../../fixtures/models';
import { PupilApi } from '../../fixtures/pupil';
import { expect, test } from '../../fixtures/roles';
import type { AttemptList, AttemptReplay, LeaderboardView, PlayerSnapshot } from '../../fixtures/types';
import { AdminBoardPage } from '../../pages/AdminBoardPage';
import { HistoryPage } from '../../pages/HistoryPage';
import { PlayPage } from '../../pages/PlayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { POLL, WAIT } from '../../support/poll';

/*
 * Scores and the table: A32-1 (name and look do not change results) and A37-1 (the best attempt is one record).
 * The board shows a score with one decimal and a comma (`formatScore`): 47 is "47,0".
 */

/** Scores are compared with a tolerance of 0.001. */
function near(actual: number | null | undefined, expected: number): boolean {
  return actual !== null && actual !== undefined && Math.abs(actual - expected) <= 0.001;
}

test.describe('A32-1 name and look do not change results', () => {
  test.use({ pupilCount: 0, sessionStage: 2 });

  test('A32-1 equal runs of two pupils are equal; ties go to who reached the score first, not to the alias', { tag: ['@stack', '@acceptance', '@p32'] }, async ({
    playwright,
    baseURL,
    session,
    teacher,
    teacherApi,
  }) => {
    const base = baseURL ?? '';
    const yana = await PupilApi.join(playwright, base, session.joinCode, {
      alias: 'Яна',
      robotName: 'Робот Яны',
      avatar: { bodyColor: 'CORAL', eyeStyle: 'VISOR', detail: 'BOLTS' },
    });
    const anya = await PupilApi.join(playwright, base, session.joinCode, {
      alias: 'Аня',
      robotName: 'Бот Ани',
      avatar: { bodyColor: 'MINT', eyeStyle: 'PIXEL', detail: 'STRIPES' },
    });
    try {
      expect(yana.info.robotName).not.toBe(anya.info.robotName);

      const [first, second] = await test.step('both run REF_DIRECT, Яна first', async () => {
        await yana.prepare(REF_DIRECT);
        await anya.prepare(REF_DIRECT);
        const one = await yana.runAttempt();
        const two = await anya.runAttempt();
        return [one, two] as const;
      });

      await test.step('ticks, counters and scores are equal', () => {
        for (const run of [first, second]) {
          expect(run.status).toBe('SUCCESS');
          expect(run.simulatedTicks).toBe(REF_DIRECT.expected.ticks);
          expect(run.collisions).toBe(0);
          expect(run.dangerousDecisions).toBe(2);
          expect(run.otherMistakes).toBe(0);
          expect(near(run.qualityScore, 88)).toBe(true);
          expect(near(run.speedScore, 100)).toBe(true);
          expect(near(run.combinedScore, 94)).toBe(true);
        }
      });

      await test.step('the replays are equal step by step', async () => {
        const one = expectStatus(await yana.get<AttemptReplay>(`/player/attempts/${first.id}/replay`), 200, 'replay of Яна');
        const two = expectStatus(await anya.get<AttemptReplay>(`/player/attempts/${second.id}/replay`), 200, 'replay of Аня');
        const shape = (replay: AttemptReplay): unknown[] =>
          replay.steps.map((step) => ({ no: step.stepNo, observation: step.observation, action: step.action, events: step.events, state: step.state }));
        expect(one.steps).toHaveLength(REF_DIRECT.expected.ticks);
        expect(shape(one)).toEqual(shape(two));
      });

      await test.step('the places follow the finish order: Яна 1, Аня 2', async () => {
        await expect
          .poll(async () => (await teacherApi.leaderboard(session.sessionId)).overall.length, { intervals: [...POLL.intervals], timeout: WAIT.live * 3 })
          .toBe(2);
        const board = await teacherApi.leaderboard(session.sessionId);
        const rows = [...board.overall].sort((a, b) => a.position - b.position);
        expect(rows.map((row) => row.alias)).toEqual(['Яна', 'Аня']);
        expect(rows.map((row) => row.position)).toEqual([1, 2]);
        for (const row of rows) expect(near(row.overallScore, 47)).toBe(true);

        const page = new AdminBoardPage(teacher);
        await page.open();
        await expect(page.rows(page.overall()).nth(0)).toContainText('Яна');
        await expect(page.rows(page.overall()).nth(1)).toContainText('Аня');
      });
    } finally {
      await yana.dispose();
      await anya.dispose();
    }
  });
});

test.describe('A37-1 the best attempt is one record', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test('A37-1 quality and speed come from the best attempt as a whole, on the phone, the teacher\'s board and the projector', { tag: ['@stack', '@acceptance', '@p37'] }, async ({
    pupils,
    pupilApis,
    pupilInfos,
    teacher,
    teacherApi,
    projector,
    session,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    const [info] = pupilInfos;
    if (page === undefined || pupil === undefined || info === undefined) throw new Error('no pupil');

    await test.step('run 1: REF_DIRECT (94 = 88 / 100); run 2: the hazard sensor and SLOW_CLEAN (93.333 = 100 / 86.667)', async () => {
      await pupil.prepare(REF_DIRECT);
      const one = await pupil.runAttempt();
      expect(near(one.combinedScore, 94)).toBe(true);
      await pupil.prepare(SLOW_CLEAN);
      const two = await pupil.runAttempt();
      expect(near(two.combinedScore, 93.333)).toBe(true);
      expect(near(two.qualityScore, 100)).toBe(true);
      expect(near(two.speedScore, 86.667)).toBe(true);
    });

    await test.step('REST: run 1 is the best, the stage score is its 88 / 100, the table is 47 / 44 / 50', async () => {
      const list = expectStatus(await pupil.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
      const byNumber = [...list.items].sort((a, b) => a.attemptNo - b.attemptNo);
      expect(byNumber.map((item) => item.best)).toEqual([true, false]);

      const snapshot: PlayerSnapshot = await pupil.snapshot();
      const stage = snapshot.scores.stages.find((item) => item.stageNo === 2);
      expect(stage?.attemptNo).toBe(1);
      expect(near(stage?.quality, 88)).toBe(true);
      expect(near(stage?.speed, 100)).toBe(true);
      expect(near(stage?.combined, 94)).toBe(true);

      await expect
        .poll(async () => (await teacherApi.leaderboard(session.sessionId)).overall[0]?.overallScore ?? -1, { intervals: [...POLL.intervals], timeout: WAIT.live * 3 })
        .toBeCloseTo(47, 2);
      const board: LeaderboardView = await teacherApi.leaderboard(session.sessionId);
      expect(near(board.overall[0]?.overallScore, 47)).toBe(true);
      expect(near(board.quality[0]?.value, 44)).toBe(true);
      expect(near(board.speed[0]?.value, 50)).toBe(true);
    });

    await test.step('the history of the phone marks run 1 as the best', async () => {
      const play = new PlayPage(page);
      await play.open();
      await play.openTab('История');
      const history = new HistoryPage(page);
      await expect(history.rows()).toHaveCount(2);
      await expect(history.bestRow()).toHaveCount(1);
      await expect(history.bestRow()).toContainText('Попытка 1');
    });

    await test.step('the teacher\'s board shows 47,0 / 44,0 / 50,0', async () => {
      const board = new AdminBoardPage(teacher);
      await board.open();
      await expect(board.score(board.overall(), info.alias)).toHaveText('47,0');
      await expect(board.score(board.quality(), info.alias)).toHaveText('44,0');
      await expect(board.score(board.speed(), info.alias)).toHaveText('50,0');
    });

    await test.step('the projector shows the same numbers', async () => {
      const screen = new ScreenPage(projector);
      await expect(screen.row(screen.overallTable(), info.alias)).toContainText('47,0', { timeout: WAIT.live * 3 });
      await expect(screen.row(screen.qualityTable(), info.alias)).toContainText('44,0');
      await expect(screen.row(screen.speedTable(), info.alias)).toContainText('50,0');
    });
  });
});
