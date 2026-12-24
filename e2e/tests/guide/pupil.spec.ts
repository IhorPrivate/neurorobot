import { expect, type Page, test } from '@playwright/test';

import { GuidePage } from '../../pages/GuidePage';
import { expectDeckFits, expectTargets, settleAnimations, touchSwipe, WIDE_FONT_CSS } from '../../support/guide';
import { LANGS, LANGUAGE_NAMES, type Lang } from '../../support/language';
import { expectNoSideScroll } from '../../support/layout';

/*
 * Feature 22: the pupil's guide `/guide` in a browser, at phone sizes, no backend (`vite preview`). Rows P13-P20, P26, P27, P29 and P30 of
 * plans/feature-22-guide-pupil/test-plan.md. The texts are copied from frontend/src/constants/texts/{uk,en}/{guidePupilTexts,guideTexts,playerTexts}.ts
 * (this project never imports from frontend/). The deck helpers are those of feature 21 (`pages/GuidePage.ts`, `support/guide.ts`).
 */

const IDS = ['goal', 'sensors', 'architect', 'trainer', 'score', 'start'] as const;
const COUNT = IDS.length;
const SIZES = [
  { width: 360, height: 640 },
  { width: 390, height: 844 },
] as const;

const TEXTS = {
  uk: {
    titles: ['Навчи робота їхати самому', 'Робот бачить датчиками', 'Рівень 1: Архітектор', 'Рівень 2: Тренер', 'З чого складаються бали', 'Помилки — це нормально'],
    exit: 'Закрити',
    finish: 'До гри!',
    guideLink: 'Як грати',
    train: 'Почати навчання',
    wall: 'Стіна попереду',
    forward: 'Робот обере: Вперед',
    left: 'Робот обере: Ліворуч',
    moreCollisions: 'Більше зіткнень',
    joinCode: 'Код заняття',
  },
  en: {
    titles: ['Teach the robot to drive itself', 'The robot sees with sensors', 'Level 1: Architect', 'Level 2: Trainer', 'What the score is made of', 'Mistakes are normal'],
    exit: 'Close',
    label: 'How to play the game',
    guideLink: 'How to play',
    joinCode: 'Lesson code',
  },
} as const;

/** Title of slide `index` (0-based) in `lang`. */
const title = (lang: Lang, index: number): string => TEXTS[lang].titles[index] ?? '';

const JOIN_URL = '/player/join?code=ABCD23';

const ROBOT_NAME = 'Robik';
const PARTICIPANT_ID = '44444444-4444-4444-8444-444444444444';
const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e92';
const SERVER_TIME = '2030-01-01T09:00:00Z';
const DENIED = { allowed: false, reason: 'SESSION_NOT_ACTIVE' };

