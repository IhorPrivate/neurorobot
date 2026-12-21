import { devices, type Browser, type BrowserContext, type Page, type WebSocketRoute } from '@playwright/test';

import { expectStatus } from '../../fixtures/api';
import type { TeacherApi } from '../../fixtures/teacher';
import { expect, test } from '../../fixtures/roles';
import { GuideRemotePanel, REMOTE_STATUS_UK, REMOTE_TOGGLE_UK } from '../../pages/GuideRemotePanel';
import { LecturerGuidePage } from '../../pages/LecturerGuidePage';
import { PlayPage } from '../../pages/PlayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { WAIT } from '../../support/poll';
import { measure } from '../../support/timing';

/*
 * Rows A24-1 and A24-2 of the feature 24 test plan: the lecturer's phone (its own Pixel 7 context with the teacher's cookies) turns the
 * class deck on for the projector and flips its slides, on the real stack. The deck's position text is `k / 13`.
 */

/** The wait for the projector's socket to reconnect and fetch the snapshot: the 20 s `recovery.spec.ts` (A41-4) gives the pupil's page after the same kind of drop (back-off of 1 s to 10 s). */
const RECONNECT_MS = 20_000;

/** A phone context of the lecturer on `/admin/guide`; the caller closes the context. */
async function openLecturer(browser: Browser, teacherApi: TeacherApi): Promise<{ context: BrowserContext; page: Page }> {
  const context = await browser.newContext({ ...devices['Pixel 7'], storageState: await teacherApi.storageState() });
  const page = await context.newPage();
  await new LecturerGuidePage(page).open();
  return { context, page };
}

/**
 * Starts to wait for the answer of the remote's command that carries `slideIndex`; the returned function ends the wait once the
 * panel has processed it (the response is finished and one frame has passed). The panel ignores a press of the toggle while a
 * follow is in flight, and that flight has no sign in the page (the status line stays "on"), so a press must wait for it.
 */
function commandAnswered(page: Page, slideIndex: number | null): () => Promise<void> {
  const answer = page.waitForResponse(
    (response) =>
      response.request().method() === 'POST' &&
      new URL(response.url()).pathname.endsWith('/presentation') &&
      (response.request().postDataJSON() as { slideIndex: number | null }).slideIndex === slideIndex,
  );
  return async () => {
    await (await answer).finished();
    await page.evaluate(() => new Promise<void>((resolve) => {
      requestAnimationFrame(() => {
        resolve();
      });
    }));
  };
}

test.describe('A24-1 the lecturer turns the deck on and flips it', () => {
  test.use({ sessionStage: 0, pupilCount: 1 });

  // Red when the presentation event goes to the session's audience instead of the screen's: the projector stays on the QR code, or the pupil's page starts to fetch.
  test(
    'A24-1 the deck appears on the projector, follows two slides, leaves the pupil alone and goes off',
    { tag: ['@stack', '@acceptance', '@p24'] },
    async ({ browser, teacherApi, projector, pupils }) => {
      await projector.setViewportSize({ width: 1280, height: 720 });
      const screen = new ScreenPage(projector);
      const [pupilPage] = pupils;
      if (pupilPage === undefined) throw new Error('no pupil');
      const lobby = new PlayPage(pupilPage);
      // every answered `GET /player/me/snapshot` of the pupil's page, counted from before the page opens
      const snapshots: string[] = [];
      pupilPage.on('response', (response) => {
        if (response.request().method() === 'GET' && new URL(response.url()).pathname.endsWith('/player/me/snapshot')) snapshots.push(response.url());
      });
      const lecturerView = await openLecturer(browser, teacherApi);
      try {
        const remote = new GuideRemotePanel(lecturerView.page);

        let settled = 0;
        await test.step('the projector shows the QR code, the pupil its lobby and has settled', async () => {
          await expect(screen.qrCode()).toBeVisible();
          await lobby.open();
          await expect(lobby.lobbyHeading()).toBeVisible();
          // the page loads its snapshot, then fetches it once more when its socket turns online: both are answered before the count starts
          await expect.poll(() => snapshots.length, { timeout: WAIT.live }).toBeGreaterThanOrEqual(2);
          settled = snapshots.length;
        });

        await test.step('the lecturer turns the deck on: 1 / 13 within the budget', async () => {
          await expect(remote.panel()).toHaveAttribute('data-state', 'off');
          await expect(remote.status()).toHaveText(REMOTE_STATUS_UK.off);
          await expect(remote.toggle()).toHaveText(REMOTE_TOGGLE_UK.on);
          const { ms } = await measure('the deck on the projector', async () => {
            await remote.toggle().click();
            await expect(screen.deckPosition()).toHaveText('1 / 13', { timeout: WAIT.live });
          });
          expect(ms, 'budget of the live update').toBeLessThanOrEqual(WAIT.live);
          // the lecturer's own answer: the panel has left "sending" before the keys are pressed
          await expect(remote.toggle()).toHaveText(REMOTE_TOGGLE_UK.off);
          await expect(remote.status()).toHaveText(REMOTE_STATUS_UK.on);
        });

        await test.step('two ArrowRight: 3 / 13 within the budget', async () => {
          const answered = commandAnswered(lecturerView.page, 2);
          const { ms } = await measure('two slides on the projector', async () => {
            await remote.next();
            await remote.next();
            await expect(screen.deckPosition()).toHaveText('3 / 13', { timeout: WAIT.live });
          });
          expect(ms, 'budget of the live update').toBeLessThanOrEqual(WAIT.live);
          await expect(remote.panel()).toHaveAttribute('data-state', 'on');
          await answered();
        });

        await test.step('the pupil keeps its lobby and fetched no snapshot', async () => {
          await expect(lobby.lobbyHeading()).toBeVisible();
          expect(snapshots).toHaveLength(settled);
        });

        await test.step('off: the QR code is back within the budget, no deck', async () => {
          const { ms } = await measure('the deck off the projector', async () => {
            await remote.toggle().click();
            await expect(screen.qrCode()).toBeVisible({ timeout: WAIT.live });
          });
          expect(ms, 'budget of the live update').toBeLessThanOrEqual(WAIT.live);
          await expect(screen.deck()).toHaveCount(0);
          await expect(remote.panel()).toHaveAttribute('data-state', 'off');
          await expect(remote.status()).toHaveText(REMOTE_STATUS_UK.off);
        });
      } finally {
        await lecturerView.context.close();
      }
    },
  );
});

