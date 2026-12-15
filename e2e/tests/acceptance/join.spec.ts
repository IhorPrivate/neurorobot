import { devices, type BrowserContext, type Page } from '@playwright/test';

import { send } from '../../fixtures/api';
import { expect, test } from '../../fixtures/roles';
import type { PlayerSnapshot } from '../../fixtures/types';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { AdminLoginPage } from '../../pages/AdminLoginPage';
import { JoinPage } from '../../pages/JoinPage';
import { PlayPage } from '../../pages/PlayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { WAIT } from '../../support/poll';

/*
 * Stream tests-entry, file 1: joining by the student link (spec 25.1 point 31). Texts are those of
 * frontend/src/constants/playerTexts.ts (SHELL_TEXTS.JOIN, SHELL_TEXTS.LOBBY, PROBLEM_TEXTS).
 */

const PUPILS = 20;

interface Joiner {
  context: BrowserContext;
  page: Page;
  alias: string;
  robotName: string;
}

const ALIAS_TAKEN = 'Такой ник уже занят. Придумай другой.';
const SESSION_NOT_FOUND = 'Занятие с таким кодом не найдено. Проверь код.';

test.describe('A31-1 twenty pupils join at once', () => {
  test.use({ pupilCount: 0 });

  test(
    'A31-1 20 pupils join together through the join page and each sees the own robot',
    { tag: ['@stack', '@acceptance', '@p31'] },
    async ({ browser, session, teacher, projector }) => {
      test.setTimeout(240_000);
      const joiners: Joiner[] = [];
      try {
        await test.step('20 phones open the student link; the code field is filled from the link', async () => {
          await Promise.all(
            Array.from({ length: PUPILS }, async (_unused, index) => {
              const number = String(index + 1).padStart(2, '0');
              const context = await browser.newContext({ ...devices['Pixel 7'] });
              const page = await context.newPage();
              const joiner: Joiner = { context, page, alias: `Ученик ${number}`, robotName: `Робот ${number}` };
              joiners.push(joiner);
              const join = new JoinPage(page);
              await join.open(session.joinPath);
              await expect(join.heading()).toBeVisible();
              await expect(join.code()).toHaveValue(session.joinCode);
              await join.alias().fill(joiner.alias);
              await join.robotName().fill(joiner.robotName);
              return joiner;
            }),
          );
          expect(joiners).toHaveLength(PUPILS);
        });

        await test.step('all 20 press "Присоединиться" together', async () => {
          await Promise.all(joiners.map(async ({ page }) => new JoinPage(page).submit().click()));
        });

        await test.step('each sees the recovery notice, then its lobby with the own robot and alias', async () => {
          await Promise.all(
            joiners.map(async ({ page, alias, robotName }) => {
              const join = new JoinPage(page);
              await expect(join.recoveryHeading()).toBeVisible({ timeout: 30_000 });
              await expect(join.recoveryCode()).toBeVisible();
              await join.startButton().click();
              const play = new PlayPage(page);
              await expect(play.lobbyHeading()).toBeVisible();
              await expect(play.robotLine(robotName)).toBeVisible();
              await expect(play.alias(alias)).toBeVisible();
            }),
          );
        });

        await test.step('every context\'s snapshot answers 200 with its own participant', async () => {
          const snapshots = await Promise.all(
            joiners.map(async ({ context, alias, robotName }) => {
              const result = await send<PlayerSnapshot>(context.request, 'GET', '/player/me/snapshot');
              expect(result.status, `snapshot of ${alias}`).toBe(200);
              expect(result.body.participant.alias).toBe(alias);
              expect(result.body.participant.robotName).toBe(robotName);
              return result.body.participantId;
            }),
          );
          expect(new Set(snapshots).size, 'every pupil has its own participantId').toBe(PUPILS);
        });

        await test.step('the teacher\'s table lists 20 rows and the projector counts 20', async () => {
          const home = new AdminHomePage(teacher);
          await home.open();
          await expect(home.participantRows()).toHaveCount(PUPILS, { timeout: WAIT.live * 3 });
          for (const { alias } of joiners) await expect(home.participant(alias)).toBeVisible();
          await expect(new ScreenPage(projector).headCount(PUPILS)).toBeVisible({ timeout: WAIT.live * 3 });
        });
      } finally {
        await Promise.all(joiners.map(async ({ context }) => context.close()));
      }
    },
  );
});