/** The answer of `/player/me/snapshot`: a pupil who has joined a session that is still in the lobby. */
const LOBBY_SNAPSHOT = {
  participantId: PARTICIPANT_ID,
  sessionId: SESSION_ID,
  version: 1,
  session: {
    id: SESSION_ID,
    code: 'ABCD23',
    status: 'LOBBY',
    stage: 0,
    paused: false,
    pauseMessage: null,
    version: 1,
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    startedAt: null,
    endedAt: null,
    expiresAt: '2030-01-01T12:00:00Z',
    elapsedMs: 0,
    effectiveElapsedMs: 0,
    serverTime: SERVER_TIME,
  },
  participant: {
    participantId: PARTICIPANT_ID,
    alias: 'Anna',
    robotName: ROBOT_NAME,
    avatar: { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' },
    status: 'JOINED',
    online: true,
    joinedAt: SERVER_TIME,
    lastSeenAt: SERVER_TIME,
  },
  stage: 0,
  attemptsUsed: 0,
  stages: [1, 2].map((stageNo) => ({ stageNo, status: 'LOCKED', attemptsUsed: 0, maxAttempts: 3, unlockedAt: null, closedAt: null })),
  walletBalance: 100,
  currentModel: {
    id: '11111111-1111-4111-8111-111111111111',
    revision: 1,
    parentModelId: null,
    sourceModelId: null,
    stageNo: 1,
    origin: 'INITIAL',
    architecture: { schemaVersion: 1, observationKeys: [], actionKeys: [], layers: [] },
    parameters: { schemaVersion: 1, weights: [], biases: [] },
    sha256: '0'.repeat(64),
    createdAt: SERVER_TIME,
  },
  activeAttempt: null,
  activeTraining: null,
  lastTraining: null,
  ownedUpgradeKeys: [],
  scores: { stages: [], overallScore: 0, finalStanding: null },
  permissions: { canEditArchitecture: DENIED, canEditWeights: DENIED, canTrain: DENIED, canBuy: DENIED, canStartAttempt: DENIED },
  world: {
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    title: 'Robot maze',
    description: '',
    type: 'GRID_NAVIGATION',
    observations: [],
    actions: [],
    levels: [],
    scoring: {},
    strategies: [],
    weightStep: 0.05,
    cta: null,
  },
  serverTime: SERVER_TIME,
};

/** Stubs `/api/v1/**` for a pupil in the lobby ({@link LOBBY_SNAPSHOT}) and the player's STOMP socket. */
async function stubLobby(page: Page): Promise<void> {
  await page.route('**/api/v1/**', (route) => {
    const body = new URL(route.request().url()).pathname.endsWith('/player/me/snapshot') ? LOBBY_SNAPSHOT : {};
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
  });
  await page.routeWebSocket(/\/ws\?/, (ws) => {
    ws.onMessage((message) => {
      if (String(message).startsWith('CONNECT')) ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
    });
  });
}

/** The path with `lang` set (the default language is Ukrainian and keeps the plain path). */
function guideUrl(lang: Lang, hash = ''): string {
  return `/guide${lang === 'en' ? '?lang=en' : ''}${hash}`;
}

/** Waits until the deck shows the slide `index` (0-based), by its `data-slide-id`. */
async function expectSlide(page: Page, index: number, settled = true): Promise<void> {
  const guide = new GuidePage(page);
  await expect(guide.slide()).toHaveAttribute('data-slide-id', IDS[index] ?? '');
  await expect(guide.position()).toHaveText(`${String(index + 1)} / ${String(COUNT)}`);
  // boxes are measured and touches start on the slide after this: wait until its entrance transform has ended
  if (settled) await settleAnimations(page);
}

/** The number in a `guide-score-total` text such as `94,0`. */
async function scoreTotal(page: Page): Promise<number> {
  return Number((await page.getByTestId('guide-score-total').innerText()).replace(',', '.'));
}

for (const size of SIZES) {
  const label = `${String(size.width)}x${String(size.height)}`;

  test.describe(`pupil's guide at ${label}`, { tag: '@page' }, () => {
    test.use({ viewport: size, hasTouch: true, isMobile: true });

    // Red when a slide scrolls, clips or hides a button on a phone, or a target is under 44 px: `title` of 3u in `_guide.scss`, or a `min-height: 420px` on the visual.
    test(`P13 ${label}: each of the six slides fits without scrolling and has 44 px targets, in uk and en`, async ({ page }) => {
      test.setTimeout(90_000); // 24 slides with settling and target checks
      for (const lang of LANGS) {
        await page.goto(guideUrl(lang));
        for (let index = 0; index < COUNT; index += 1) {
          await test.step(`${lang} slide ${String(index + 1)}`, async () => {
            await expectSlide(page, index);
            await expect(page.getByRole('heading', { level: 1 })).toHaveText(title(lang, index));
            await expectDeckFits(page);
            await expectTargets(page);
            if (index < COUNT - 1) await new GuidePage(page).next().tap();
          });
        }
      }
    });

    // Red when a drawing or a text of a slide needs more room in a wider font than the phone gives it: the CI runner has other fonts than a developer's machine.
    test(`P29 ${label}: each of the six slides fits with a wide font forced, in uk and en`, async ({ page }) => {
      test.setTimeout(90_000);
      const guide = new GuidePage(page);
      for (const lang of LANGS) {
        await page.goto(guideUrl(lang));
        await page.addStyleTag({ content: WIDE_FONT_CSS });
        for (let index = 0; index < COUNT; index += 1) {
          await test.step(`${lang} slide ${String(index + 1)} in a wide font`, async () => {
            await expectSlide(page, index);
            await expect(guide.title()).toHaveText(title(lang, index));
            await expectDeckFits(page);
            if (index < COUNT - 1) await guide.next().tap();
          });
        }
      }
    });
  });
}

test.describe("pupil's guide, gestures and widgets at 360x640", { tag: '@page' }, () => {
  test.use({ viewport: SIZES[0], hasTouch: true, isMobile: true });

  // Red when `.stage` loses `touch-action: pan-y` (the browser claims the touch), the signs in `swipeStep` are swapped, a swipe that starts on a widget control moves the slide, or the tap zones are swapped.
  test('P14 a real touch swipe left on the title goes on and sets #2, right goes back, one that starts on a widget control moves nothing, a drag down does nothing; the right half of the bottom bar goes on, the left half back (the taps come first)', async ({ page }) => {
    const guide = new GuidePage(page);
    await guide.open('/guide#1');
    await expectSlide(page, 0);

    // the two taps on the bottom bar come first: Chromium turns the first tap that follows a touch swipe by about a second into no click
    const bar = await page.getByRole('navigation').boundingBox();
    expect(bar, 'the bottom bar has a box').not.toBeNull();
    if (bar === null) return;
    await page.touchscreen.tap(bar.x + bar.width * 0.75, bar.y + bar.height / 2);
    await expect(page).toHaveURL(/#2$/);
    await expectSlide(page, 1);
    await page.touchscreen.tap(bar.x + bar.width * 0.25, bar.y + bar.height / 2);
    await expect(page).toHaveURL(/#1$/);
    await expectSlide(page, 0);

    await touchSwipe(page, 'h1', 'left');
    await expect(page).toHaveURL(/#2$/);
    await expectSlide(page, 1);
    // to the right: 200 px of room from the first toggle, and a deck that did not check the control would show #1
    await touchSwipe(page, '[data-testid="guide-sensors"] button', 'right');
    await expect(page).toHaveURL(/#2$/);
    await expectSlide(page, 1);
    await touchSwipe(page, 'h1', 'right');
    await expect(page).toHaveURL(/#1$/);
    await expectSlide(page, 0);
    await guide.dragDown();
    await expect(page).toHaveURL(/#1$/);
    await expectSlide(page, 0);
  });

  // Red when a widget grows its slide by touch: the sensor result, the training chart or the score bars push a bottom button out of the viewport.
  test('P17 taps: a sensor toggle changes the decision; «Почати навчання» four times disables the button; «+» on collisions lowers the score; the slide still fits after each', async ({ page }) => {
    const t = TEXTS.uk;
    const guide = new GuidePage(page);
    await page.goto('/guide#2');
    await expectSlide(page, 1);

    await test.step('sensors', async () => {
      await expect(page.getByTestId('guide-sensors-result')).toHaveText(t.forward);
      await page.getByTestId('guide-sensors').getByRole('button', { name: t.wall }).tap();
      await expect(page.getByTestId('guide-sensors-result')).toHaveText(t.left);
      await expectDeckFits(page);
    });

    await test.step('training', async () => {
      await guide.next().tap();
      await guide.next().tap();
      await expectSlide(page, 3);
      const train = page.getByTestId('guide-training').getByRole('button', { name: t.train });
      for (let pack = 0; pack < 4; pack += 1) {
        await expect(train).toBeEnabled();
        await train.tap();
        await expectDeckFits(page);
      }
      await expect(train).toBeDisabled();
    });

    await test.step('score', async () => {
      await guide.next().tap();
      await expectSlide(page, 4);
      const before = await scoreTotal(page);
      await page.getByTestId('guide-score').getByRole('button', { name: t.moreCollisions }).tap();
      await expect.poll(() => scoreTotal(page)).toBeLessThan(before);
      await expectDeckFits(page);
    });
  });

  // Red when the join page loses the link or the code, or the guide's exit does not lead back to the page it was opened from.
  test('P18 the join page has «Як грати» and no side scroll; a tap opens /guide; «До гри!» and «Закрити» return to /player/join?code=ABCD23 with the code in the field', async ({ page }) => {
    const t = TEXTS.uk;
    const guide = new GuidePage(page);
    await page.goto(JOIN_URL);
    await expect(page.getByLabel(t.joinCode)).toHaveValue('ABCD23');
    const link = page.getByRole('link', { name: t.guideLink });
    await expect(link).toBeVisible();
    await expectNoSideScroll(page);

    await link.tap();
    await expect(page).toHaveURL(/\/guide$/);
    await expectSlide(page, 0);
    for (let index = 1; index < COUNT; index += 1) await guide.next().tap();
    await expectSlide(page, COUNT - 1);
    await page.getByRole('link', { name: t.finish }).tap();
    await expect(page).toHaveURL(/\/player\/join\?code=ABCD23$/);
    await expect(page.getByLabel(t.joinCode)).toHaveValue('ABCD23');

    await page.getByRole('link', { name: t.guideLink }).tap();
    await expectSlide(page, 0);
    await page.getByRole('link', { name: t.exit }).tap();
    await expect(page).toHaveURL(/\/player\/join\?code=ABCD23$/);
    await expect(page.getByLabel(t.joinCode)).toHaveValue('ABCD23');
  });

  // Red when the language switch inside the guide loses the way back (the reload starts a document without the router state): the pupil would land on a join form without the code.
  test('P26 from /player/join?code=ABCD23 the guide switched to English leads back to /player/join?code=ABCD23, in English', async ({ page }) => {
    const guide = new GuidePage(page);
    await page.goto(JOIN_URL);
    await page.getByRole('link', { name: TEXTS.uk.guideLink }).tap();
    await expectSlide(page, 0);

    await page.getByRole('button', { name: LANGUAGE_NAMES.en }).tap();
    await expect(guide.title()).toHaveText(title('en', 0));
    await expect(page).toHaveURL(/\/guide\?lang=en$/);
    await expect(page.getByRole('link', { name: TEXTS.en.exit })).toHaveAttribute('href', JOIN_URL);

    await page.getByRole('link', { name: TEXTS.en.exit }).tap();
    await expect(page).toHaveURL(/\/player\/join\?code=ABCD23$/);
    await expect(page.getByLabel(TEXTS.en.joinCode)).toHaveValue('ABCD23');
  });

  // Red when the language switch inside the guide loses the way back to the lobby: `Close` would lead to the join form, away from the pupil's robot.
  test('P30 from the lobby the guide switched to English leads back to /player/play with the same robot, in English', async ({ page }) => {
    const guide = new GuidePage(page);
    const robot = page.getByRole('heading', { level: 1, name: ROBOT_NAME });
    await stubLobby(page);
    await page.goto('/player/play');
    await expect(robot).toBeVisible();
    await page.getByRole('link', { name: TEXTS.uk.guideLink }).tap();
    await expectSlide(page, 0);

    await page.getByRole('button', { name: LANGUAGE_NAMES.en }).tap();
    await expect(guide.title()).toHaveText(title('en', 0));

    await page.getByRole('link', { name: TEXTS.en.exit }).tap();
    await expect(page).toHaveURL(/\/player\/play$/);
    await expect(robot).toBeVisible();
    await expect(page.getByRole('link', { name: TEXTS.en.guideLink })).toBeVisible();
  });
});

test.describe("pupil's guide on a wide screen", { tag: '@page' }, () => {
  test.use({ viewport: { width: 1280, height: 720 }, hasTouch: false, isMobile: false });

  // Red when a key is not handled (`PageDown` removed from `keyStep`), or the phone variant stops being a centred column that fits 720 px.
  test('P15 ArrowRight, PageDown, Space, ArrowLeft, PageUp, End and Home move the slide and the hash; the phone column is centred and fits', async ({ page }) => {
    await page.goto('/guide#1');
    await expectSlide(page, 0);

    const steps: (readonly [string, number])[] = [
      ['ArrowRight', 1],
      ['PageDown', 2],
      ['Space', 3],
      ['ArrowLeft', 2],
      ['PageUp', 1],
      ['End', COUNT - 1],
      ['Home', 0],
    ];
    for (const [key, index] of steps) {
      await page.keyboard.press(key);
      await expect(page, key).toHaveURL(new RegExp(`#${String(index + 1)}$`));
      await expectSlide(page, index);
    }

    await expect(new GuidePage(page).deck()).toHaveAttribute('data-variant', 'phone');
    // the deck fills the window; the column that holds the title is one phone wide: at most 30rem (`--guide-phone-column`), centred
    const box = await new GuidePage(page).title().locator('..').boundingBox();
    expect(box, 'the column has a box').not.toBeNull();
    if (box === null) return;
    expect(Math.abs(box.x + box.width / 2 - 640), 'the column is centred').toBeLessThanOrEqual(1);
    expect(box.width, 'the column is no wider than 30rem').toBeLessThanOrEqual(480.5);
    await expectDeckFits(page);
  });
});

test.describe("pupil's guide on a phone turned sideways", { tag: '@page' }, () => {
  test.use({ viewport: { width: 640, height: 360 }, hasTouch: true, isMobile: true });

  // Red when the title of a slide is pushed above the top of `main` (a centred flex column taller than `main` cuts its top, and a scroll cannot reach it).
  test('P27 640x360: the title of every slide is reachable (not above the top of main) in uk and en', async ({ page }) => {
    test.setTimeout(90_000);
    const guide = new GuidePage(page);
    for (const lang of LANGS) {
      await page.goto(guideUrl(lang));
      for (let index = 0; index < COUNT; index += 1) {
        await test.step(`${lang} slide ${String(index + 1)}`, async () => {
          await expectSlide(page, index);
          const cut = await page.evaluate(() => {
            const main = document.querySelector('main');
            const heading = document.querySelector('h1');
            if (main === null || heading === null) return null;
            main.scrollTop = 0;
            const room = main.getBoundingClientRect();
            const box = heading.getBoundingClientRect();
            return { above: Math.max(0, room.top - box.top), left: Math.max(0, -box.left), right: Math.max(0, box.right - window.innerWidth), below: Math.max(0, box.top - room.bottom) };
          });
          expect(cut, 'main and the title exist').not.toBeNull();
          expect(cut, 'pixels of the title outside the reachable area of main').toEqual({ above: 0, left: 0, right: 0, below: 0 });
          if (index < COUNT - 1) await guide.next().tap();
        });
      }
    }
  });
});

test.describe("pupil's guide, address and language", { tag: '@page' }, () => {
  // Red when `slideIndexOfHash` ignores the fragment (always slide 1), a reload loses the slide, or the language switch drops `#5`.
  test('P16 a full load of /guide#5 shows slide 5 and a reload keeps it; /guide?lang=en#5 is English; the language switch keeps #5', async ({ page }) => {
    await page.goto('/guide#5');
    await expectSlide(page, 4);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(title('uk', 4));

    await page.reload();
    await expectSlide(page, 4);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(title('uk', 4));

    await page.goto('/guide?lang=en#5');
    await expectSlide(page, 4);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(title('en', 4));
    await expect(page.getByRole('region', { name: TEXTS.en.label })).toBeVisible();

    await page.goto('/guide?lang=uk#5');
    await expectSlide(page, 4);
    await page.getByRole('button', { name: LANGUAGE_NAMES.en }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(title('en', 4));
    await expect(page).toHaveURL(/#5$/);
    await expectSlide(page, 4);
  });

  // Red when the join page loads the guide before the tap (a static import of the deck), or the pupil's guide loads the teacher's or the projector's code or any note.
  test('P19 /player/join loads no guide code before the tap; /guide loads nothing of the admin or screen tree and no JavaScript with guide-notes or guide-lecturer', async ({ page }) => {
    let urls: string[] = [];
    let bodies: Promise<string>[] = [];
    page.on('response', (response) => {
      urls.push(response.url());
      if (new URL(response.url()).pathname.endsWith('.js')) bodies.push(response.text().catch(() => ''));
    });

    await test.step('the join page before the tap', async () => {
      await page.goto('/player/join');
      await expect(page.getByRole('link', { name: TEXTS.uk.guideLink })).toBeVisible();
      expect(urls.filter((url) => url.includes('GuideRoutes-'))).toEqual([]);
      const sources = await Promise.all(bodies);
      expect(sources.filter((source) => source.includes('guide-deck')), 'JavaScript of the deck loaded with the join page').toHaveLength(0);
    });

    await test.step('the guide after the tap and after a full load', async () => {
      urls = [];
      bodies = [];
      await page.getByRole('link', { name: TEXTS.uk.guideLink }).click();
      await expectSlide(page, 0);
      expect(urls.filter((url) => url.includes('GuideRoutes-')).length, 'the guide chunk is loaded by the tap').toBeGreaterThan(0);
      await page.goto('/guide');
      await expectSlide(page, 0);
      expect(urls.filter((url) => url.includes('AdminRoutes-') || url.includes('ScreenRoutes-'))).toEqual([]);
      const sources = await Promise.all(bodies);
      expect(sources.length, 'JavaScript was loaded').toBeGreaterThan(0);
      expect(sources.filter((source) => source.includes('guide-notes') || source.includes('guide-lecturer'))).toHaveLength(0);
    });
  });

  test.describe('reduced motion', () => {
    test.use({ reducedMotion: 'reduce' });

    // Red when the slide animation runs under `prefers-reduced-motion: reduce` (moved out of `m.reduced-motion-safe`), or does not run without it.
    test('P20 with reduced motion no animation runs after a slide change and after training; without it a slide change runs one', async ({ page }) => {
      const guide = new GuidePage(page);
      const animations = (): Promise<number> => page.evaluate(() => document.getAnimations().length);
      // animations that have started since the page loaded (an animation too short to be caught by `getAnimations` still counts)
      const started = (): Promise<number> => page.evaluate(() => (window as unknown as { __started?: number }).__started ?? 0);
      await page.goto('/guide#3');
      await expectSlide(page, 2, false);
      await page.evaluate(() => {
        const counter = window as unknown as { __started?: number };
        counter.__started = 0;
        document.addEventListener('animationstart', () => { counter.__started = (counter.__started ?? 0) + 1; }, true);
      });

      await guide.next().click();
      await expectSlide(page, 3, false);
      await expect(page.getByRole('heading', { level: 1 })).toHaveText(title('uk', 3));
      expect(await animations(), 'animations after a slide change').toBe(0);
      await page.getByTestId('guide-training').getByRole('button', { name: TEXTS.uk.train }).click();
      await expect(page.getByTestId('guide-training-episodes')).not.toHaveText(/\b0$/);
      expect(await animations(), 'animations after training').toBe(0);
      expect(await started(), 'animations started with reduced motion').toBe(0);

      await page.emulateMedia({ reducedMotion: 'no-preference' });
      await guide.next().click();
      await expectSlide(page, 4, false);
      await expect.poll(started, { message: 'a slide change starts an animation' }).toBeGreaterThan(0);
    });
  });
});