test.describe('A24-2 reload, a lost connection and the end of the session', () => {
  test.use({ sessionStage: 1 });

  // Red when the screen snapshot carries a constant "off" (the reload and the reconnect lose the slide) or the end of the session leaves the deck or the toggle.
  test(
    'A24-2 a reload and a reconnect keep the slide; the end of the session shows the final view and removes the toggle',
    { tag: ['@stack', '@acceptance', '@p24'] },
    async ({ browser, teacherApi, projector, session }) => {
      await projector.setViewportSize({ width: 1280, height: 720 });
      const screen = new ScreenPage(projector);
      const lecturerView = await openLecturer(browser, teacherApi);
      // the projector's socket is routed so that it can be cut: while `down` the live socket is closed and every new one is closed at once
      const socket: { down: boolean; open: { page: WebSocketRoute; server: WebSocketRoute }[] } = { down: false, open: [] };
      await projector.routeWebSocket(/\/ws(\?|$)/, (route) => {
        if (socket.down) {
          void route.close();
          return;
        }
        const server = route.connectToServer();
        socket.open.push({ page: route, server });
      });
      try {
        const remote = new GuideRemotePanel(lecturerView.page);
        const lecturer = new LecturerGuidePage(lecturerView.page);

        await test.step('deck on, one ArrowRight: 2 / 13', async () => {
          await expect(remote.panel()).toHaveAttribute('data-state', 'off');
          await remote.toggle().click();
          await expect(screen.deckPosition()).toHaveText('1 / 13', { timeout: WAIT.live });
          await expect(remote.toggle()).toHaveText(REMOTE_TOGGLE_UK.off);
          await remote.next();
          await expect(screen.deckPosition()).toHaveText('2 / 13', { timeout: WAIT.live });
        });

        await test.step('a reload of the projector shows 2 / 13 again', async () => {
          await projector.reload();
          await expect(screen.deckPosition()).toHaveText('2 / 13');
        });

        await test.step('the projector is offline, the lecturer flips two slides, the panel settles', async () => {
          socket.down = true;
          await projector.context().setOffline(true);
          for (const { page: route, server } of socket.open.splice(0)) {
            await server.close();
            await route.close();
          }
          await remote.next();
          await remote.next();
          await expect(lecturer.position()).toHaveText('4 / 13');
          await expect(remote.panel()).toHaveAttribute('data-state', 'on');
          await expect(remote.toggle()).toBeEnabled();
          await expect(screen.deckPosition()).toHaveText('2 / 13');
        });

        await test.step('back online: 4 / 13', async () => {
          socket.down = false;
          await projector.context().setOffline(false);
          await expect(screen.deckPosition()).toHaveText('4 / 13', { timeout: RECONNECT_MS });
        });

        await test.step('the teacher finishes the session: the final view, no deck, no toggle', async () => {
          expectStatus(await teacherApi.command(session.sessionId, 'finish'), 200, 'finish');
          await expect(screen.overallTable()).toBeVisible({ timeout: WAIT.live * 3 });
          await expect(screen.deck()).toHaveCount(0);
          await expect(remote.toggle()).toHaveCount(0, { timeout: WAIT.live * 3 });
        });
      } finally {
        await lecturerView.context.close();
      }
    },
  );
});
