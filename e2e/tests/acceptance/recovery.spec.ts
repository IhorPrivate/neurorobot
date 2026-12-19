import { devices, type WebSocketRoute } from '@playwright/test';

import { expectStatus } from '../../fixtures/api';
import { REF_DIRECT, type ReferenceModel } from '../../fixtures/models';
import { expect, test } from '../../fixtures/roles';
import type { AttemptList } from '../../fixtures/types';
import { PlayPage } from '../../pages/PlayPage';
import { RecoverPage } from '../../pages/RecoverPage';
import { expectStable, WAIT } from '../../support/poll';

/*
 * Stream tests-entry, file 2: recovery, reload and a lost connection (spec 25.1 point 41).
 * Scores on the pupil's page have one decimal and a comma (`formatScore`): 94 is "94,0".
 */

const WRONG_RECOVERY = 'Код відновлення не підійшов. Перевір код заняття й код відновлення.';
const OFFLINE_BANNER = 'Немає інтернету. Усе збережено — продовжимо, коли зв’язок повернеться.';

/** REF_DIRECT with the hazard sensor bought and its weights left at 0: the same run (94), a sensor in the model. */
const DIRECT_WITH_SENSOR: ReferenceModel = {
  ...REF_DIRECT,
  name: 'REF_DIRECT+hazard_ahead',
  observationKeys: [...REF_DIRECT.observationKeys, 'hazard_ahead'],
  weights: REF_DIRECT.weights.map((row) => [...row, 0]),
};

function near(actual: number | null, expected: number): boolean {
  return actual !== null && Math.abs(actual - expected) <= 0.001 + 1e-9;
}

test.describe('A41-1 recovery on another device', () => {
  test.use({ pupilCount: 1, sessionStage: 2, pupilNames: { list: [{ alias: 'Оля', robotName: 'Робот Оли' }] } });

  test(
    'A41-1 the recovery code returns the same pupil on a new device and revokes the old cookie',
    { tag: ['@stack', '@acceptance', '@p41'] },
    async ({ browser, session, pupils, pupilApis, pupilInfos }) => {
      const [oldPage] = pupils;
      const [pupil] = pupilApis;
      const [info] = pupilInfos;
      if (oldPage === undefined || pupil === undefined || info === undefined) throw new Error('no pupil');

      await test.step('one settled attempt (REF_DIRECT) through REST', async () => {
        await pupil.prepare(REF_DIRECT);
        const attempt = await pupil.runAttempt();
        expect(near(attempt.combinedScore, 94)).toBe(true);
      });
      const expected = await pupil.snapshot();

      await test.step('the old phone shows the game', async () => {
        await new PlayPage(oldPage).open();
        await expect(new PlayPage(oldPage).alias('Оля')).toBeVisible();
      });

      const context = await browser.newContext({ ...devices['Pixel 7'] });
      try {
        const page = await context.newPage();
        const play = new PlayPage(page);

        await test.step('a new phone recovers with the session code and the recovery code', async () => {
          const recover = new RecoverPage(page);
          await recover.open();
          await recover.recover(session.joinCode, info.recoveryCode);
          await expect(page).toHaveURL(/\/player\/play$/);
        });

        await test.step('same alias, balance, attempts and best', async () => {
          await expect(play.alias('Оля')).toBeVisible();
          await expect(play.balance()).toHaveText(String(expected.walletBalance));
          await expect(play.attempts()).toHaveText('1 з 3');
          await expect(play.score('Бали')).toContainText('94,0');
          await play.openTab('Історія');
          await expect(page.getByRole('listitem').filter({ hasText: 'Найкраща' }).filter({ hasText: '94,0' })).toBeVisible();
        });
      } finally {
        await context.close();
      }

      await test.step('the old cookie is revoked: its next load lands on the join page', async () => {
        await oldPage.reload();
        await expect(oldPage).toHaveURL(/\/player\/join$/);
      });
    },
  );
});

test.describe('A41-2 wrong recovery code on a device with a live cookie', () => {
  test.use({ pupilCount: 1, sessionStage: 1 });

  test(
    'A41-2 the error is shown and the game of the cookie is not opened',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ session, pupils }) => {
      const [page] = pupils;
      if (page === undefined) throw new Error('no pupil');
      const recover = new RecoverPage(page);

      await test.step('the pupil types the session code and a wrong recovery code', async () => {
        await recover.open();
        await recover.recover(session.joinCode, 'ZZZZ-ZZZZ');
      });

      await test.step('the refusal text shows and the page stays on the recovery form', async () => {
        await expect(recover.error()).toHaveText(WRONG_RECOVERY);
        await expect(page).toHaveURL(/\/player\/recover$/);
        await expect(recover.heading()).toBeVisible();
      });
    },
  );
});

