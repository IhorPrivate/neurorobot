import { devices, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';

import { ensureNoLiveSession, expectStatus, newCommandId, send, teacherCredentials } from '../../fixtures/api';
import { REF_DIRECT, type ReferenceModel } from '../../fixtures/models';
import { expect, test } from '../../fixtures/roles';
import type { AdminDashboard, AdminSessionList, PlayerSnapshot } from '../../fixtures/types';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { AdminLoginPage } from '../../pages/AdminLoginPage';
import { JoinPage } from '../../pages/JoinPage';
import { PlayPage } from '../../pages/PlayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { WAIT } from '../../support/poll';
import { measure } from '../../support/timing';

/*
 * A47-1: a whole lesson through the UI. Only one thing is set up through REST: pupil 2's level-2 model (REF_DIRECT),
 * so that the final podium has a winner (no podium card for a pupil without a successful stage, follow-up FF-5);
 * the weight editor itself is covered by A34-1. Cleanup cancels a session a failed run left.
 */

const RESULT = /Робот дійшов до фінішу!|Нейромережа спробувала інший маршрут/;

/** Path, query and fragment of an absolute link (the stack's public host is not always the test's `baseURL`). */
function pathOf(href: string | null): string {
  if (href === null) throw new Error('the link has no href');
  const url = new URL(href);
  return `${url.pathname}${url.search}${url.hash}`;
}

/** Sets every weight and bias of an architecture-`[]` reference model with the cookies of a browser context's request. */
async function setReferenceModel(request: APIRequestContext, model: ReferenceModel): Promise<void> {
  const snapshot = expectStatus(await send<PlayerSnapshot>(request, 'GET', '/player/me/snapshot'), 200, 'snapshot');
  const keys = snapshot.currentModel.architecture.observationKeys;
  const changes: Record<string, unknown>[] = [];
  model.weights.forEach((row, to) => {
    keys.forEach((key, from) => {
      changes.push({ layer: 0, to, from, value: row[model.observationKeys.findIndex((own) => own === key)] ?? 0 });
    });
  });
  const biasChanges = model.biases.map((value, index) => ({ layer: 0, index, value }));
  const body = { commandId: newCommandId(), expectedStateVersion: snapshot.version, changes, biasChanges };
  expectStatus(await send(request, 'PATCH', '/player/model/weights', { body }), 200, 'set the reference model');
}

test.describe('A47-1 a whole lesson', () => {
  test('A47-1 login, create, join, play both levels, finish: pupils, projector and teacher show the end', { tag: ['@stack', '@acceptance', '@p47'] }, async ({
    browser,
    teacherApi,
  }) => {
    test.setTimeout(240_000);
    await teacherApi.ensureLoggedIn();
    await ensureNoLiveSession(teacherApi.api);

    const contexts: BrowserContext[] = [];
    const open = async (device: (typeof devices)[string]): Promise<{ context: BrowserContext; page: Page }> => {
      const context = await browser.newContext(device);
      contexts.push(context);
      return { context, page: await context.newPage() };
    };

    try {
      // the wall time is recorded as the annotation of measure (row A47-1); the case's own 240 s limit is its only bound
      await measure('lesson', async () => {
        const teacherSide = await open(devices['Desktop Chrome']);
        const projectorSide = await open(devices['Desktop Chrome']);
        const pupilSides = await Promise.all([open(devices['Pixel 7']), open(devices['Pixel 7']), open(devices['Pixel 7'])]);
        const names = [
          { alias: 'Лис', robotName: 'Робот Лиса' },
          { alias: 'Бобр', robotName: 'Робот Бобра' },
          { alias: 'Єнот', robotName: 'Робот Єнота' },
        ];
        const home = new AdminHomePage(teacherSide.page);
        const screen = new ScreenPage(projectorSide.page);
        const plays = pupilSides.map((side) => new PlayPage(side.page));
        const play = (index: number): PlayPage => {
          const found = plays[index];
          if (found === undefined) throw new Error('no pupil');
          return found;
        };

        const links = await test.step('the teacher logs in, creates the session and reads the two links', async () => {
          const login = new AdminLoginPage(teacherSide.page);
          await login.open('/admin');
          await expect(login.heading()).toBeVisible();
          const credentials = teacherCredentials();
          await login.signIn(credentials.username, credentials.password);
          await expect(home.create()).toBeVisible();
          await home.create().click();
          await expect(home.status('Збір класу')).toBeVisible({ timeout: WAIT.live * 5 });
          return { student: pathOf(await home.studentLink().getAttribute('href')), screen: pathOf(await home.screenLink().getAttribute('href')) };
        });

        await test.step('the projector opens the link of the panel', async () => {
          await projectorSide.page.goto(links.screen);
          await expect(screen.headCount(0)).toBeVisible({ timeout: WAIT.live * 3 });
        });

        await test.step('three pupils open the student link, join and press "Я готовий"', async () => {
          await Promise.all(
            pupilSides.map(async (side, index) => {
              const name = names[index];
              if (name === undefined) throw new Error('no name');
              const join = new JoinPage(side.page);
              await join.open(links.student);
              await join.join(name.alias, name.robotName);
              await expect(join.recoveryHeading()).toBeVisible();
              await join.startButton().click();
              await expect(play(index).robotLine(name.robotName)).toBeVisible();
              await play(index).readyButton().click();
              await expect(play(index).readyButton()).toHaveText('Я ще не готовий');
            }),
          );
          for (const { alias } of names) await expect(home.participant(alias)).toContainText('Готовий', { timeout: WAIT.live * 3 });
          await expect(screen.headCount(3)).toBeVisible({ timeout: WAIT.live * 3 });
        });

        await test.step('the teacher presses "Почати"; each pupil trains the demo pack and runs once', async () => {
          await home.start().click();
          await expect(home.status(/Триває/)).toBeVisible();
          await Promise.all(
            pupilSides.map(async (_side, index) => {
              const own = play(index);
              await expect(own.level('Архітектор')).toBeVisible();
              await own.openTab('Мозок');
              await own.startTraining().click();
              await expect(own.trainingStatus('Навчання завершено')).toBeVisible({ timeout: WAIT.job });
              await own.openTab('Карта');
              await own.startAttempt().click();
              await expect(own.resultCard()).toContainText(RESULT, { timeout: WAIT.level1Run });
              await expect(own.attempts()).toHaveText('1 з 3');
            }),
          );
        });

        await test.step('the teacher opens level 2 and confirms', async () => {
          await home.unlock().click();
          await expect(home.confirmDialog('Відкрити рівень 2?')).toBeVisible();
          await home.confirmYes().click();
          for (const index of [0, 1, 2]) await expect(play(index).level('Тренер')).toBeVisible({ timeout: WAIT.live * 3 });
        });

        await test.step('pupil 1 buys the hazard sensor and trains "Коротке навчання"; pupils 2 and 3 run once', async () => {
          await setReferenceModel(pupilSides[1].context.request, REF_DIRECT);
          await Promise.all([
            (async () => {
              const own = play(0);
              await own.openTab('Мозок');
              await own.buy(/Датчик небезпеки/).click();
              await expect(own.bought(/Датчик небезпеки/)).toBeVisible();
              await own.pack(/Коротке навчання/).check();
              await own.startTraining().click();
              await expect(own.walletRows().filter({ hasText: 'Купівля навчання' })).toHaveCount(1, { timeout: WAIT.job });
              await expect(own.trainingStatus('Навчання завершено')).toBeVisible({ timeout: WAIT.job });
            })(),
            ...[1, 2].map(async (index) => {
              const own = play(index);
              await own.openTab('Карта');
              await own.startAttempt().click();
              await expect(own.attempts()).toHaveText('1 з 3');
              await expect(own.resultCard()).toContainText(RESULT, { timeout: WAIT.level2Run });
            }),
          ]);
        });

        await test.step('the lesson timer is under 30:00 and the server has time left', async () => {
          const shown = /Минуло\s+(\d+):(\d+)/.exec((await home.elapsed().textContent()) ?? '');
          expect(shown, 'the timer shows "Минуло mm:ss"').not.toBeNull();
          expect(Number(shown?.[1])).toBeLessThan(30);
          const request = teacherSide.context.request;
          const sessions = expectStatus(await send<AdminSessionList>(request, 'GET', '/admin/sessions'), 200, 'sessions');
          const live = sessions.items[0]?.session;
          if (live === undefined) throw new Error('no session');
          const dashboard = expectStatus(await send<AdminDashboard>(request, 'GET', `/admin/sessions/${live.id}/dashboard`), 200, 'dashboard');
          expect(dashboard.timer.remainingMs).toBeGreaterThan(0);
        });

        await test.step('the teacher finishes the lesson: pupils, projector and teacher show the end', async () => {
          await home.finish().click();
          await expect(home.confirmDialog('Завершити заняття?')).toBeVisible();
          await home.confirmYes().click();
          for (const index of [0, 1, 2]) await expect(play(index).finalHeading()).toBeVisible({ timeout: WAIT.live * 5 });
          await expect(screen.winners()).toBeVisible({ timeout: WAIT.live * 5 });
          await expect(home.status('Заняття завершено')).toBeVisible();
          await expect(teacherSide.page.getByRole('link', { name: 'Підсумки заняття' })).toBeVisible();
        });
      });
    } finally {
      await Promise.all(contexts.map(async (context) => context.close()));
      await teacherApi.ensureLoggedIn();
      await ensureNoLiveSession(teacherApi.api);
    }
  });
});
