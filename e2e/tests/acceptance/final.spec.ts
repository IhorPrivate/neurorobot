import { expectStatus } from '../../fixtures/api';
import { REF_DIRECT, REF_HAZARD, TURNING, type ReferenceModel } from '../../fixtures/models';
import { expect, test } from '../../fixtures/roles';
import type { AttemptList, LeaderboardView } from '../../fixtures/types';
import { AdminBoardPage } from '../../pages/AdminBoardPage';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { PlayPage } from '../../pages/PlayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { expectMainFits } from '../../support/layout';
import { POLL, WAIT } from '../../support/poll';

/*
 * Row A46-1 of the feature 16 test plan: the final table is frozen at "Завершити заняття". Scores in
 * the UI have one decimal and a comma: 40.667 is «40,7».
 */

/** The item at `index`; arrays are indexed under `noUncheckedIndexedAccess`. */
function at<T>(items: readonly T[], index: number): T {
  const item = items[index];
  if (item === undefined) throw new Error(`no item at index ${String(index)}`);
  return item;
}

function shown(value: number): string {
  return value.toFixed(1).replace('.', ',');
}

test.describe('A46-1 the final table is fixed', () => {
  test.use({
    sessionStage: 2,
    pupilCount: 4,
    pupilNames: { list: [{ alias: 'Hazard' }, { alias: 'Direct' }, { alias: 'Turning' }, { alias: 'Runner' }] },
  });

  // Red when ScoreSessionListener does not store the final table at finish: GET answers the live table with final: false.
  test(
    'A46-1 finish aborts the running run, freezes the table, shows the podium, the places and the final page',
    { tag: ['@stack', '@acceptance', '@p46'] },
    async ({ teacher, pupils, pupilApis, projector, teacherApi, session }) => {
      await projector.setViewportSize({ width: 1920, height: 1080 });
      const screen = new ScreenPage(projector);
      const home = new AdminHomePage(teacher);
      const plays = pupils.map((page) => new PlayPage(page));
      const [hazard, direct, turning, runner] = pupilApis;
      if (hazard === undefined || direct === undefined || turning === undefined || runner === undefined) throw new Error('four pupils expected');
      const expectedOverall: [string, number][] = [
        ['Hazard', REF_HAZARD.expected.combinedScore / 2],
        ['Direct', REF_DIRECT.expected.combinedScore / 2],
        ['Turning', TURNING.expected.combinedScore / 2],
      ];

      await test.step('three runs settled, the live table has them in order', async () => {
        const models: [typeof hazard, ReferenceModel][] = [
          [hazard, REF_HAZARD],
          [direct, REF_DIRECT],
          [turning, TURNING],
          [runner, REF_DIRECT],
        ];
        await Promise.all(models.map(([pupil, model]) => pupil.prepare(model)));
        await Promise.all(models.slice(0, 3).map(([pupil]) => pupil.runAttempt()));
        await expect
          .poll(async () => (await teacherApi.leaderboard(session.sessionId)).overall.slice(0, 3).map((row) => row.alias), {
            intervals: [...POLL.intervals],
            timeout: WAIT.live * 2,
          })
          .toEqual(['Hazard', 'Direct', 'Turning']);
        await Promise.all([home.open(), ...plays.map((play) => play.open())]);
        await expect(home.finish()).toBeEnabled();
      });

      const running = await test.step('a fourth run is going when the teacher finishes', async () => {
        await home.finish().click();
        await expect(home.confirmDialog('Завершити заняття?')).toBeVisible();
        const started = expectStatus(await runner.startAttempt(), 201, 'runner starts');
        await home.confirmYes().click();
        return started.attempt.id;
      });

      let frozen: LeaderboardView | undefined;
      await test.step('the running attempt is ABORTED, the table is frozen and identical on every read', async () => {
        await expect(home.status('Заняття завершено')).toBeVisible({ timeout: 5000 });
        await expect
          .poll(async () => {
            const list = expectStatus(await runner.get<AttemptList>('/player/attempts'), 200, 'attempts');
            const attempt = list.items.find((item) => item.id === running);
            return `${attempt?.status ?? 'MISSING'}/${attempt?.endReason ?? ''}`;
          }, { intervals: [...POLL.intervals], timeout: 5000 })
          .toBe('ABORTED/SESSION_FINISHED');
        await expect.poll(async () => (await teacherApi.leaderboard(session.sessionId)).final, { intervals: [...POLL.intervals], timeout: 5000 }).toBe(true);
        frozen = await teacherApi.leaderboard(session.sessionId);
        const again = await teacherApi.leaderboard(session.sessionId);
        expect(again).toEqual(frozen);
        expect(frozen.final).toBe(true);
        expect(frozen.preliminary).toBe(false);
        for (const [alias, value] of expectedOverall) {
          const row = frozen.overall.find((item) => item.alias === alias);
          expect(Math.abs((row?.overallScore ?? Number.NaN) - value), `${alias} overall`).toBeLessThanOrEqual(0.001);
        }
        expect(frozen.overall.map((row) => row.alias).slice(0, 3)).toEqual(['Hazard', 'Direct', 'Turning']);
      });

      await test.step('pupils see their places out of 4', async () => {
        for (const [index, place] of ['1 з 4', '2 з 4', '3 з 4'].entries()) {
          const play = at(plays, index);
          await expect(play.finalHeading()).toBeVisible({ timeout: 5000 });
          await expect(play.finalPlace('Місце в загальному рейтингу')).toContainText(place);
        }
      });

      await test.step('Runner, with no successful run, reads «Успіхи на тренуванні» with a percent or the no-number line and no place', async () => {
        const page = at(pupils, 3);
        // the server's side first: the own snapshot of the pupil without a success holds a final standing and no scored stage
        await expect
          .poll(async () => {
            const snapshot = await runner.snapshot();
            return { standing: snapshot.scores.finalStanding !== null, stages: snapshot.scores.stages.length };
          }, { intervals: [...POLL.intervals], timeout: 5000 })
          .toEqual({ standing: true, stages: 0 });
        await expect(at(plays, 3).finalHeading()).toBeVisible({ timeout: 5000 });
        const main = page.getByRole('main');
        await expect(main.getByText('Успіхи на тренуванні', { exact: true })).toBeVisible();
        await expect(main).toContainText(/Робот дійшов до фінішу в \d+ % тренувальних епізодів|Цього разу без фінішу\. Нейромережі вчаться поступово — це нормально\./);
        await expect(main).not.toContainText(/\d+ з 4/);
      });

      await test.step('the projector shows the podium in one row and the final table, also after a reload', async () => {
        await expect(screen.winners()).toBeVisible({ timeout: 5000 });
        await expect(screen.finalPending()).toBeHidden();
        const cards = screen.podiumCards();
        await expect(cards).toHaveCount(3);
        const tops = new Set<number>();
        for (let index = 0; index < 3; index += 1) tops.add(Math.round((await cards.nth(index).boundingBox())?.y ?? -1));
        expect(tops.size, 'the podium is one row').toBe(1);
        await expect(screen.overallTable()).toContainText('Підсумок');
        await expectMainFits(projector);
        const rows = screen.rows(screen.overallTable());
        await expect(rows).toHaveCount(4);
        const before = await rows.allInnerTexts();
        expect(before[0]).toContain(shown(50));

        await projector.reload();
        await expect(screen.winners()).toBeVisible({ timeout: 5000 });
        await expect(rows).toHaveCount(4);
        await expect.poll(() => rows.allInnerTexts(), { intervals: [...POLL.intervals], timeout: 5000 }).toEqual(before);
      });

      await test.step('a start after the finish is refused', async () => {
        const refused = await direct.startAttempt();
        expect(refused.status).toBe(409);
      });

      await test.step('the teacher opens "Підсумки заняття" with the same final values', async () => {
        await home.open();
        await home.status('Заняття завершено').waitFor();
        await teacher.getByRole('link', { name: 'Підсумки заняття' }).click();
        const board = new AdminBoardPage(teacher);
        await expect(board.heading()).toBeVisible();
        await expect(board.label(board.overall())).toContainText('Підсумок');
        for (const [alias, value] of expectedOverall) await expect(board.score(board.overall(), alias)).toHaveText(shown(value));
      });
    },
  );
});
