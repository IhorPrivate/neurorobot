import { expect, type Page, test } from '@playwright/test';

import { ScreenPage } from '../../pages/ScreenPage';
import { WIDE_FONT_CSS } from '../../support/guide';
import { LANGS, type Lang } from '../../support/language';
import { expectInside, expectNoSideScroll } from '../../support/layout';

/*
 * Rows P01 to P03 of the feature 24 test plan: the class deck on the projector (the presentation of the screen snapshot) fits from
 * 1024x768 to 1920x1080 in both languages, follows the snapshot of the 30 s lobby poll, and obeys the phase rule. The REST calls and
 * the socket are stubbed; layout needs a real browser, so the cases run in the desktop project.
 */

const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';
const TOKEN = 'T0kenAbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-';
const LOBBY_POLL_MS = 30_000;
const SIZES = [
  { width: 1024, height: 768 },
  { width: 1280, height: 720 },
  { width: 1366, height: 768 },
  { width: 1920, height: 1080 },
] as const;
/** The slides of P01: the first, the score widget (9th) and an index beyond the deck (shown as the last). */
const SLIDES = [
  { index: 0, position: '1 / 13' },
  { index: 8, position: '9 / 13' },
  { index: 99, position: '13 / 13' },
] as const;

type Phase = 'LOBBY' | 'ACTIVE' | 'FINISHED';
interface Presentation {
  slideIndex: number | null;
  version: number;
}

/** The answer of `/session`; `presentation` is left out when undefined. */
function screenSession(status: Phase, presentation: Presentation | undefined): object {
  return {
    session: {
      id: SESSION_ID,
      code: 'ABC234',
      status,
      stage: status === 'LOBBY' ? 0 : status === 'ACTIVE' ? 2 : 3,
      paused: false,
      pauseMessage: null,
      version: 9,
      worldKey: 'robotics',
      worldVersion: '1.0.0',
      startedAt: null,
      endedAt: null,
      expiresAt: '2030-01-01T12:00:00Z',
      elapsedMs: 0,
      effectiveElapsedMs: 0,
      serverTime: '2030-01-01T09:00:00Z',
    },
    joinUrl: 'https://neurorobot.example.org/player/join?code=ABC234',
    worldTitle: 'Robot maze',
    participantCount: 3,
    ...(presentation === undefined ? {} : { presentation }),
  };
}

/** A leaderboard of one row, final when `final`. */
function board(final: boolean): object {
  const nomination = {
    position: 1,
    participantId: 'p1',
    alias: 'Anna',
    robotName: 'Robot',
    avatar: { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' },
    value: 90,
  };
  return {
    sessionId: SESSION_ID,
    version: 9,
    final,
    preliminary: !final,
    stage: 3,
    generatedAt: '2030-01-01T09:00:00Z',
    overall: [{ ...nomination, currentStage: 3, completedStages: 2, overallScore: 99, stageScores: [] }],
    quality: [nomination],
    speed: [nomination],
  };
}

/** What `/session` answers now: tests change it between polls. */
interface Stub {
  status: Phase;
  presentation: Presentation | undefined;
}

/** Stubs `/api/v1/**` and the socket, installs the fake clock and opens the projector. */
async function openScene(page: Page, stub: Stub, lang: Lang, realTime = false): Promise<ScreenPage> {
  await page.clock.install();
  // P04 lets the import's waits of 0.5 s and 1.5 s run in real time and moves the clock itself afterwards
  if (realTime) await page.clock.resume();
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    const send = (body: unknown): Promise<void> =>
      route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    if (path.endsWith('/session')) return send(screenSession(stub.status, stub.presentation));
    if (path.endsWith('/leaderboard')) return send(board(stub.status === 'FINISHED'));
    return send({});
  });
  await page.routeWebSocket(/\/ws\?/, (ws) => {
    ws.onMessage((message) => {
      if (String(message).startsWith('CONNECT')) ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
    });
  });
  const screen = new ScreenPage(page, lang);
  await screen.open(SESSION_ID, TOKEN, lang);
  return screen;
}

/**
 * The projector's deck fits one screen. It has no buttons (the helper `expectDeckFits` of `support/guide.ts` needs both bottom
 * buttons, which only the phone's deck has), so this is its check without them: after the finite animations the document scrolls in
 * neither direction, the slide neither scrolls nor clips, and the deck, the title and the visual lie inside the viewport.
 */
async function expectProjectorDeckFits(page: Page, screen: ScreenPage): Promise<void> {
  await expect(page.getByTestId('guide-slide')).toBeVisible();
  await page.evaluate(async () => {
    const finite = document.getAnimations().filter((animation) => animation.effect?.getComputedTiming().iterations !== Infinity);
    await Promise.all(finite.map((animation) => animation.finished.catch(() => undefined)));
  });
  const facts = await page.evaluate(() => {
    const root = document.documentElement;
    const slide = document.querySelector('[data-testid="guide-slide"]');
    return {
      pageY: root.scrollHeight - root.clientHeight,
      pageX: root.scrollWidth - root.clientWidth,
      slideY: slide === null ? -1 : slide.scrollHeight - slide.clientHeight,
      slideX: slide === null ? -1 : slide.scrollWidth - slide.clientWidth,
    };
  });
  expect(facts, 'the projector deck scrolls or clips').toEqual({ pageY: 0, pageX: 0, slideY: 0, slideX: 0 });
  await expectNoSideScroll(page);
  await expectInside(page, screen.deck());
  await expectInside(page, screen.deck().getByRole('heading', { level: 1 }));
  await expectInside(page, screen.deck().getByTestId('guide-visual'));
}

