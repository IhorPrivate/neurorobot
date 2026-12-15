import { expectStatus, teacherCredentials } from '../../fixtures/api';
import { REF_DIRECT } from '../../fixtures/models';
import { expect, test } from '../../fixtures/roles';
import type { ModelDiffResponse, ModelHistory } from '../../fixtures/types';
import { AdminBoardPage } from '../../pages/AdminBoardPage';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { AdminInspectorPage } from '../../pages/AdminInspectorPage';
import { AdminLoginPage } from '../../pages/AdminLoginPage';
import { HistoryPage } from '../../pages/HistoryPage';
import { PlayPage } from '../../pages/PlayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { loseNextAnswer, loseNextRequest } from '../../support/net';
import { expectStable, POLL, WAIT } from '../../support/poll';
import { measure } from '../../support/timing';

/*
 * Rows A39-1 to A39-3 and A40-1 to A40-4 of the feature 16 test plan: the teacher's controls
 * (pause, unlock, finish), the inspector, the lesson timer and the teacher's login in the middle of
 * a lesson, on the real stack. Set-up goes through REST; the controls, their confirm dialogs and the
 * inspector are driven through the UI. The scores the UI shows have one decimal and a comma
 * (`utils/scoreFormat.ts`): 94 is «94,0».
 */

/** The item at `index`; the arrays of fixtures are indexed under `noUncheckedIndexedAccess`. */
function at<T>(items: readonly T[], index: number): T {
  const item = items[index];
  if (item === undefined) throw new Error(`no item at index ${String(index)}`);
  return item;
}

/** A score as the UI writes it: one decimal, a comma. */
function shown(value: number): string {
  return value.toFixed(1).replace('.', ',');
}

/** Scores are compared with a tolerance of 0.001. */
function expectScore(actual: number | null, expected: number, what: string): void {
  expect(actual, what).not.toBeNull();
  expect(Math.abs((actual ?? Number.NaN) - expected), `${what}: expected ${String(expected)}, got ${String(actual)}`).toBeLessThanOrEqual(0.001);
}

/** The seconds of «Минуло m:ss» on the teacher's home page. */
async function elapsedSeconds(home: AdminHomePage): Promise<number> {
  await expect(home.elapsed()).toContainText(/\d+:\d{2}/);
  const match = /(\d+):(\d{2})/.exec(await home.elapsed().innerText());
  if (match === null) throw new Error('the timer shows no time');
  return Number(match[1]) * 60 + Number(match[2]);
}

