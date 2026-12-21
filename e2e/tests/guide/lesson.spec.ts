import { expect, type Page, test } from '@playwright/test';

import { GuidePage } from '../../pages/GuidePage';
import { FIRST_NOTE_UK, LecturerGuidePage } from '../../pages/LecturerGuidePage';
import { expectDeckFits, expectTargets, touchSwipe } from '../../support/guide';
import { LANGS, withLang, type Lang } from '../../support/language';
import { expectInside } from '../../support/layout';

/*
 * Rows L17 to L23 of the feature 23 test plan: the class deck `/guide/lesson` at projector and phone sizes, its keys and widgets, the lecturer's
 * phone view `/admin/guide` with the teacher stubbed, the guard, the chunk that holds the notes and the two links of the teacher's panel.
 * Layout needs a real browser. The teacher's API and socket are stubbed as e2e/tests/admin/fit.spec.ts does. Texts are copied from the dictionaries.
 */

/** The ids of the 13 slides of the class deck, in order (`data-slide-id`). */
const SLIDE_IDS = ['hello', 'join', 'loop', 'sensors', 'network', 'weights', 'architect', 'run', 'score', 'training', 'trainer', 'rating', 'go'] as const;
const COUNT = SLIDE_IDS.length;
/** A walk over 13 slides makes about 30 browser calls per slide: more than the default 30 s when four workers share the machine. */
const WALK_TIMEOUT_MS = 120_000;

const PROJECTORS = [
  { width: 1024, height: 768 },
  { width: 1280, height: 720 },
  { width: 1366, height: 768 },
  { width: 1400, height: 1050 },
  { width: 1920, height: 1080 },
] as const;
/** `notesMin`: the least height of the notes panel with the `remote` slot forced to 125 px (the brief of the rework: measured 252 and more at 360x640). */
const PHONES = [
  { width: 360, height: 640, notesMin: 200 },
  { width: 390, height: 844, notesMin: 380 },
] as const;
/** Height of the block that stands for feature 24's remote control in the `remote` slot. */
const REMOTE_BLOCK_PX = 125;

/** Texts of the class deck and its widgets in both languages (`GUIDE_TEXTS`, `ADMIN_TEXTS.GUIDE`, `GUIDE_LESSON_TEXTS`). */
const TEXTS: Readonly<Record<Lang, { sensor: string; more: string; train: string; classDeck: string; lecturer: string; exit: string; login: string }>> = {
  uk: { sensor: 'Стіна попереду', more: 'Більше: Зіткнення', train: 'Почати навчання', classDeck: 'Презентація для класу', lecturer: 'Нотатки лектора', exit: 'Закрити', login: 'Вхід для вчителя' },
  en: { sensor: 'Wall ahead', more: 'More: Collisions', train: 'Start training', classDeck: 'Class presentation', lecturer: 'Lecturer notes', exit: 'Close', login: 'Teacher login' },
};

const SESSION_EXPIRES = '2030-01-01T18:00:00Z';
const PROBLEM_401 = { type: 'urn:neurorobot:problem:unauthenticated', title: 'UNAUTHENTICATED', status: 401, code: 'UNAUTHENTICATED' };

/** Stubs `/api/v1/**` for a logged-in teacher without a session (or, with `loggedIn` false, for a refused one) and the admin STOMP socket. */
async function stubStack(page: Page, loggedIn = true): Promise<void> {
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    const send = (status: number, body: unknown): Promise<void> => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
    if (path.endsWith('/admin/me')) {
      return loggedIn
        ? send(200, { adminId: '11111111-1111-4111-8111-111111111111', username: 'teacher', sessionExpiresAt: SESSION_EXPIRES })
        : send(401, PROBLEM_401);
    }
    if (path.endsWith('/admin/sessions')) return send(200, { items: [] });
    if (path.endsWith('/admin/worlds')) return send(200, { items: [] });
    return send(200, {});
  });
  await page.routeWebSocket(/\/ws\?/, (ws) => {
    ws.onMessage((message) => {
      if (String(message).startsWith('CONNECT')) ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
    });
  });
}