test.describe('projector deck', { tag: '@page' }, () => {
  test.skip(({ isMobile }) => isMobile, 'projector sizes run in the desktop project');

  for (const lang of LANGS) {
    const sfx = lang === 'en' ? ' [en]' : '';

    for (const size of SIZES) {
      test.describe(`${String(size.width)}x${String(size.height)}`, () => {
        test.use({ viewport: size });

        for (const slide of SLIDES) {
          // Red when the deck sits inside the AppShell under the header (it then overflows), or the index is not bounded.
          test(`P01 the deck shows slide ${String(slide.index)} as ${slide.position} and fits${sfx}`, async ({ page }) => {
            const screen = await openScene(page, { status: 'LOBBY', presentation: { slideIndex: slide.index, version: 1 } }, lang);

            await expect(screen.deck()).toBeVisible();
            await expect(screen.deck()).toHaveAttribute('data-slide-index', String(slide.index));
            await expect(screen.deckPosition()).toHaveText(slide.position);
            await expect(screen.qrCode()).toHaveCount(0);
            await expectProjectorDeckFits(page, screen);
          });
        }
      });
    }
  }

  test.describe('1024x768 uk with a wider font', () => {
    test.use({ viewport: { width: 1024, height: 768 } });

    for (const slide of SLIDES) {
      // Red when the deck's title or visual no longer fits with a wider font (a title that cannot wrap).
      test(`P05 the deck shows slide ${String(slide.index)} and fits with DejaVu Sans forced`, async ({ page }) => {
        const screen = await openScene(page, { status: 'LOBBY', presentation: { slideIndex: slide.index, version: 1 } }, 'uk');
        await expect(screen.deckPosition()).toHaveText(slide.position);
        await page.addStyleTag({ content: WIDE_FONT_CSS });
        await expectProjectorDeckFits(page, screen);
      });
    }
  });

  test.describe('1280x720 uk', () => {
    test.use({ viewport: { width: 1280, height: 720 } });

    // Red when the deck is never chosen from the snapshot (deckIndex always null) or does not go back when the field turns null.
    test('P02 the 30 s poll turns the lobby into the deck and back', async ({ page }) => {
      const stub: Stub = { status: 'LOBBY', presentation: undefined };
      const screen = await openScene(page, stub, 'uk');

      await test.step('without a presentation: the QR code, no deck', async () => {
        await expect(screen.qrCode()).toBeVisible();
        await expect(screen.deck()).toHaveCount(0);
      });
      await test.step('the poll brings slideIndex 1: the deck at 2 / 13', async () => {
        stub.presentation = { slideIndex: 1, version: 1 };
        await page.clock.runFor(LOBBY_POLL_MS);
        await expect(screen.deckPosition()).toHaveText('2 / 13');
      });
      await test.step('the poll brings null: the QR code is back, no deck', async () => {
        stub.presentation = { slideIndex: null, version: 2 };
        await page.clock.runFor(LOBBY_POLL_MS);
        await expect(screen.qrCode()).toBeVisible();
        await expect(screen.deck()).toHaveCount(0);
      });
    });

    // Red when `ScreenDeck` has no boundary around the lazy deck (the projector stays on the loading line or breaks) or the boundary never resets.
    test('P04 a deck chunk that fails keeps the ordinary view, the next slide loads it', async ({ page }) => {
      const stub: Stub = { status: 'LOBBY', presentation: { slideIndex: 0, version: 1 } };
      const chunk = { blocked: true };
      await page.route(/\/LessonDeck-[^/]*\.js/, (route) => (chunk.blocked ? route.abort() : route.continue()));
      const screen = await openScene(page, stub, 'uk', true);

      await test.step('the chunk is refused on every try (the import waits 0.5 s and 1.5 s between tries, in real time): the QR code of the lobby, no deck', async () => {
        await expect(screen.qrCode()).toBeVisible();
        await expect(screen.deck()).toHaveCount(0);
      });
      await test.step('the next poll brings slide 1: the deck at 2 / 13', async () => {
        chunk.blocked = false;
        stub.presentation = { slideIndex: 1, version: 2 };
        await page.clock.runFor(LOBBY_POLL_MS);
        await expect(screen.deckPosition()).toHaveText('2 / 13');
        await expect(screen.qrCode()).toHaveCount(0);
      });
    });

    // Red when `deckIndex` answers null for the phase `live` (`phase !== 'lobby'`): ACTIVE would show the board instead of the deck.
    test('P03 ACTIVE with a presentation shows the deck and no board', async ({ page }) => {
      const screen = await openScene(page, { status: 'ACTIVE', presentation: { slideIndex: 0, version: 1 } }, 'uk');

      await expect(screen.deckPosition()).toHaveText('1 / 13');
      await expect(screen.overallTable()).toHaveCount(0);
    });

    // Red when the phase condition of deckIndex goes (FINISHED is then no longer null): FINISHED would keep the deck instead of the final view.
    test('P03 FINISHED with a presentation shows the final view and no deck', async ({ page }) => {
      const screen = await openScene(page, { status: 'FINISHED', presentation: { slideIndex: 0, version: 1 } }, 'uk');

      await expect(screen.winners()).toBeVisible();
      await expect(screen.deck()).toHaveCount(0);
    });
  });
});