test.describe('A39-1 pause, look, continue without loss', () => {
  test.use({ sessionStage: 2, pupilCount: 2 });

  // Red when AttemptTicker keeps ticking while the session is paused: the step number moves inside the stable window.
  test(
    'A39-1 a pause freezes the run, the inspector shows the pupil, "Продовжити" settles everything without loss',
    { tag: ['@stack', '@acceptance', '@p39'] },
    async ({ teacher, pupils, pupilApis, session, teacherApi }) => {
      const runner = at(pupilApis, 0);
      const trainee = at(pupilApis, 1);
      const [runnerPlay, traineePlay] = pupils.map((page) => new PlayPage(page));
      if (runnerPlay === undefined || traineePlay === undefined) throw new Error('two pupil pages expected');
      const home = new AdminHomePage(teacher);
      const message = 'Дивимось на дошку: розбираємо приклад';

      await test.step('two pupils at stage 2, the teacher on the panel', async () => {
        await runner.prepare(REF_DIRECT);
        await Promise.all([runnerPlay.open(), traineePlay.open(), home.open()]);
        await expect(runnerPlay.level('Тренер')).toBeVisible();
        await expect(traineePlay.level('Тренер')).toBeVisible();
        await expect(home.pause()).toBeEnabled();
        await expect(home.participant(runner.info.alias)).toBeVisible();
      });

      const run = await test.step('a run and a training job are going', async () => {
        const started = expectStatus(await runner.startAttempt(), 201, 'runner starts the attempt');
        const job = expectStatus(await trainee.train('train.medium', 'EXPLORER'), 202, 'trainee starts train.medium');
        return { started, job };
      });

      await test.step('the teacher pauses with a message; both phones show it and lock the controls', async () => {
        await home.pauseMessage().fill(message);
        const { ms } = await measure('pause reaches the phones', async () => {
          await home.pause().click();
          await expect(runnerPlay.pauseOverlay().filter({ hasText: message })).toBeVisible({ timeout: WAIT.live });
          await expect(traineePlay.pauseOverlay().filter({ hasText: message })).toBeVisible({ timeout: WAIT.live });
        });
        expect(ms, 'budget of the pause').toBeLessThanOrEqual(WAIT.live);
        await expect(traineePlay.pauseLock()).toBeVisible();
        await expect(traineePlay.startAttempt()).toBeDisabled();
        await expect(runnerPlay.startAttempt()).toBeDisabled();
        // the panel's pause notice shows the teacher's message when there is one; the status heading always says «Пауза»
        await expect(home.status(/Пауза/)).toBeVisible();
      });

      const before = await test.step('values read during the pause', async () => {
        const paused = await runner.snapshot();
        expect(paused.session.paused).toBe(true);
        return {
          runnerBalance: paused.walletBalance,
          traineeBalance: (await trainee.snapshot()).walletBalance,
          runnerVersions: expectStatus(await runner.get<ModelHistory>('/player/model/versions'), 200, 'runner versions').items.length,
          traineeVersions: expectStatus(await trainee.get<ModelHistory>('/player/model/versions'), 200, 'trainee versions').items.length,
          stepNo: paused.activeAttempt?.stepNo ?? -1,
        };
      });

      await test.step('the run does not step while the session is paused', async () => {
        // The run has to be in the middle for the claim to mean something: a run already over means the pause came too late.
        expect(before.stepNo, 'the run was still going when the pause landed').toBeGreaterThanOrEqual(0);
        const left = Math.max(REF_DIRECT.expected.ticks - before.stepNo, 1);
        const window = Math.max(1500, left * run.started.tickIntervalMs);
        await expectStable(async () => (await runner.snapshot()).activeAttempt?.stepNo ?? -1, window);
      });

      await test.step('the teacher opens the pupil in the inspector: model and attempts are visible', async () => {
        const inspector = new AdminInspectorPage(teacher);
        await home.inspectorLink(runner.info.alias).click();
        await expect(inspector.heading()).toHaveText(runner.info.alias);
        await expect(inspector.model()).toBeVisible();
        await expect(inspector.graph()).toBeVisible();
        await expect(inspector.attempts()).toBeVisible();
        await expect(inspector.attemptRows()).toHaveCount(1);
        await expect(inspector.readOnly()).toBeVisible();
        await inspector.back().click();
        await expect(home.resume()).toBeEnabled();
      });

      await test.step('"Продовжити": the run settles at 13 ticks with 94, the job completes', async () => {
        await home.resume().click();
        const settled = await runner.waitAttempt(run.started.attempt.id);
        expect(settled.status).toBe('SUCCESS');
        expect(settled.simulatedTicks).toBe(REF_DIRECT.expected.ticks);
        expectScore(settled.combinedScore, REF_DIRECT.expected.combinedScore, 'combined score');
        await expect(runnerPlay.score('Бали')).toContainText(shown(REF_DIRECT.expected.combinedScore));

        const job = await trainee.waitJob(run.job.job.id);
        expect(job.status).toBe('COMPLETED');
        expect(job.strategy).toBe('EXPLORER');

        const runnerAfter = await runner.snapshot();
        expect(runnerAfter.walletBalance, 'runner balance: only the coins of the run were added').toBe(before.runnerBalance + (settled.coinsEarned ?? 0));
        expect((await trainee.snapshot()).walletBalance, 'trainee balance: the job was paid once').toBe(before.traineeBalance);
        const runnerVersions = expectStatus(await runner.get<ModelHistory>('/player/model/versions'), 200, 'runner versions').items;
        expect(runnerVersions, 'runner model versions').toHaveLength(before.runnerVersions);
        // The job may have finished before the values were read; if not, its one trained version is the only addition.
        const traineeVersions = expectStatus(await trainee.get<ModelHistory>('/player/model/versions'), 200, 'trainee versions').items;
        expect(traineeVersions.length - before.traineeVersions, 'trainee model versions added by the job').toBeGreaterThanOrEqual(0);
        expect(traineeVersions.length - before.traineeVersions).toBeLessThanOrEqual(1);
        expect(runnerAfter.session.paused).toBe(false);
        expect((await teacherApi.dashboard(session.sessionId)).session.paused).toBe(false);
      });
    },
  );
});