/** Waits for the slide of the deck by its id. */
async function expectSlide(page: Page, id: string): Promise<void> {
  await expect(page.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', id);
}

/** The pixels of a number as `getComputedStyle` writes it. */
async function fontSizeOf(page: Page): Promise<number> {
  return page.getByRole('heading', { level: 1 }).evaluate((element) => Number.parseFloat(getComputedStyle(element).fontSize));
}

test.describe('L17 the class deck at projector sizes', { tag: '@page' }, () => {

  for (const size of PROJECTORS) {
    for (const lang of LANGS) {
      test.describe(`${String(size.width)}x${String(size.height)}`, () => {
        test.use({ viewport: size, hasTouch: false, isMobile: false });

        // Red when the class unit is `100dvh / 30` (the title is no longer 2.5u), a slide scrolls or clips, or the two-column grid is removed (the visual sits under the title).
        test(`L17 all 13 slides fit, the visual lies to the right of the title, the title is 2.5u [${lang}]`, async ({ page }) => {
          test.setTimeout(WALK_TIMEOUT_MS);
          const guide = new GuidePage(page);
          const unit = Math.min(size.height / 36, size.width / 56);

          await guide.open(withLang('/guide/lesson', lang));

          for (const [index, id] of SLIDE_IDS.entries()) {
            await expectSlide(page, id);
            await expectDeckFits(page);
            const title = await guide.title().boundingBox();
            const visual = await guide.visual().boundingBox();
            expect(title, `${id} title box`).not.toBeNull();
            expect(visual, `${id} visual box`).not.toBeNull();
            if (title !== null && visual !== null) expect(visual.x, `${id}: the visual is right of the title`).toBeGreaterThanOrEqual(title.x + title.width - 0.5);
            expect(await fontSizeOf(page), `${id} title font size`).toBeCloseTo(2.5 * unit, 1);
            if (index < COUNT - 1) await guide.next().click();
          }
        });
      });
    }
  }
});

test.describe('L18 the class deck on a phone', { tag: '@page' }, () => {

  for (const size of PHONES) {
    for (const lang of LANGS) {
      test.describe(`${String(size.width)}x${String(size.height)}`, () => {
        test.use({ viewport: { width: size.width, height: size.height }, hasTouch: true, isMobile: true });

        // Red when the title grows to 3u in `_guide.scss` (a long title overflows a 360 px column) or the class view stays two columns on a phone.
        test(`L18 all 13 slides fit in one column with targets of 44 px [${lang}]`, async ({ page }) => {
          test.setTimeout(WALK_TIMEOUT_MS);
          const guide = new GuidePage(page);

          await guide.open(withLang('/guide/lesson', lang));

          for (const [index, id] of SLIDE_IDS.entries()) {
            await expectSlide(page, id);
            await expectDeckFits(page);
            await expectTargets(page);
            const title = await guide.title().boundingBox();
            const visual = await guide.visual().boundingBox();
            expect(title, `${id} title box`).not.toBeNull();
            expect(visual, `${id} visual box`).not.toBeNull();
            if (title !== null && visual !== null) expect(visual.y, `${id}: one column, the visual is under the title`).toBeGreaterThanOrEqual(title.y + title.height - 0.5);
            if (index < COUNT - 1) await guide.next().click();
          }
        });
      });
    }
  }
});

test.describe('L19 keys, hash and widgets of the class deck', { tag: '@page' }, () => {
  test.use({ viewport: { width: 1280, height: 720 }, hasTouch: false, isMobile: false });

  // Red when `PageUp` is removed from `keyStep` (the step back by PageUp stays on the slide), when a key moves the slide but not the hash, when a full load of
  // `#9` shows another slide, or when a widget does not answer a click.
  test('L19 ArrowRight, PageDown, Space, ArrowLeft, PageUp, End, Home move slide and hash; #9 is score; the three widgets work and the slide fits', async ({ page }) => {
    const guide = new GuidePage(page);
    const t = TEXTS.uk;
    const press = async (key: string, id: (typeof SLIDE_IDS)[number]): Promise<void> => {
      await page.keyboard.press(key);
      await expectSlide(page, id);
      await expect(page).toHaveURL(new RegExp(`#${String(SLIDE_IDS.indexOf(id) + 1)}$`));
    };

    await guide.open('/guide/lesson');
    await expectSlide(page, 'hello');
    await press('ArrowRight', 'join');
    await press('PageDown', 'loop');
    await press('Space', 'sensors');
    await press('ArrowLeft', 'loop');
    await press('PageUp', 'join');
    await press('End', 'go');
    await press('Home', 'hello');

    await guide.open('/guide/lesson#9');
    await expectSlide(page, 'score');

    await guide.open('/guide/lesson#4');
    await expectSlide(page, 'sensors');
    const wall = page.getByRole('button', { name: t.sensor });
    await expect(wall).toHaveAttribute('aria-pressed', 'false');
    await wall.click();
    await expect(wall).toHaveAttribute('aria-pressed', 'true');
    await expectDeckFits(page);

    await guide.open('/guide/lesson#9');
    await expectSlide(page, 'score');
    const collisions = page.locator('[data-stepper="collisions"] [aria-live]');
    const before = Number(await collisions.textContent());
    await page.getByRole('button', { name: t.more }).click();
    await expect(collisions).toHaveText(String(before + 1));
    await expectDeckFits(page);

    await guide.open('/guide/lesson#10');
    await expectSlide(page, 'training');
    const episodes = page.getByTestId('guide-training-episodes');
    const episodesBefore = await episodes.textContent();
    await page.getByRole('button', { name: t.train }).click();
    await expect(episodes).not.toHaveText(episodesBefore ?? '');
    await expectDeckFits(page);
  });
});

test.describe('L20 the lecturer view on a phone', { tag: '@page' }, () => {

  for (const size of PHONES) {
    for (const lang of LANGS) {
      test.describe(`${String(size.width)}x${String(size.height)}`, () => {
        test.use({ viewport: { width: size.width, height: size.height }, hasTouch: true, isMobile: true });

        // Red when the tab panel gets `overflow: visible` (main would scroll or clip, the panel would not scroll by itself), `gestures` leave the root (the drag does nothing),
        // the slide tab loses the accent background, or the timer does not count the clock.
        test(`L20 all 13 slides: layer fits, one-line title and timer row, controls inside the viewport and 44 px, drag, tab Слайд, timer, room beside a remote block [${lang}]`, async ({ page }) => {
          test.setTimeout(WALK_TIMEOUT_MS);
          await stubStack(page);
          await page.clock.install();
          const lecturer = new LecturerGuidePage(page, lang);

          await lecturer.open();

          await expect(lecturer.position()).toHaveText(`1 / ${String(COUNT)}`);
          await touchSwipe(page, '[role="tabpanel"]', 'left');
          await expect(lecturer.position()).toHaveText(`2 / ${String(COUNT)}`);
          await lecturer.prev().click();
          await expect(lecturer.position()).toHaveText(`1 / ${String(COUNT)}`);

          for (let slide = 1; slide <= COUNT; slide += 1) {
            await expect(lecturer.position()).toHaveText(`${String(slide)} / ${String(COUNT)}`);
            await expect(lecturer.notes()).toBeVisible();
            const layer = await lecturer.view().evaluate((view) => ({
              y: view.scrollHeight - view.clientHeight,
              x: view.scrollWidth - view.clientWidth,
              pageY: document.documentElement.scrollHeight - document.documentElement.clientHeight,
            }));
            expect(layer, `slide ${String(slide)}: the layer scrolls or clips`).toEqual({ y: 0, x: 0, pageY: 0 });
            const row = await lecturer.title().evaluate((h1) => {
              const style = getComputedStyle(h1);
              return { lines: h1.getBoundingClientRect().height / Number.parseFloat(style.fontSize), head: h1.parentElement?.getBoundingClientRect().height ?? 0 };
            });
            expect(row.lines, `slide ${String(slide)}: the title is one line`).toBeLessThan(2);
            expect(row.head, `slide ${String(slide)}: the top row is at most 48 px`).toBeLessThanOrEqual(48.5);
            const [readings, start] = [await lecturer.elapsed().boundingBox(), await lecturer.start().boundingBox()];
            expect(readings, 'readings box').not.toBeNull();
            expect(start, 'start box').not.toBeNull();
            if (readings !== null && start !== null) {
              expect(readings.x + readings.width, `slide ${String(slide)}: the timer is one row, readings left of the buttons`).toBeLessThanOrEqual(start.x + 0.5);
              expect(Math.abs(readings.y + readings.height / 2 - (start.y + start.height / 2)), `slide ${String(slide)}: readings and buttons share a row`).toBeLessThanOrEqual(start.height);
            }
            const overflow = await lecturer.panel().evaluate((panel) => getComputedStyle(panel).overflowY);
            expect(['auto', 'scroll'], `slide ${String(slide)}: only the panel scrolls`).toContain(overflow);
            for (const target of [lecturer.timer(), lecturer.tabs(), lecturer.prev(), lecturer.next(), lecturer.exit()]) await expectInside(page, target);
            for (const target of [lecturer.start(), lecturer.tab('notes'), lecturer.tab('slide'), lecturer.prev(), lecturer.next(), lecturer.exit()]) {
              const box = await target.boundingBox();
              expect(box, `slide ${String(slide)}: a control has a box`).not.toBeNull();
              if (box !== null) {
                expect(box.width, `slide ${String(slide)}: control width`).toBeGreaterThanOrEqual(44);
                expect(box.height, `slide ${String(slide)}: control height`).toBeGreaterThanOrEqual(44);
              }
            }
            if (slide < COUNT) await lecturer.next().click();
          }

          await lecturer.open('#1');
          await expect(lecturer.position()).toHaveText(`1 / ${String(COUNT)}`);
          await lecturer.tab('slide').click();
          const slideCard = page.getByTestId('guide-slide');
          await expect(slideCard).toBeVisible();
          const colours = await page.evaluate(() => {
            const card = document.querySelector('[data-testid="guide-slide"]');
            const main = document.querySelector('main');
            return {
              card: card === null ? '' : getComputedStyle(card).backgroundColor,
              body: getComputedStyle(document.body).backgroundColor,
              main: main === null ? '' : getComputedStyle(main).backgroundColor,
            };
          });
          expect(colours.card, 'the slide has a background').not.toBe('rgba(0, 0, 0, 0)');
          expect(colours.card, 'the slide is not on the dark page colour').not.toBe(colours.body);
          expect(colours.card, 'the slide is not on the dark main colour').not.toBe(colours.main);
          await lecturer.tab('notes').click();

          await lecturer.start().click();
          await page.clock.fastForward(5000);
          await expect(lecturer.elapsed()).toContainText('0:05');

          await lecturer.open('#1');
          await expect(lecturer.notes()).toBeVisible();
          // the slot is forced to exactly 125 px (an empty slot is made first), so the measure is the same whatever the slot holds
          await page.evaluate((height) => {
            let slot = document.querySelector<HTMLElement>('[data-testid="guide-remote"]');
            if (slot === null) {
              const tabs = document.querySelector('[role="tablist"]');
              slot = document.createElement('div');
              slot.setAttribute('data-testid', 'guide-remote');
              tabs?.parentElement?.insertBefore(slot, tabs);
            }
            const px = `${String(height)}px`;
            Object.assign(slot.style, { flex: 'none', height: px, minHeight: px, maxHeight: px, overflow: 'hidden' });
          }, REMOTE_BLOCK_PX);
          const panel = await lecturer.panel().boundingBox();
          expect(panel, 'the panel has a box').not.toBeNull();
          expect(panel?.height ?? 0, 'the notes panel beside a 125 px remote block').toBeGreaterThanOrEqual(size.notesMin);
        });
      });
    }
  }
});

test.describe('L21 the guard in a browser', { tag: '@page' }, () => {
  // Red when the route `guide` is moved out of `<Route element={<AdminGate />}>`: the notes would show to a stranger and the login page would not.
  test('L21 with /admin/me answering 401, /admin/guide ends on /admin/login and no note text is visible', async ({ page }) => {
    await stubStack(page, false);
    const lecturer = new LecturerGuidePage(page);

    await lecturer.open();

    await expect(page).toHaveURL(/\/admin\/login/);
    await expect(page.getByRole('heading', { level: 1, name: TEXTS.uk.login })).toBeVisible();
    await expect(lecturer.notes()).toHaveCount(0);
    await expect(lecturer.view()).toHaveCount(0);
    await expect(page.getByText(FIRST_NOTE_UK)).toHaveCount(0);
  });
});

test.describe('L22 the class deck downloads no notes', { tag: '@page' }, () => {
  /** Opens `path` in a new page and returns the URLs of every response and the text of every JavaScript response. */
  async function load(page: Page, path: string, ready: () => Promise<void>): Promise<{ urls: string[]; scripts: string[] }> {
    const urls: string[] = [];
    const bodies: Promise<string>[] = [];
    page.on('response', (response) => {
      urls.push(response.url());
      if (/\.js(\?|$)/.test(new URL(response.url()).pathname)) bodies.push(response.text().catch(() => ''));
    });
    await page.goto(path);
    await ready();
    await page.waitForLoadState('load');
    return { urls, scripts: await Promise.all(bodies) };
  }

  // Red when `LessonGuidePage.tsx` imports `LecturerGuide` (the notes and the admin chunk would load with the class deck) or the scan reads nothing (the second half).
  test('L22 /guide/lesson loads no AdminRoutes chunk and no script with the notes; /admin/guide does', async ({ page, context }) => {
    const deck = await load(page, '/guide/lesson', async () => {
      await expectSlide(page, 'hello');
    });

    expect(deck.scripts.length, 'the class deck loaded scripts').toBeGreaterThan(0);
    expect(deck.urls.filter((url) => url.includes('AdminRoutes-'))).toEqual([]);
    expect(deck.scripts.some((body) => body.includes('guide-notes') || body.includes('guide-lecturer')), 'a script of the class deck holds the notes').toBe(false);

    const other = await context.newPage();
    await stubStack(other);
    const lecturer = await load(other, '/admin/guide', async () => {
      await expect(new LecturerGuidePage(other).notes()).toBeVisible();
    });

    expect(lecturer.urls.filter((url) => url.includes('AdminRoutes-')), 'the admin chunk loaded').not.toEqual([]);
    expect(lecturer.scripts.some((body) => body.includes('guide-notes')), 'a script holds the notes block').toBe(true);
  });
});

test.describe('L23 the two links of the teacher panel', { tag: '@page' }, () => {
  test.use({ viewport: { width: 1280, height: 720 }, hasTouch: false, isMobile: false });


  // Red when `exit` loses `exitTo` in `LessonGuidePage.tsx` (the «Закрити» link leads to / and not to /admin), or a link points elsewhere.
  test('L23 the class link opens /guide/lesson and its exit returns to /admin; the lecturer link opens /admin/guide', async ({ page }) => {
    await stubStack(page);
    const t = TEXTS.uk;

    await page.goto('/admin');
    await page.getByRole('link', { name: t.classDeck }).click();

    await expect(page).toHaveURL(/\/guide\/lesson/);
    await expectSlide(page, 'hello');
    await page.getByRole('link', { name: t.exit }).click();

    await expect(page).toHaveURL(/\/admin$/);
    await page.getByRole('link', { name: t.lecturer }).click();

    await expect(page).toHaveURL(/\/admin\/guide/);
    await expect(new LecturerGuidePage(page).notes()).toBeVisible();
  });
});