test.describe('A41-3 reload keeps everything', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test(
    'A41-3 reload keeps balance, attempts, model and best',
    { tag: ['@stack', '@acceptance', '@p41'] },
    async ({ pupils, pupilApis }) => {
      const [page] = pupils;
      const [pupil] = pupilApis;
      if (page === undefined || pupil === undefined) throw new Error('no pupil');

      await test.step('stage 2, sensor bought, model patched, one attempt settled (REST)', async () => {
        await pupil.prepare(DIRECT_WITH_SENSOR);
        const attempt = await pupil.runAttempt();
        expect(near(attempt.combinedScore, 94)).toBe(true);
      });
      const expected = await pupil.snapshot();
      expect(expected.attemptsUsed).toBe(1);
      const play = new PlayPage(page);

      const expectShown = async (): Promise<void> => {
        await expect(page).toHaveURL(/\/player\/play$/);
        await expect(play.balance()).toHaveText(String(expected.walletBalance));
        await expect(play.attempts()).toHaveText('1 з 3');
        await expect(play.score('Бали')).toContainText('94,0');
        await play.openTab('Мозок');
        await expect(play.version(new RegExp(`Версія ${String(expected.currentModel.revision)} · Поточна`))).toBeVisible();
        await play.openTab('Історія');
        await expect(page.getByRole('listitem').filter({ hasText: 'Найкраща' }).filter({ hasText: '94,0' })).toBeVisible();
        await play.openTab('Карта');
      };

      await test.step('the page shows the four values', async () => {
        await play.open();
        await expectShown();
      });

      await test.step('after a reload the same four values, no join page', async () => {
        await page.reload();
        await expectShown();
      });
    },
  );
});

test.describe('A41-4 a Wi-Fi drop during a run', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test(
    'A41-4 offline during a run, the run settles and the teacher pauses; back online the page catches up',
    { tag: ['@stack', '@acceptance', '@p41'] },
    async ({ session, teacherApi, pupils, pupilApis }) => {
      const [page] = pupils;
      const [pupil] = pupilApis;
      if (page === undefined || pupil === undefined) throw new Error('no pupil');
      const play = new PlayPage(page);
      await pupil.prepare(REF_DIRECT);

      // setOffline alone leaves the open STOMP socket alive (events would still arrive), so the socket is routed:
      // while `down` the live socket is closed and every new one is closed at once.
      const socket: { down: boolean; open: { page: WebSocketRoute; server: WebSocketRoute }[] } = { down: false, open: [] };
      await page.routeWebSocket(/\/ws(\?|$)/, (route) => {
        if (socket.down) {
          void route.close();
          return;
        }
        const server = route.connectToServer();
        socket.open.push({ page: route, server });
      });

      await test.step('the pupil starts the run in the UI', async () => {
        await play.open();
        await expect(play.startAttempt()).toBeEnabled();
        await play.startAttempt().click();
        await expect(play.running()).toBeVisible();
      });

      await test.step('the phone loses the network', async () => {
        socket.down = true;
        await page.context().setOffline(true);
        for (const { page: route, server } of socket.open.splice(0)) {
          await server.close();
          await route.close();
        }
        await expect(page.getByRole('status').filter({ hasText: OFFLINE_BANNER })).toBeVisible();
        await expect(play.startAttempt()).toBeDisabled();
        // the lock reason of the controls that are not busy with the run
        await play.openTab('Мозок');
        await expect(play.offlineLock()).toBeVisible();
        await play.openTab('Карта');
      });

      let attemptId = '';
      await test.step('meanwhile the run settles on the server and the teacher pauses', async () => {
        const list = expectStatus(await pupil.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
        const started = list.items[0];
        if (started === undefined) throw new Error('the started attempt is not listed');
        attemptId = started.id;
        const settled = await pupil.waitAttempt(attemptId, WAIT.level2Run);
        expect(settled.status).toBe('SUCCESS');
        expect(near(settled.combinedScore, 94)).toBe(true);
        const paused = await teacherApi.command(session.sessionId, 'pause', { message: 'Перерва, дивимось на екран' });
        expectStatus(paused, 200, 'pause');
      });

      await test.step('while the socket is down the page knows nothing of the pause or the result', async () => {
        // an event would arrive within milliseconds; the window is generous for a CI runner
        const seen = await expectStable(async () => [await play.pauseOverlay().count(), await play.score('Бали').count()], 3_000);
        expect(seen).toEqual([0, 0]);
        await expect(play.running()).toBeVisible();
      });

      await test.step('the network returns: pause overlay, result, attempts and balance equal the server, without a reload', async () => {
        const expected = await pupil.snapshot();
        socket.down = false;
        await page.context().setOffline(false);
        // the client reconnects with a back-off of 1 s to 10 s, then fetches the snapshot
        await expect(play.pauseOverlay()).toContainText('Пауза', { timeout: 20_000 });
        await expect(play.pauseOverlay()).toContainText('Перерва, дивимось на екран');
        await expect(play.score('Бали')).toContainText('94,0', { timeout: WAIT.live * 3 });
        await expect(play.attempts()).toHaveText('1 з 3');
        await expect(play.balance()).toHaveText(String(expected.walletBalance));
        await expect(play.running()).toHaveCount(0);
      });
    },
  );
});