test.describe('A39-2 the inspector opened during a run', () => {
  test.use({ sessionStage: 2, pupilCount: 1 });

  // Red when AttemptReader returns no steps for a RUNNING attempt: the live section never lists a step.
  test(
    'A39-2 steps so far are listed, more arrive, then the result 94 with 13 steps',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ teacher, pupilApis }) => {
      const pupil = at(pupilApis, 0);
      const home = new AdminHomePage(teacher);
      const inspector = new AdminInspectorPage(teacher);

      /** Steps the inspector shows now: the live count while the run goes, the steps of the settled row after it. */
      const stepsShown = async (): Promise<number> => {
        if ((await inspector.liveSteps().count()) > 0) return Number(/\d+/.exec(await inspector.liveSteps().first().innerText())?.[0] ?? 0);
        if ((await inspector.attemptRows().count()) > 0) {
          const row = inspector.attemptRows().first();
          if ((await row.getByRole('cell').nth(1).innerText()).includes('Успіх')) return Number(await row.getByRole('cell').nth(2).innerText());
        }
        return 0;
      };

      await test.step('the panel is open on a pupil with a prepared model', async () => {
        await pupil.prepare(REF_DIRECT);
        await home.open();
        await expect(home.participant(pupil.info.alias)).toBeVisible();
      });

      /** Steps the server holds for the running attempt (the pupil's own snapshot: stepNo is the number of the last recorded step). */
      const serverSteps = async (): Promise<number> => (await pupil.snapshot()).activeAttempt?.stepNo ?? -1;

      await test.step('the run starts, goes on for a few steps and the teacher pauses it in the middle', async () => {
        expectStatus(await pupil.startAttempt(), 201, 'pupil starts the attempt');
        await expect.poll(serverSteps, { intervals: [...POLL.intervals], timeout: WAIT.live, message: 'the run has stepped' }).toBeGreaterThanOrEqual(3);
        await home.pause().click();
        await expect(home.pauseNotice()).toBeVisible();
        expect(await serverSteps(), 'the run was in the middle when it was paused').toBeLessThan(REF_DIRECT.expected.ticks);
      });

      const pausedAt = await serverSteps();

      await test.step('the inspector opened on the paused run lists exactly the steps the server holds', async () => {
        // No event can arrive while the run is paused: the steps listed come only from the stored steps loaded when the section opens.
        await home.inspectorLink(pupil.info.alias).click();
        await expect(inspector.live(), 'the live section of a running attempt').toBeVisible({ timeout: WAIT.live });
        await expect
          .poll(async () => (await stepsShown()) === (await serverSteps()) && (await stepsShown()) >= 3, {
            intervals: [...POLL.intervals],
            timeout: WAIT.live,
            message: 'the inspector shows the stored steps of the run in progress',
          })
          .toBe(true);
      });

      await test.step('the run goes on: more steps arrive and the count stays the server count', async () => {
        await inspector.back().click();
        await expect(home.resume()).toBeEnabled();
        await home.resume().click();
        await home.inspectorLink(pupil.info.alias).click();
        await expect(inspector.live()).toBeVisible({ timeout: WAIT.live });
      });

      await test.step('more steps arrive, then the settled row holds the result', async () => {
        await expect.poll(stepsShown, { intervals: [...POLL.intervals], timeout: WAIT.level2Run, message: 'more steps arrive' }).toBeGreaterThan(pausedAt);
        const row = inspector.attemptRows().first();
        await expect(row.getByRole('cell').nth(1)).toContainText('Успіх', { timeout: WAIT.level2Run });
        await expect(row.getByRole('cell').nth(2)).toHaveText(String(REF_DIRECT.expected.ticks));
        await expect(row.getByRole('cell').nth(4)).toHaveText(shown(REF_DIRECT.expected.combinedScore));
        await expect(inspector.live()).toBeHidden();
      });
    },
  );
});

