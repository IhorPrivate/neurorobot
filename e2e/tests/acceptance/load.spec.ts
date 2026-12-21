import { expectStatus } from '../../fixtures/api';
import { REF_DIRECT } from '../../fixtures/models';
import { PupilApi } from '../../fixtures/pupil';
import { expect, test } from '../../fixtures/roles';
import type { AttemptDto, AttemptList } from '../../fixtures/types';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { ScreenPage } from '../../pages/ScreenPage';
import { watchRequestRate, watchResponses } from '../../support/net';
import { expectStable, POLL, WAIT } from '../../support/poll';
import { measure } from '../../support/timing';

/*
 * Rows L1 to L3 of the feature 16 test plan: 30 pupils from one address. The browser side is the
 * teacher's page and the projector; the pupils are REST clients (plan 12: 30 real browsers do not fit a runner).
 */

const PUPILS = 30;
/**
 * The per-principal limit of production (`authenticated-per-minute` in application.yaml). `e2e/stack.env` raises it for the stack, where
 * every test shares one teacher, so L2 counts the teacher page's requests against it instead of waiting for a 429.
 */
const TEACHER_REQUESTS_PER_MINUTE = 120;

/** The item at `index`; arrays are indexed under `noUncheckedIndexedAccess`. */
function at<T>(items: readonly T[], index: number): T {
  const item = items[index];
  if (item === undefined) throw new Error(`no item at index ${String(index)}`);
  return item;
}

/** Every attempt of every pupil, one read per pupil, all together. */
async function attemptsOf(pupils: readonly PupilApi[]): Promise<AttemptDto[][]> {
  return Promise.all(pupils.map(async (pupil) => expectStatus(await pupil.get<AttemptList>('/player/attempts'), 200, `attempts of ${pupil.info.alias}`).items));
}

test.describe('L1 30 joins from one address', () => {
  // The default join limit (40 a minute) lets 30 joins pass: L1 is red only with NEUROROBOT_RATE_JOIN=10 in e2e/stack.env (429 after 10).
  test(
    'L1 30 joins at once are all accepted, the teacher and the projector count 30',
    { tag: ['@stack', '@acceptance', '@p31', '@load'] },
    async ({ session, teacherApi, projector, playwright, baseURL }) => {
      const joined: PupilApi[] = [];
      try {
        await test.step('30 REST joins together: all 201', async () => {
          // PupilApi.join throws unless the answer is 201
          joined.push(
            ...(await Promise.all(
              Array.from({ length: PUPILS }, (_unused, index) =>
                PupilApi.join(playwright, baseURL ?? '', session.joinCode, { alias: `Pupil ${String(index + 1).padStart(2, '0')}` }),
              ),
            )),
          );
          expect(joined).toHaveLength(PUPILS);
        });

        await test.step('the dashboard lists 30 participants', async () => {
          const dashboard = await teacherApi.dashboard(session.sessionId);
          expect(dashboard.participants).toHaveLength(PUPILS);
          expect(dashboard.analytics.participantCount).toBe(PUPILS);
        });

        await test.step('the projector shows «Підключилися: 30»', async () => {
          await expect(new ScreenPage(projector).headCount(PUPILS)).toBeVisible({ timeout: WAIT.live * 2 });
        });
      } finally {
        await Promise.all(joined.map((pupil) => pupil.dispose()));
      }
    },
  );
});

