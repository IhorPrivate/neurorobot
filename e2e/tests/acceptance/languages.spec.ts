import { devices, type APIRequestContext, type Browser, type BrowserContext, type Locator, type Page } from '@playwright/test';

import { expectStatus, newCommandId, send, teacherCredentials } from '../../fixtures/api';
import { REF_DIRECT } from '../../fixtures/models';
import { expect, test } from '../../fixtures/roles';
import type { PlayerSnapshot } from '../../fixtures/types';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { AdminLoginPage } from '../../pages/AdminLoginPage';
import { JoinPage } from '../../pages/JoinPage';
import { PlayPage } from '../../pages/PlayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { LANGUAGE_STORAGE_KEY, withLang } from '../../support/language';
import { WAIT } from '../../support/poll';

/*
 * Rows E01 and E02 of the feature 19 test plan: the language is a choice of one browser, and the projector follows the link of the
 * teacher. Each role has a browser context of its own. The session is arranged through the API; the pupil of E01 joins through the
 * page, and the projector link comes only from the teacher's page (the link shows once, after «New projector link»).
 * Scores in English have one decimal and a point: 94.0.
 */

/** Path, query and fragment of an absolute link (the stack's public host is not always the test's `baseURL`). */
function pathOf(href: string | null): string {
  if (href === null) throw new Error('the link has no href');
  const url = new URL(href);
  return `${url.pathname}${url.search}${url.hash}`;
}

/** Sets every weight and bias of an architecture-`[]` reference model with the cookies of a browser context's request. */
async function setReferenceModel(request: APIRequestContext): Promise<void> {
  const snapshot = expectStatus(await send<PlayerSnapshot>(request, 'GET', '/player/me/snapshot'), 200, 'snapshot');
  const keys = snapshot.currentModel.architecture.observationKeys;
  const changes: Record<string, unknown>[] = [];
  REF_DIRECT.weights.forEach((row, to) => {
    keys.forEach((key, from) => {
      changes.push({ layer: 0, to, from, value: row[REF_DIRECT.observationKeys.findIndex((own) => own === key)] ?? 0 });
    });
  });
  const biasChanges = REF_DIRECT.biases.map((value, index) => ({ layer: 0, index, value }));
  const body = { commandId: newCommandId(), expectedStateVersion: snapshot.version, changes, biasChanges };
  expectStatus(await send(request, 'PATCH', '/player/model/weights', { body }), 200, 'set the reference model');
}

/** A new context and page of a device. */
async function openPage(browser: Browser, contexts: BrowserContext[], device: (typeof devices)[string]): Promise<Page> {
  const context = await browser.newContext(device);
  contexts.push(context);
  return context.newPage();
}

/** The text of `main` without the language switch (its buttons are named in their own language, УКР and ENG). */
async function textOutsideSwitch(main: Locator): Promise<string> {
  return main.evaluate((element) => {
    const copy = element.cloneNode(true) as HTMLElement;
    for (const node of copy.querySelectorAll('[data-testid="language-switch"]')) node.remove();
    return copy.textContent;
  });
}