test.describe('A39-3 the inspector compares across an architecture change', () => {
  test.use({ sessionStage: 1, pupilCount: 1 });

  // Red when useInspectorDiff reads only changedCount: the text «Ваги не змінилися» or no text appears instead of the not-comparable note.
  test(
    'A39-3 the earlier version of another architecture gives the not-comparable note',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ teacher, pupilApis, session, teacherApi }) => {
      const pupil = at(pupilApis, 0);
      const inspector = new AdminInspectorPage(teacher);
      const base = `/admin/sessions/${session.sessionId}/participants/${pupil.info.participantId}/model`;

      const earlier = await test.step('the pupil changes to a hidden layer (REST)', async () => {
        const snapshot = await pupil.snapshot();
        const level = snapshot.world.levels.find((item) => item.stageNo === 1);
        const target = level?.allowedArchitectures.find((item) => item.hiddenLayerSizes.length > 0);
        if (target === undefined) throw new Error('level 1 allows no hidden layer');
        expectStatus(await pupil.command('PUT', '/player/model/architecture', { hiddenLayerSizes: target.hiddenLayerSizes }), 200, 'architecture change');
        const history = expectStatus(await teacherApi.get<ModelHistory>(`${base}/versions`), 200, 'inspector versions');
        expect(history.items).toHaveLength(2);
        const old = history.items.find((item) => !item.current);
        if (old === undefined) throw new Error('no earlier version');
        const diff = expectStatus(await teacherApi.get<ModelDiffResponse>(`${base}/diff?from=${old.id}`), 200, 'inspector diff');
        expect(diff.comparable, 'the contract answers comparable: false across architectures').toBe(false);
        return old;
      });

      await test.step('the inspector shows the note when the earlier version is compared', async () => {
        await inspector.open(pupil.info.participantId);
        await expect(inspector.model()).toBeVisible();
        await expect(inspector.versions()).toHaveCount(2);
        await inspector.compare(new RegExp(`Версія ${String(earlier.revision)}(?!\\d)`)).click();
        await expect(inspector.note('Архітектури різні — ваги порівняти не можна')).toBeVisible();
        await expect(teacher.getByText('Ваги не змінилися')).toHaveCount(0);
      });
    },
  );
});