test.describe('A31-2 a second scan of the link with a live cookie', () => {
  test.use({ pupilCount: 1, sessionStage: 1, pupilNames: { list: [{ alias: 'Лена', robotName: 'Робот Лены' }] } });

  test(
    'A31-2 the join page offers to continue as the same pupil; a fresh phone sees only the form',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ browser, session, pupils, pupilApis }) => {
      const [page] = pupils;
      const [pupil] = pupilApis;
      if (page === undefined || pupil === undefined) throw new Error('no pupil');
      const before = await pupil.snapshot();

      await test.step('the pupil scans the link again: "Ты уже в игре" and "Продолжить игру"', async () => {
        const join = new JoinPage(page);
        await join.open(session.joinPath);
        await expect(join.continueLine('Лена')).toBeVisible();
        await expect(join.continueButton()).toBeVisible();
      });

      await test.step('"Продолжить игру" opens the play page of the same participant', async () => {
        const join = new JoinPage(page);
        await join.continueButton().click();
        await expect(page).toHaveURL(/\/player\/play$/);
        const play = new PlayPage(page);
        await expect(play.alias('Лена')).toBeVisible();
        await expect(play.balance()).toHaveText(String(before.walletBalance));
        const after = await pupil.snapshot();
        expect(after.participantId).toBe(before.participantId);
      });

      await test.step('a fresh context shows only the form', async () => {
        const context = await browser.newContext({ ...devices['Pixel 7'] });
        try {
          const fresh = await context.newPage();
          // the snapshot answer (401 without a cookie) is what decides; wait for it before looking for the absence
          const answered = fresh.waitForResponse((response) => response.url().includes('/api/v1/player/me/snapshot'));
          const join = new JoinPage(fresh);
          await join.open(session.joinPath);
          expect((await answered).status()).toBe(401);
          await expect(join.heading()).toBeVisible();
          await expect(join.code()).toHaveValue(session.joinCode);
          await expect(join.submit()).toBeVisible();
          await expect(join.continueButton()).toHaveCount(0);
          await expect(join.continueLine('Лена')).toHaveCount(0);
        } finally {
          await context.close();
        }
      });
    },
  );
});

test.describe('A31-3 join refusals are shown in words', () => {
  test.use({ pupilCount: 1, pupilNames: { list: [{ alias: 'Vasya Pupkin', robotName: 'Robot Vasya' }] } });

  test(
    'A31-3 a nick that differs only by case, an unknown code, and /admin for a pupil',
    { tag: ['@stack', '@acceptance', '@p31'] },
    async ({ browser, session, pupils }) => {
      const [pupilPage] = pupils;
      if (pupilPage === undefined) throw new Error('no pupil');
      const context = await browser.newContext({ ...devices['Pixel 7'] });
      try {
        const page = await context.newPage();
        const join = new JoinPage(page);

        await test.step('the same nick in other letter case is refused with its text', async () => {
          await join.open(session.joinPath);
          await expect(join.code()).toHaveValue(session.joinCode);
          await join.join('vasya pupkin', 'Robot Two');
          await expect(page.getByText(ALIAS_TAKEN)).toBeVisible();
          await expect(join.recoveryHeading()).toHaveCount(0);
          await expect(join.heading()).toBeVisible();
        });

        await test.step('a well-formed unknown code is refused with its text', async () => {
          await join.code().fill('ZZZZZZ');
          await join.alias().fill('Petya Second');
          await join.submit().click();
          await expect(page.getByText(SESSION_NOT_FOUND)).toBeVisible();
          await expect(join.recoveryHeading()).toHaveCount(0);
        });
      } finally {
        await context.close();
      }

      await test.step('a joined pupil opening /admin lands on the teacher login page', async () => {
        await pupilPage.goto('/admin');
        await expect(pupilPage).toHaveURL(/\/admin\/login/);
        await expect(new AdminLoginPage(pupilPage).heading()).toBeVisible();
      });
    },
  );
});