test.describe('L2 30 pupils running at once', () => {
  test.use({ sessionStage: 2, pupilCount: PUPILS });

  // Red when AttemptAbortListener does not abort attempts on SessionFinished: the second round is still RUNNING after the finish.
  test(
    'L2 pause, resume and finish with 30 running attempts, the teacher page stays within its limits',
    { tag: ['@stack', '@acceptance', '@p39', '@load'] },
    async ({ teacher, projector, pupilApis }) => {
      test.setTimeout(240_000);
      const home = new AdminHomePage(teacher);
      const screen = new ScreenPage(projector);
      const trouble = watchResponses(
        teacher,
        (response) => response.status() === 429 || (response.request().method() === 'POST' && response.url().includes('/admin/sessions/') && response.status() >= 400),
      );
      const teacherCalls = watchRequestRate(teacher, (request) => new URL(request.url()).pathname.startsWith('/api/'));

      const startAll = async (): Promise<string[]> =>
        Promise.all(pupilApis.map(async (pupil) => expectStatus(await pupil.startAttempt(), 201, `${pupil.info.alias} starts`).attempt.id));

      await test.step('30 pupils with REF_DIRECT, the teacher page and the projector are open', async () => {
        await Promise.all(pupilApis.map((pupil) => pupil.prepare(REF_DIRECT)));
        await home.open();
        await expect(home.participantRows()).toHaveCount(PUPILS, { timeout: 15_000 });
        await expect(home.pause()).toBeEnabled();
        await expect(screen.overallTable()).toBeVisible();
      });

      const firstRound = await test.step('30 runs start together', startAll);

      await test.step('"Пауза для всіх": all 30 snapshots are paused within the budget, the steps stand still', async () => {
        const { ms } = await measure('30 snapshots paused', async () => {
          await home.pause().click();
          await expect
            .poll(async () => (await Promise.all(pupilApis.map((pupil) => pupil.snapshot()))).filter((snapshot) => snapshot.session.paused).length, {
              intervals: [500],
              timeout: WAIT.live,
            })
            .toBe(PUPILS);
        });
        expect(ms, 'budget of the pause').toBeLessThanOrEqual(WAIT.live);
        const steps = async (): Promise<number[]> =>
          Promise.all([0, 7, 14, 21, 28].map(async (index) => (await at(pupilApis, index).snapshot()).activeAttempt?.stepNo ?? -1));
        const now = await steps();
        expect(Math.max(...now), 'the runs were still going when the pause landed').toBeGreaterThanOrEqual(0);
        // one tick window: 350 ms of level 2, with the slack of two polls
        await expectStable(steps, 1500);
      });

      await test.step('"Продовжити": all 30 settle with SUCCESS and 94', async () => {
        await home.resume().click();
        // 60 s, not the default 25: run 1 left two of 30 runs RUNNING after 25 s; the measured time tells a stall from a slow ticker
        const settled = await measure('30 runs settle after the resume', async () =>
          Promise.all(pupilApis.map((pupil, index) => pupil.waitAttempt(at(firstRound, index), 60_000))),
        ).then((timed) => timed.result);
        for (const attempt of settled) {
          expect(attempt.status).toBe('SUCCESS');
          expect(attempt.simulatedTicks).toBe(REF_DIRECT.expected.ticks);
          expect(Math.abs((attempt.combinedScore ?? Number.NaN) - REF_DIRECT.expected.combinedScore)).toBeLessThanOrEqual(0.001);
        }
      });

      await test.step('the projector shows all 30 rows over its pages', async () => {
        const seen = new Set<string>();
        await expect
          .poll(
            async () => {
              for (const cell of await screen.rows(screen.overallTable()).locator('td:nth-child(2)').allTextContents()) seen.add(cell);
              return seen.size;
            },
            { intervals: [1000], timeout: 45_000, message: 'aliases seen over the pages' },
          )
          .toBe(PUPILS);
      });

      await test.step('30 runs again, "Завершити заняття": all ABORTED SESSION_FINISHED within the budget', async () => {
        await home.finish().click();
        await expect(home.confirmDialog('Завершити заняття?')).toBeVisible();
        const secondRound = await startAll();
        const { ms } = await measure('30 attempts aborted by the finish', async () => {
          await home.confirmYes().click();
          await expect
            .poll(
              async () => {
                const all = await attemptsOf(pupilApis);
                return all.filter((items, index) => {
                  const attempt = items.find((item) => item.id === at(secondRound, index));
                  return attempt?.status === 'ABORTED' && attempt.endReason === 'SESSION_FINISHED';
                }).length;
              },
              { intervals: [500], timeout: 5000 },
            )
            .toBe(PUPILS);
        });
        expect(ms, 'budget of the finish').toBeLessThanOrEqual(5000);
      });

      await test.step('the teacher page saw no 429 and no failed command, and stayed within the per-principal limit', () => {
        expect(trouble.list().map((response) => `${String(response.status())} ${response.url()}`)).toEqual([]);
        expect(teacherCalls.busiestMinute(), 'API requests of the teacher page in its busiest minute').toBeLessThanOrEqual(TEACHER_REQUESTS_PER_MINUTE);
      });
    },
  );
});

test.describe('L3 unlock with 30 running', () => {
  test.use({ sessionStage: 1, pupilCount: PUPILS });

  // Red when AttemptAbortListener ignores StageUnlocked: the runs go on and settle by themselves after the unlock.
  test(
    'L3 unlock aborts the running level-1 attempts with STAGE_CLOSED and opens stage 2 for all',
    { tag: ['@stack', '@acceptance', '@p40', '@load'] },
    async ({ pupilApis, teacherApi, session }) => {
      test.setTimeout(120_000);
      let before = new Set<string>();
      const ids = await test.step('30 runs start together', async () =>
        Promise.all(pupilApis.map(async (pupil) => expectStatus(await pupil.startAttempt(), 201, `${pupil.info.alias} starts`).attempt.id)));

      await test.step('the runs that are still going just before the unlock', async () => {
        const all = await attemptsOf(pupilApis);
        before = new Set(all.flat().filter((attempt) => attempt.status === 'RUNNING').map((attempt) => attempt.id));
        expect(before.size, 'runs still going before the unlock').toBeGreaterThan(0);
      });

      const unlocked = await test.step('unlock, then no attempt is RUNNING within the budget', async () => {
        const answer = await teacherApi.command(session.sessionId, 'unlock');
        expect(answer.status).toBe(200);
        const { ms } = await measure('no attempt RUNNING after the unlock', async () => {
          await expect
            .poll(async () => (await attemptsOf(pupilApis)).flat().filter((attempt) => attempt.status === 'RUNNING').length, {
              intervals: [500],
              timeout: 5000,
            })
            .toBe(0);
        });
        expect(ms, 'budget of the unlock').toBeLessThanOrEqual(5000);
        return answer.body;
      });

      await test.step('every attempt that was running is ABORTED STAGE_CLOSED (or had finished before the unlock)', async () => {
        const all = (await attemptsOf(pupilApis)).flat();
        for (const id of before) {
          const attempt = all.find((item) => item.id === id);
          expect(attempt, `attempt ${id}`).toBeDefined();
          if (attempt === undefined) continue;
          if (attempt.status === 'ABORTED') expect(attempt.endReason).toBe('STAGE_CLOSED');
          else expect(Date.parse(attempt.finishedAt ?? '9999-01-01T00:00:00Z'), `attempt ${id} ended by itself after the unlock`).toBeLessThanOrEqual(Date.parse(unlocked.serverTime));
        }
        expect(ids).toHaveLength(PUPILS);
      });

      await test.step('every pupil is at stage 2 with 0 of 3', async () => {
        await expect
          .poll(async () => (await Promise.all(pupilApis.map((pupil) => pupil.snapshot()))).filter((snapshot) => snapshot.stage === 2 && snapshot.attemptsUsed === 0).length, {
            intervals: [...POLL.intervals],
            timeout: WAIT.live,
          })
          .toBe(PUPILS);
      });
    },
  );
});