test.describe('A40-1 unlock and finish from the teacher panel', () => {
  test.use({ sessionStage: 1, pupilCount: 2 });

  // Red when useAttemptPanel keeps a finished live attempt of another stage: the stage-1 step line and result card stay on the Trainer level.
  test(
    'A40-1 "Відкрити рівень 2" switches both phones without a reload, "Завершити заняття" ends the lesson everywhere',
    { tag: ['@stack', '@acceptance', '@p40'] },
    async ({ teacher, pupils, pupilApis, projector, session }) => {
      const runningPupil = at(pupilApis, 1);
      const [settledPlay, runningPlay] = pupils.map((page) => new PlayPage(page));
      if (settledPlay === undefined || runningPlay === undefined) throw new Error('two pupil pages expected');
      const home = new AdminHomePage(teacher);
      const screen = new ScreenPage(projector);

      await test.step('the pages are open; pupil 1 runs level 1 and the page sees the run settle live', async () => {
        // The pages open first and the run starts after, so pupil 1's page holds a finished LIVE attempt of stage 1 when the unlock
        // comes (a card read from the history would not prove that the attempt panel drops the live attempt of another stage).
        await Promise.all([settledPlay.open(), runningPlay.open(), home.open()]);
        await expect(settledPlay.level('Архітектор')).toBeVisible();
        // The run is started by pressing Start on the page: only then does the page hold the attempt as its live attempt, kept
        // through every snapshot reload (playerReducer attemptFrom), which is what useAttemptPanel must drop after the unlock.
        await expect(settledPlay.startAttempt()).toBeEnabled();
        await settledPlay.startAttempt().click();
        await expect(settledPlay.step(), 'the page holds the running attempt').toBeVisible({ timeout: WAIT.live });
        await expect(settledPlay.resultCard(), 'the page holds the finished attempt').toBeVisible({ timeout: WAIT.level1Run });
        await expect(settledPlay.step(), 'the step line of the finished stage-1 run').toBeVisible();
        await expect(settledPlay.step()).toContainText(/^Крок [1-9]\d*/);
        await expect(home.unlock()).toBeEnabled();
      });

      const running = await test.step('the teacher asks to unlock; pupil 2 starts a run while the dialog is open', async () => {
        await home.unlock().click();
        const dialog = home.confirmDialog('Відкрити рівень 2?');
        await expect(dialog).toBeVisible();
        await expect(dialog).toContainText('Перший рівень закриється');
        return expectStatus(await runningPupil.startAttempt(), 201, 'pupil 2 starts');
      });

      const unlockedAt = await test.step('"Так": both phones show the Trainer level without a reload', async () => {
        const answer = teacher.waitForResponse(
          (response) => response.request().method() === 'POST' && response.url().endsWith(`/api/v1/admin/sessions/${session.sessionId}/unlock`),
        );
        const { ms } = await measure('unlock reaches the phones', async () => {
          await home.confirmYes().click();
          await expect(settledPlay.level('Тренер')).toBeVisible({ timeout: 5000 });
          await expect(runningPlay.level('Тренер')).toBeVisible({ timeout: 5000 });
        });
        expect(ms, 'budget of the unlock').toBeLessThanOrEqual(5000);
        const unlocked = await answer;
        expect(unlocked.status(), 'the unlock answer').toBe(200);
        const body: unknown = await unlocked.json();
        const serverTime = typeof body === 'object' && body !== null && 'serverTime' in body ? body.serverTime : undefined;
        if (typeof serverTime !== 'string') throw new Error('the unlock answer has no serverTime');
        return Date.parse(serverTime);
      });

      await test.step('pupil 1: the stage-1 result card is gone and a clean Trainer level starts', async () => {
        // The Map tab holds the attempt panel: look there, where the pupil would see the old run.
        await settledPlay.openTab('Карта');
        await expect(settledPlay.map()).toBeVisible();
        await expect(settledPlay.attemptPanel()).toBeVisible();
        await expect(settledPlay.resultCard()).toBeHidden();
        await expect(settledPlay.step()).toBeHidden();
        await expect(settledPlay.attempts()).toHaveText('0 з 3');
        await expect(settledPlay.startAttempt()).toContainText('Запустити залік (залишилося 3)');
        await expect(settledPlay.startAttempt()).toBeEnabled();
      });

      await test.step('pupil 2: the running attempt was stopped by the stage change (or had ended by itself before it)', async () => {
        // «Запуск зупинено.» is not asserted: the attempt panel hides an attempt of another stage on purpose (13 R1-02),
        // so after the switch the stopped run is told only by the history and the contract. An untrained level-1 run can end by
        // itself from its first tick (LOOP, robotics-world-v1 section 7): accepted when it finished before the unlock, as in L3.
        const stopped = await runningPupil.waitAttempt(running.attempt.id, WAIT.level1Run);
        if (stopped.status === 'ABORTED') expect(stopped.endReason).toBe('STAGE_CLOSED');
        else expect(Date.parse(stopped.finishedAt ?? '9999-01-01T00:00:00Z'), 'pupil 2 ended by itself after the unlock').toBeLessThanOrEqual(unlockedAt);
        await expect(runningPlay.running()).toBeHidden();
        await expect(runningPlay.attempts()).toHaveText('0 з 3');
        await expect(runningPlay.startAttempt()).toBeEnabled();
      });

      await test.step('"Завершити заняття" and "Так": pupils, projector and panel show the end', async () => {
        await home.finish().click();
        await expect(home.confirmDialog('Завершити заняття?')).toContainText('спроби, що тривають, перервуться');
        const { ms } = await measure('finish reaches everyone', async () => {
          await home.confirmYes().click();
          // the panel first: a refused command (conflict, 401) names itself in the result line
          await expect(home.status('Заняття завершено'), 'the finish command was applied').toBeVisible({ timeout: 5000 });
          await expect(settledPlay.finalHeading()).toBeVisible({ timeout: 5000 });
          await expect(runningPlay.finalHeading()).toBeVisible({ timeout: 5000 });
          await expect(screen.overallTable()).toContainText('Підсумок', { timeout: 5000 });
        });
        expect(ms, 'budget of the finish').toBeLessThanOrEqual(5000);
        await expect(screen.finalPending()).toBeHidden();
        await expect(home.status('Заняття завершено')).toBeVisible();
        await expect(home.finish()).toHaveCount(0);
      });

      await test.step('pupil 2 finds the stopped run in the history', async () => {
        const history = new HistoryPage(at(pupils, 1));
        await history.open();
        await expect(history.list()).toContainText('зупинена');
      });
    },
  );
});