test.describe('E01 the whole walk-through in English', () => {
  // Red when the pupil's dictionary file is the Ukrainian one (`const D = uk` in playerTexts.ts): the Ukrainian text fails the first English heading.
  test(
    'E01 teacher, pupil and projector in English: join, start, scored run with a decimal point, pause, projector link with lang=en',
    { tag: ['@stack', '@acceptance', '@lang'] },
    async ({ browser, session }) => {
      test.setTimeout(180_000);
      const contexts: BrowserContext[] = [];
      try {
        const teacher = await openPage(browser, contexts, devices['Desktop Chrome']);
        const pupil = await openPage(browser, contexts, devices['Pixel 7']);
        const home = new AdminHomePage(teacher, 'en');
        const join = new JoinPage(pupil, 'en');
        const play = new PlayPage(pupil, 'en');

        await test.step('the teacher logs in at /admin/login?lang=en and reads the page in English', async () => {
          const login = new AdminLoginPage(teacher, 'en');
          await login.open(withLang('/admin/login', 'en'));
          await expect(login.heading()).toBeVisible();
          await expect(teacher.locator('html')).toHaveAttribute('lang', 'en');
          const credentials = teacherCredentials();
          await login.signIn(credentials.username, credentials.password);
          await expect(home.start()).toBeVisible({ timeout: WAIT.live * 5 });
          await expect(teacher.locator('html')).toHaveAttribute('lang', 'en');
        });

        await test.step('the pupil opens the join link with lang=en and joins with «Join»', async () => {
          await join.open(withLang(session.joinPath, 'en'));
          await expect(join.heading()).toBeVisible();
          await expect(pupil.locator('html')).toHaveAttribute('lang', 'en');
          await join.join('Fox', 'Fox robot');
          await expect(join.recoveryHeading()).toBeVisible();
          await join.startButton().click();
          await expect(home.participant('Fox')).toBeVisible({ timeout: WAIT.live * 3 });
        });

        await test.step('the teacher presses «Start»: the pupil is on the Architect level', async () => {
          await expect(home.start()).toBeEnabled();
          await home.start().click();
          await expect(play.level('Архітектор')).toBeVisible({ timeout: WAIT.live * 3 });
          await expect(pupil.locator('html')).toHaveAttribute('lang', 'en');
        });

        await test.step('«Start scored run»: the score has one decimal and a point, no comma between digits on the page', async () => {
          await setReferenceModel(pupil.context().request);
          await pupil.reload();
          await play.startAttempt().click();
          await expect(play.resultCard()).toBeVisible({ timeout: WAIT.level1Run });
          await expect(play.resultCard().getByText(/^\d+\.\d$/).last()).toBeVisible();
          await expect(pupil.locator('body')).not.toContainText(/\d,\d/);
        });

        await test.step('the pupil\'s main has no Cyrillic letter outside the language switch', async () => {
          expect(await textOutsideSwitch(pupil.getByRole('main'))).not.toMatch(/[Ѐ-ӿ]/);
        });

        await test.step('«Pause for everyone»: the pupil shows «Paused»', async () => {
          await home.pause().click();
          await expect(play.pauseOverlay()).toBeVisible({ timeout: WAIT.live });
          await expect(play.pauseOverlay()).toContainText('Paused');
        });

        const link = await test.step('«New projector link»: the href carries lang=en', async () => {
          await home.rotate().click();
          await home.confirmDialog('Issue a new projector link?').waitFor();
          await home.confirmYes().click();
          await expect(home.screenLink()).toBeVisible();
          await expect(home.screenLink()).toHaveAttribute('href', /[?&]lang=en(&|#|$)/);
          return pathOf(await home.screenLink().getAttribute('href'));
        });

        await test.step('the link opened in a fresh context shows the board «Overall» in English', async () => {
          const projector = await openPage(browser, contexts, devices['Desktop Chrome']);
          await projector.goto(link);
          await expect(new ScreenPage(projector, 'en').overallTable()).toBeVisible({ timeout: WAIT.live * 5 });
          await expect(projector.locator('html')).toHaveAttribute('lang', 'en');
        });
      } finally {
        await Promise.all(contexts.map((context) => context.close()));
      }
    },
  );
});

test.describe('E02 two languages in one session', () => {
  test.use({ sessionStage: 1, pupilCount: 1 });

  // Red when useSessionPanel passes the server's projector URL unchanged: the link has no lang, and the projector that stored English opens in English.
  test(
    'E02 teacher in Ukrainian, pupil in English: the projector link says lang=uk and wins over a stored English; the pupil keeps English on pause',
    { tag: ['@stack', '@acceptance', '@lang'] },
    async ({ browser, teacher, pupils }) => {
      const [pupil] = pupils;
      if (pupil === undefined) throw new Error('no pupil');
      const home = new AdminHomePage(teacher);
      const play = new PlayPage(pupil, 'en');
      const contexts: BrowserContext[] = [];
      try {
        await test.step('the pupil reads the play page in English, the teacher\'s page in Ukrainian', async () => {
          await play.open();
          await expect(play.level('Архітектор')).toBeVisible();
          await expect(pupil.locator('html')).toHaveAttribute('lang', 'en');
          await teacher.goto(withLang('/admin', 'uk'));
          await expect(home.title()).toBeVisible();
          await expect(teacher.locator('html')).toHaveAttribute('lang', 'uk');
        });

        const link = await test.step('the teacher\'s projector link has lang=uk', async () => {
          await expect(home.rotate()).toBeEnabled();
          await home.rotate().click();
          await expect(home.confirmDialog('Видати нове посилання для проєктора?')).toBeVisible();
          await home.confirmYes().click();
          await expect(home.screenLink()).toBeVisible();
          await expect(home.screenLink()).toHaveAttribute('href', /[?&]lang=uk(&|#|$)/);
          return pathOf(await home.screenLink().getAttribute('href'));
        });

        await test.step('a projector that stored English opens the link in Ukrainian and keeps it after a reload', async () => {
          const context = await browser.newContext(devices['Desktop Chrome']);
          contexts.push(context);
          // the choice of this browser is English, written before the page runs (once: the page stores the language of the link afterwards)
          await context.addInitScript((key) => {
            if (window.localStorage.getItem(key) === null) window.localStorage.setItem(key, 'en');
          }, LANGUAGE_STORAGE_KEY);
          const projector = await context.newPage();
          const screen = new ScreenPage(projector, 'uk');
          await projector.goto(link);
          await expect(screen.overallTable()).toBeVisible({ timeout: WAIT.live * 5 });
          await expect(projector.locator('html')).toHaveAttribute('lang', 'uk');
          await projector.reload();
          await expect(screen.overallTable()).toBeVisible({ timeout: WAIT.live * 5 });
          await expect(projector.locator('html')).toHaveAttribute('lang', 'uk');
        });

        await test.step('after the teacher\'s pause the pupil still reads English', async () => {
          await home.pause().click();
          await expect(play.pauseOverlay()).toBeVisible({ timeout: WAIT.live });
          await expect(play.pauseOverlay()).toContainText('Paused');
          await expect(pupil.locator('html')).toHaveAttribute('lang', 'en');
        });
      } finally {
        await Promise.all(contexts.map((context) => context.close()));
      }
    },
  );
});