test.describe('A40-2 the lesson timer survives navigation', () => {
  test.use({ sessionStage: 1, pupilCount: 1 });

  // Red when useLessonTimer starts from 0 on mount: «Минуло» after the round trip is lower than the first reading plus the time spent.
  test(
    'A40-2 «Минуло» keeps counting across the inspector, the leaderboard page and back',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ teacher, pupilApis }) => {
      const pupil = at(pupilApis, 0);
      const home = new AdminHomePage(teacher);
      const inspector = new AdminInspectorPage(teacher);
      const board = new AdminBoardPage(teacher);

      const first = await test.step('read the timer on the home page', async () => {
        await home.open();
        await expect(home.participant(pupil.info.alias)).toBeVisible();
        await expect.poll(() => elapsedSeconds(home), { intervals: [...POLL.intervals], timeout: 15_000 }).toBeGreaterThanOrEqual(3);
        return { seconds: await elapsedSeconds(home), at: Date.now() };
      });

      await test.step('inspector, leaderboard page, home again', async () => {
        await home.inspectorLink(pupil.info.alias).click();
        await expect(inspector.model()).toBeVisible();
        await home.leaderboardLink().click();
        await expect(board.heading()).toBeVisible();
        await expect(board.overall()).toBeVisible();
        await home.sessionLink().click();
        await expect(home.timer()).toBeVisible();
      });

      await test.step('the timer did not restart', async () => {
        const spent = Math.floor((Date.now() - first.at) / 1000);
        const now = await elapsedSeconds(home);
        expect(now, 'not 0:00').toBeGreaterThan(0);
        // one second of slack: the clock shows whole seconds and ticks once a second
        expect(now, `first reading ${String(first.seconds)} s plus ${String(spent)} s spent`).toBeGreaterThanOrEqual(first.seconds + spent - 1);
      });
    },
  );
});

test.describe('A40-3 a teacher command whose answer is lost', () => {
  test.use({ sessionStage: 1, pupilCount: 1 });

  // Red when useSessionControl keeps the old commandId after a success: the second pause is refused (COMMAND_ID_REUSED).
  test(
    'A40-3 "Пауза для всіх" retries with the same id after a lost answer, a second pause gets a new id',
    { tag: ['@stack', '@acceptance', '@p42'] },
    async ({ teacher, session, teacherApi }) => {
      const home = new AdminHomePage(teacher);
      const version = async (): Promise<number> => (await teacherApi.dashboard(session.sessionId)).session.version;
      const start = { version: 0 };

      await test.step('the panel is open', async () => {
        await home.open();
        await expect(home.pause()).toBeEnabled();
        start.version = await version();
      });

      await test.step('the answer of the first pause is lost; the panel retries and ends paused', async () => {
        const lost = await loseNextAnswer(teacher, '**/api/v1/admin/sessions/*/pause');
        await home.pause().click();
        await expect(home.status(/Пауза/)).toBeVisible({ timeout: 10_000 });
        expect(lost.lost(), 'the first answer was dropped').toBe(true);
        const dashboard = await teacherApi.dashboard(session.sessionId);
        expect(dashboard.session.paused).toBe(true);
        expect(dashboard.session.version, 'the retry did not apply the pause twice').toBe(start.version + 1);
        await expect(home.commandResult()).toHaveText('');
      });

      await test.step('resume, then a second pause is accepted with a new id', async () => {
        await expect(home.resume()).toBeEnabled();
        await home.resume().click();
        await expect(home.pause()).toBeEnabled();
        await home.pause().click();
        await expect(home.status(/Пауза/)).toBeVisible();
        await expect(home.commandResult()).toHaveText('');
        const dashboard = await teacherApi.dashboard(session.sessionId);
        expect(dashboard.session.paused).toBe(true);
        expect(dashboard.session.version).toBe(start.version + 3);
      });
    },
  );
});

test.describe('A40-4 a 401 in the middle of a lesson and a failed logout', () => {
  test.use({ sessionStage: 1, pupilCount: 1 });

  // Red when the panel stays after its tokens are revoked: neither the page's own 401 (GET /admin/me) nor a pressed command's
  // 401 brings the login page. The command path alone is held by the component tests of feature 14.
  test(
    'A40-4 revoked tokens bring the login page, the same session is back after sign-in, a logout lost before the server shows an error, a lost logout answer ends on the login page',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ teacher, session, teacherApi }) => {
      const home = new AdminHomePage(teacher);
      const login = new AdminLoginPage(teacher);
      const credentials = teacherCredentials();
      const lines = { status: '' };

      await test.step('the panel is open on the live session', async () => {
        await home.open();
        await expect(home.pause()).toBeEnabled();
        lines.status = await home.status(/Триває/).innerText();
      });

      await test.step('the tokens are revoked from the API; the page or the next press brings the login page', async () => {
        expect((await teacherApi.logout()).status).toBe(204);
        // The revoked tokens also close the panel's socket, which disables the controls («Немає з’єднання»), and the page's
        // GET /admin/me of the reconnect usually signs out by itself: press only while the button is there (isVisible does not
        // wait), with a bounded click, so a login page that came first does not leave the check waiting for a gone button.
        await expect(async () => {
          if (await home.pause().isVisible()) await home.pause().click({ timeout: 1000 }).catch(() => undefined);
          await expect(login.heading()).toBeVisible({ timeout: 1000 });
        }).toPass({ timeout: 20_000, intervals: [500, 1000] });
      });

      await test.step('signing in shows the same live session and stage', async () => {
        await login.signIn(credentials.username, credentials.password);
        await expect(home.code()).toHaveText(session.joinCode);
        await expect(home.status(/Триває/)).toHaveText(lines.status);
        await teacherApi.ensureLoggedIn();
      });

      // Press 1: the request never reaches the server, so the tokens live, the socket stays and the error text is steady.
      await test.step('a logout whose request is lost shows an error and keeps the panel', async () => {
        await expect(home.logout()).toBeVisible();
        const lost = await loseNextRequest(teacher, '**/api/v1/admin/logout');
        await home.logout().click();
        await expect(teacher.getByText('Немає зв’язку із сервером. Повторіть.')).toBeVisible();
        expect(lost.lost()).toBe(true);
        await expect(home.logout()).toBeVisible();
        await expect(home.code()).toHaveText(session.joinCode);
        await expect(login.heading()).toBeHidden();
      });

      // Press 2: the answer is lost, the server did revoke the tokens: CF-5 (useAdminFrame) checks GET /admin/me when the socket
      // reconnects and the 401 takes the page to the login page by itself; no assertion on the error text, it may flash by.
      await test.step('the second press loses only the answer', async () => {
        await loseNextAnswer(teacher, '**/api/v1/admin/logout');
        await home.logout().click();
      });

      await test.step('the teacher ends on the login page, by the page itself or by the second press', async () => {
        await expect(async () => {
          if (await home.logout().isVisible()) await home.logout().click({ timeout: 1000 }).catch(() => undefined);
          await expect(login.heading()).toBeVisible({ timeout: 1000 });
        }).toPass({ timeout: 20_000, intervals: [500, 1000] });
      });
    },
  );
});
