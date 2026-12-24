import { expect, type Page, test } from '@playwright/test';

import { GuidePage } from '../../pages/GuidePage';
import { GuideRemotePanel } from '../../pages/GuideRemotePanel';
import { FIRST_NOTE_UK, LECTURER_TEXTS, LecturerGuidePage } from '../../pages/LecturerGuidePage';
import { expectDeckFits, expectTargets, touchSwipe } from '../../support/guide';
import { LANGS, withLang, type Lang } from '../../support/language';

/*
 * Rows L17 to L23 and L31 to L37 of the feature 23 test plan: the class deck `/guide/lesson` at projector and phone sizes, its keys and widgets, the lecturer's
 * phone view `/admin/guide` with the teacher stubbed, the guard, the chunk that holds the notes and the two links of the teacher's panel.
 * Layout needs a real browser. The teacher's API and socket are stubbed as e2e/tests/admin/fit.spec.ts does. Texts are copied from the dictionaries.
 */

/** The ids of the 13 slides of the class deck, in order (`data-slide-id`). */
const SLIDE_IDS = ['hello', 'join', 'loop', 'sensors', 'network', 'weights', 'architect', 'run', 'score', 'training', 'trainer', 'rating', 'go'] as const;
const COUNT = SLIDE_IDS.length;
/**
 * A walk over 13 slides: one wait for the slide, the deck check of `expectDeckFits`, one `evaluate` for the boxes and one key per slide. Measured at
 * 13 to 16 s at a projector and 18 to 24 s on a phone (at most 11 s with the machine to itself) (its targets are read too) with two workers (the entrance animation of a slide, 0.3 s, is waited
 * for in every check); the budget is 2.5 times the longest.
 */
const WALK_TIMEOUT_MS = 60_000;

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
  uk: { sensor: 'Стіна попереду', more: 'Більше зіткнень', train: 'Почати навчання', classDeck: 'Презентація для класу', lecturer: 'Нотатки лектора', exit: 'Закрити', login: 'Вхід для вчителя' },
  en: { sensor: 'Wall ahead', more: 'More collisions', train: 'Start training', classDeck: 'Class presentation', lecturer: 'Lecturer notes', exit: 'Close', login: 'Teacher login' },
};

/** `GUIDE_TEXTS.DECK.POSITION` of both languages: the text the layer's live region starts with. */
const POSITION: Readonly<Record<Lang, (slide: number, count: number) => string>> = {
  uk: (slide, count) => `Слайд ${String(slide)} з ${String(count)}`,
  en: (slide, count) => `Slide ${String(slide)} of ${String(count)}`,
};

/** A font wider than the ones of this machine and of the CI runner: every text of the page is set in it (L36). */
const WIDE_FONT_CSS = '* { font-family: "DejaVu Sans" !important }';

/**
 * The font a title is measured in for a cut: about as wide as a phone's own. Pinned, because the default font of a machine (the CI runner's) may be as wide
 * as "DejaVu Sans", in which a cut title is accepted. Playwright installs it with the browser.
 */
const TITLE_FONT = '"Liberation Sans", Roboto, Arial, sans-serif';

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

/** The live session of {@link stubLiveSession}. */
const SESSION = {
  id: '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e91',
  code: 'ABC234',
  status: 'LOBBY',
  stage: 1,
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
  serverTime: '2030-01-01T09:00:00Z',
};
const PROBLEM_500 = { type: 'urn:neurorobot:problem:internal-error', title: 'INTERNAL_ERROR', status: 500, code: 'INTERNAL_ERROR' };

/** On top of {@link stubStack}: the teacher has a session in the lobby, its projector shows no deck and every command to it answers 500. */
async function stubLiveSession(page: Page): Promise<void> {
  await page.route('**/api/v1/admin/sessions', (route) =>
    route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ items: [{ session: SESSION, worldTitle: 'NeuroRobot', createdAt: '2030-01-01T08:00:00Z' }] }) }),
  );
  await page.route('**/api/v1/**/presentation', (route) =>
    route.request().method() === 'GET'
      ? route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ slideIndex: null, version: 1 }) })
      : route.fulfill({ status: 500, contentType: 'application/problem+json', body: JSON.stringify(PROBLEM_500) }),
  );
}

/** Waits for the slide of the deck by its id. */
async function expectSlide(page: Page, id: string): Promise<void> {
  await expect(page.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', id);
}

/** The top row of the lecturer's view is 44 px (the exit's target) and at most 56 px; the title takes two lines at most; a target is 44 px. */
const MAX_HEAD_PX = 56;
const MAX_TITLE_LINES = 2;
/** Rounding of a title's height; one more line would hide 20 px. */
const MAX_TITLE_CUT_PX = 1;
const MIN_TARGET_PX = 44;
const FIVE_SECONDS_MS = 5000;
const TEN_MINUTES_MS = 600_000;
/** The page clock is paused this far ahead of its own reading. */
const PAUSE_AHEAD_MS = 1000;

/**
 * Pauses the page clock (installed before the load) just ahead of its own reading: no timer of the page fires until `runFor` or `fastForward`, so
 * the timer's reading depends on nothing but the calls of the test.
 */
async function pauseClock(page: Page): Promise<void> {
  const now = await page.evaluate(() => Date.now());
  await page.clock.pauseAt(now + PAUSE_AHEAD_MS);
}

/** A box in CSS pixels. */
interface Box {
  x: number;
  y: number;
  width: number;
  height: number;
}

/** What one `evaluate` reads from the class deck: the boxes of the title and the visual, the title's `font-size` and the texts of the drawings that leave their drawing. */
interface DeckFacts {
  title: Box | null;
  visual: Box | null;
  titleFontSize: number;
  strayText: string[];
}

/** The facts of the slide on screen, in one browser call (the entrance animation has to be over: `expectDeckFits` waits for it). */
async function deckFacts(page: Page): Promise<DeckFacts> {
  return page.evaluate(() => {
    const box = (element: Element | null): Box | null => {
      if (element === null) return null;
      const { x, y, width, height } = element.getBoundingClientRect();
      return { x, y, width, height };
    };
    const title = document.querySelector('h1');
    // a drawing is an inline SVG that clips at its own box: a text whose box leaves it sideways is cut (the CI runner's wider font did that to the podium and the strategies);
    // up and down the box of a text is its line box, a little taller than its letters, so only the sides are measured
    const strayText = [...document.querySelectorAll('[data-testid="guide-slide"] svg')].flatMap((svg) => {
      const frame = svg.getBoundingClientRect();
      return [...svg.querySelectorAll('text')]
        .filter((text) => {
          const at = text.getBoundingClientRect();
          return at.left < frame.left - 0.5 || at.right > frame.right + 0.5;
        })
        .map((text) => text.textContent);
    });
    return {
      title: box(title),
      visual: box(document.querySelector('[data-testid="guide-visual"]')),
      titleFontSize: title === null ? Number.NaN : Number.parseFloat(getComputedStyle(title).fontSize),
      strayText,
    };
  });
}

/**
 * Walks the 13 slides of `/guide/lesson` with the right arrow: on each one waits for it, checks that it fits (and, on a phone, its targets), reads the facts once and
 * hands them to `check`. The key and not a click: the click waits for the moving button, and «Далі» is proved by L08 and L19.
 */
async function walkClassDeck(page: Page, targets: boolean, check: (id: string, facts: DeckFacts) => void): Promise<void> {
  for (const [index, id] of SLIDE_IDS.entries()) {
    await expectSlide(page, id);
    await expectDeckFits(page);
    if (targets) await expectTargets(page);
    const facts = await deckFacts(page);
    expect(facts.strayText, `${id}: a text of the drawing leaves its drawing`).toEqual([]);
    check(id, facts);
    if (index < COUNT - 1) await page.keyboard.press('ArrowRight');
  }
}

/** Sets every text of the page in the wide font and waits until the font is applied. */
async function forceWideFont(page: Page): Promise<void> {
  await page.addStyleTag({ content: WIDE_FONT_CSS });
  await page.evaluate(() => document.fonts.ready.then(() => undefined));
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

          await walkClassDeck(page, false, (id, { title, visual, titleFontSize }) => {
            expect(title, `${id} title box`).not.toBeNull();
            expect(visual, `${id} visual box`).not.toBeNull();
            if (title !== null && visual !== null) expect(visual.x, `${id}: the visual is right of the title`).toBeGreaterThanOrEqual(title.x + title.width - 0.5);
            expect(titleFontSize, `${id} title font size`).toBeCloseTo(2.5 * unit, 1);
          });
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

          await walkClassDeck(page, true, (id, { title, visual }) => {
            expect(title, `${id} title box`).not.toBeNull();
            expect(visual, `${id} visual box`).not.toBeNull();
            if (title !== null && visual !== null) expect(visual.y, `${id}: one column, the visual is under the title`).toBeGreaterThanOrEqual(title.y + title.height - 0.5);
          });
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

/** A box, or `null` when the element is not found (a control: not found exactly once). */
type Rect = Box | null;

/** What one `evaluate` reads from the lecturer's view on one slide. */
interface LecturerFacts {
  layer: { y: number; x: number; pageY: number };
  /** `cut`: what the two-line clamp hides of the title, in px, in the pinned font. */
  title: { lines: number; head: number; cut: number };
  overflowY: string;
  readings: Rect;
  inside: Record<'timer' | 'tabs', Rect>;
  targets: Record<'start' | 'reset' | 'tabNotes' | 'tabSlide' | 'prev' | 'next' | 'exit', Rect>;
}

/** The layer, the title row, the timer row and the boxes of every control of the view, in one browser call. */
async function lecturerFacts(page: Page, lang: Lang): Promise<LecturerFacts> {
  const t = LECTURER_TEXTS[lang];
  const names = { start: t.start, reset: t.reset, tabNotes: t.tabNotes, tabSlide: t.tabSlide, prev: t.prev, next: t.next, exit: t.exit };
  return page.evaluate(({ labels, titleFont }) => {
    const rect = (element: Element | null): Box | null => {
      if (element === null) return null;
      const { x, y, width, height } = element.getBoundingClientRect();
      return { x, y, width, height };
    };
    /** The one button or link whose text, without the arrows, is `name`. */
    const control = (name: string, selector: string): Box | null => {
      const found = [...document.querySelectorAll(selector)].filter((element) => element.textContent.replace(/[←→]/g, '').trim() === name);
      return found.length === 1 ? rect(found[0] ?? null) : null;
    };
    const view = document.querySelector('[data-testid="guide-lecturer"]');
    const h1 = document.querySelector('h1');
    const panel = document.querySelector('[role="tabpanel"]');
    const root = document.documentElement;
    const lineHeight = h1 === null ? Number.NaN : Number.parseFloat(getComputedStyle(h1).lineHeight);
    // read and put back inside this one call: nothing of the pinned font is ever painted
    let cut = Number.NaN;
    if (h1 !== null) {
      h1.style.fontFamily = titleFont;
      cut = h1.scrollHeight - h1.clientHeight;
      h1.style.removeProperty('font-family');
    }
    return {
      layer: {
        y: view === null ? -1 : view.scrollHeight - view.clientHeight,
        x: view === null ? -1 : view.scrollWidth - view.clientWidth,
        pageY: root.scrollHeight - root.clientHeight,
      },
      title: {
        lines: h1 === null ? Number.NaN : h1.getBoundingClientRect().height / lineHeight,
        head: h1?.parentElement?.getBoundingClientRect().height ?? Number.NaN,
        cut,
      },
      overflowY: panel === null ? '' : getComputedStyle(panel).overflowY,
      readings: rect(document.querySelector('[data-testid="guide-timer-elapsed"]')),
      inside: {
        timer: rect(document.querySelector('[role="timer"]')),
        tabs: rect(document.querySelector('[role="tablist"]')),
      },
      targets: {
        start: control(labels.start, 'button'),
        reset: control(labels.reset, 'button'),
        tabNotes: control(labels.tabNotes, '[role="tab"]'),
        tabSlide: control(labels.tabSlide, '[role="tab"]'),
        prev: control(labels.prev, 'button'),
        next: control(labels.next, 'button'),
        exit: control(labels.exit, 'a'),
      },
    };
  }, { labels: names, titleFont: TITLE_FONT });
}

/** A box lies inside the viewport (the check of `expectInside`, on a box that is already read). */
function expectBoxInside(box: Box, viewport: { width: number; height: number }, what: string): void {
  expect(box.x, `${what}: left`).toBeGreaterThanOrEqual(-0.5);
  expect(box.y, `${what}: top`).toBeGreaterThanOrEqual(-0.5);
  expect(box.x + box.width, `${what}: right`).toBeLessThanOrEqual(viewport.width + 0.5);
  expect(box.y + box.height, `${what}: bottom`).toBeLessThanOrEqual(viewport.height + 0.5);
}

/**
 * Walks the 13 slides of the lecturer's view with «Далі»: the layer fits, the title and the top row, the timer row, every control inside the viewport and at least 44 px.
 * With `wholeTitle` no title is cut by its two-line clamp.
 */
async function walkLecturer(page: Page, lecturer: LecturerGuidePage, lang: Lang, viewport: { width: number; height: number }, wholeTitle: boolean): Promise<void> {
      for (let slide = 1; slide <= COUNT; slide += 1) {
        await expect(lecturer.position()).toHaveText(`${String(slide)} / ${String(COUNT)}`);
        await expect(lecturer.notes()).toBeVisible();
        const facts = await lecturerFacts(page, lang);
        const at = `slide ${String(slide)}`;
        expect(facts.layer, `${at}: the layer scrolls or clips`).toEqual({ y: 0, x: 0, pageY: 0 });
        expect(Math.round(facts.title.lines), `${at}: the title takes two lines at most`).toBeLessThanOrEqual(MAX_TITLE_LINES);
        if (wholeTitle) expect(facts.title.cut, `${at}: the title is not cut`).toBeLessThanOrEqual(MAX_TITLE_CUT_PX);
        expect(facts.title.head, `${at}: the top row is at most 56 px`).toBeLessThanOrEqual(MAX_HEAD_PX + 0.5);
        expect(['auto', 'scroll'], `${at}: only the panel scrolls`).toContain(facts.overflowY);
        const { readings, targets } = facts;
        expect(readings, `${at}: readings box`).not.toBeNull();
        expect(targets.start, `${at}: start box`).not.toBeNull();
        if (readings !== null && targets.start !== null) {
          expect(readings.x + readings.width, `${at}: the timer is one row, readings left of the buttons`).toBeLessThanOrEqual(targets.start.x + 0.5);
          expect(Math.abs(readings.y + readings.height / 2 - (targets.start.y + targets.start.height / 2)), `${at}: readings and buttons share a row`).toBeLessThanOrEqual(targets.start.height);
        }
        for (const [name, box] of Object.entries(facts.inside)) {
          expect(box, `${at}: ${name} is found`).not.toBeNull();
          if (box !== null) expectBoxInside(box, viewport, `${at}: ${name}`);
        }
        for (const [name, box] of Object.entries(targets)) {
          expect(box, `${at}: control ${name} is found once`).not.toBeNull();
          if (box === null) continue;
          expectBoxInside(box, viewport, `${at}: ${name}`);
          expect(box.width, `${at}: ${name} width`).toBeGreaterThanOrEqual(MIN_TARGET_PX);
          expect(box.height, `${at}: ${name} height`).toBeGreaterThanOrEqual(MIN_TARGET_PX);
        }
        if (slide < COUNT) await lecturer.next().click();
      }
}

test.describe('L20 the lecturer view on a phone', { tag: '@page' }, () => {

  for (const size of PHONES) {
    for (const lang of LANGS) {
      test.describe(`${String(size.width)}x${String(size.height)}`, () => {
        test.use({ viewport: { width: size.width, height: size.height }, hasTouch: true, isMobile: true });

        // Red when the tab panel gets `overflow: visible` (main would scroll or clip, the panel would not scroll by itself), `gestures` leave the root (the drag does nothing),
        // the slide tab loses the accent background, a title is cut by its clamp or the top row passes 56 px, a control (the reset too) falls under 44 px, the timer does not
        // count the (paused) page clock, or the real remote block passes the 125 px the notes budget counts on.
        test(`L20 all 13 slides: layer fits, title in two lines at most and top row of 56 px, timer row, controls inside the viewport and 44 px, drag, tab Слайд, timer, room beside a remote block [${lang}]`, async ({ page }) => {
          test.setTimeout(WALK_TIMEOUT_MS);
          await stubStack(page);
          await page.clock.install();
          const lecturer = new LecturerGuidePage(page, lang);
          const viewport = { width: size.width, height: size.height };

          await lecturer.open();

          await expect(lecturer.position()).toHaveText(`1 / ${String(COUNT)}`);
          await touchSwipe(page, '[role="tabpanel"]', 'left');
          await expect(lecturer.position()).toHaveText(`2 / ${String(COUNT)}`);
          await lecturer.prev().click();
          await expect(lecturer.position()).toHaveText(`1 / ${String(COUNT)}`);

          await walkLecturer(page, lecturer, lang, viewport, true);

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

          // the real block of the `remote` slot (feature 24) is read before anything is forced: it has to fit the 125 px that the room of the notes is measured with
          await lecturer.open('#1');
          await expect(lecturer.notes()).toBeVisible();
          const real = await page.evaluate(() => {
            const slot = document.querySelector<HTMLElement>('[data-testid="guide-remote"]');
            return slot === null ? null : { box: slot.getBoundingClientRect().height, content: slot.scrollHeight };
          });
          if (real !== null) {
            expect(real.content, 'the real content of the remote slot is at most 125 px high').toBeLessThanOrEqual(REMOTE_BLOCK_PX);
            expect(real.box, 'the remote slot is at most 125 px high').toBeLessThanOrEqual(REMOTE_BLOCK_PX);
          }
          // then the slot is forced to exactly 125 px (an empty slot is made first when the page has none), so the measure is the same whatever the slot holds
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

          // the timer follows the page clock and only it: paused, then five seconds run
          await lecturer.open('#1');
          await expect(lecturer.notes()).toBeVisible();
          await pauseClock(page);
          await lecturer.start().click();
          await page.clock.runFor(FIVE_SECONDS_MS);
          await expect(lecturer.elapsed()).toContainText('0:05');
        });
      });
    }
  }

  test.describe('360x640 with a failed command', () => {
    const [size] = PHONES;
    test.use({ viewport: { width: size.width, height: size.height }, hasTouch: true, isMobile: true });

    for (const lang of LANGS) {
      // Red when the remote block in its tallest state (a live session, a failed command: status, button, error line, retry) leaves the notes less than their minimum,
      // for example with a taller error row or button. Nothing is forced: the block is the page's own.
      test(`L20 beside the real remote block after a failed command the notes keep their room [${lang}]`, async ({ page }) => {
        await stubStack(page);
        await stubLiveSession(page);
        const lecturer = new LecturerGuidePage(page, lang);
        const remote = new GuideRemotePanel(page);

        await lecturer.open();
        await expect(remote.panel()).toHaveAttribute('data-state', 'off');
        await remote.toggle().click();

        await expect(remote.panel().getByRole('alert')).toBeVisible();
        await expect(remote.panel().getByTestId('guide-remote-retry')).toBeVisible();
        await expect(remote.status()).toBeVisible();
        await expect(remote.toggle()).toBeVisible();
        await expect(lecturer.notes()).toBeVisible();
        const panel = await lecturer.panel().boundingBox();
        expect(panel?.height ?? 0, 'the notes panel beside the failed remote block').toBeGreaterThanOrEqual(size.notesMin);
        const { layer } = await lecturerFacts(page, lang);
        expect(layer, 'the layer scrolls or clips').toEqual({ y: 0, x: 0, pageY: 0 });
      });
    }
  });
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

test.describe('L31 the timer readings at ten minutes', { tag: '@page' }, () => {
  test.use({ viewport: { width: 360, height: 640 }, hasTouch: true, isMobile: true });

  for (const lang of LANGS) {
    // Red when a reading is cut by its ellipsis from `10:00` because its type stops scaling with the room and is a fixed 1rem: `scrollWidth` passes `clientWidth`.
    // Only the narrow phone with the wide font: a narrower font or a wider phone has room even for the fixed size, so a case there could not fail.
    test(`L31 at 10:00 neither reading is cut with every text in a wide font [${lang}]`, async ({ page }) => {
      await stubStack(page);
      await page.clock.install();
      const lecturer = new LecturerGuidePage(page, lang);

      await lecturer.open();
      await forceWideFont(page);
      await expect(lecturer.notes()).toBeVisible();
      await pauseClock(page);
      await lecturer.start().click();
      await page.clock.fastForward(TEN_MINUTES_MS);

      await expect(lecturer.elapsed()).toContainText('10:00');
      await expect(lecturer.slideTime()).toContainText('10:00');
      for (const reading of [lecturer.elapsed(), lecturer.slideTime()]) {
        const over = await reading.evaluate((element) => ({ x: element.scrollWidth - element.clientWidth }));
        expect(over, 'a reading is cut').toEqual({ x: 0 });
      }
    });
  }
});

test.describe('L37 the lecturer view with a wider font', { tag: '@page' }, () => {
  test.use({ viewport: { width: 360, height: 640 }, hasTouch: true, isMobile: true });

  for (const lang of LANGS) {
    // Red when a control, the timer row or the top row fits only in this machine's font: with every text in a wide font the top row passes 56 px,
    // the timer is no longer one row or a control leaves the viewport. A title that needs a third line is cut with an ellipsis here, by decision (the whole title is on
    // the tab «Слайд»), so this row does not look for it.
    test(`L37 all 13 slides: layer, top row, timer row and controls hold with every text in a wide font [${lang}]`, async ({ page }) => {
      test.setTimeout(WALK_TIMEOUT_MS);
      await stubStack(page);
      const lecturer = new LecturerGuidePage(page, lang);

      await lecturer.open();
      await forceWideFont(page);
      await walkLecturer(page, lecturer, lang, { width: 360, height: 640 }, false);

      await expect(lecturer.position()).toHaveText(`${String(COUNT)} / ${String(COUNT)}`);
    });
  }
});

test.describe('L33 the panel starts at its top', { tag: '@page' }, () => {
  test.use({ viewport: { width: 360, height: 640 }, hasTouch: true, isMobile: true });

  // Red when the panel keeps its `scrollTop` for the next slide or the other tab (no `key`, no reset in the hook): the next note opens in the middle, the next slide without its title.
  test('L33 after a scroll, «Далі» and a tab switch show the panel at its top', async ({ page }) => {
    await stubStack(page);
    const lecturer = new LecturerGuidePage(page);
    const scrollTop = (): Promise<number> => lecturer.panel().evaluate((panel) => panel.scrollTop);
    /** Scrolls the panel to its bottom; the panel has to be taller than its box, or the row proves nothing. */
    const scrollDown = async (what: string): Promise<void> => {
      const room = await lecturer.panel().evaluate((panel) => {
        panel.scrollTop = panel.scrollHeight;
        return { over: panel.scrollHeight - panel.clientHeight, top: panel.scrollTop };
      });
      expect(room.over, `${what}: the panel is taller than its box`).toBeGreaterThan(0);
      expect(room.top, `${what}: the panel scrolled`).toBeGreaterThan(0);
    };

    await lecturer.open(`#${String(SLIDE_IDS.indexOf('architect') + 1)}`);
    await expect(lecturer.notes()).toBeVisible();
    await scrollDown('the notes of architect');
    await lecturer.next().click();
    await expect(lecturer.position()).toHaveText(`${String(SLIDE_IDS.indexOf('architect') + 2)} / ${String(COUNT)}`);
    expect(await scrollTop(), 'after «Далі» on the notes').toBe(0);

    await scrollDown('the notes of run');
    await lecturer.tab('slide').click();
    await expect(page.getByTestId('guide-slide')).toBeVisible();
    expect(await scrollTop(), 'after the tab «Слайд»').toBe(0);

    await scrollDown('the slide of run');
    await lecturer.next().click();
    await expect(lecturer.position()).toHaveText(`${String(SLIDE_IDS.indexOf('architect') + 3)} / ${String(COUNT)}`);
    expect(await scrollTop(), 'after «Далі» on the slide tab').toBe(0);

    await scrollDown('the slide of score');
    await lecturer.tab('notes').click();
    await expect(lecturer.notes()).toBeVisible();
    expect(await scrollTop(), 'after the tab «Нотатки»').toBe(0);
  });
});

test.describe('L34 the keys of the tablist', { tag: '@page' }, () => {
  test.use({ viewport: { width: 390, height: 844 }, hasTouch: true, isMobile: true });

  // Red when ArrowLeft / ArrowRight, Home or End in the tablist also turn the deck (the hash changes), when the arrows do not wrap, do not move the focus, or when elsewhere they stop stepping the deck.
  test('L34 in the tablist ArrowLeft and ArrowRight switch the tabs with wrap, Home and End take the first and the last, and the hash stays; elsewhere they step the deck', async ({ page }) => {
    await stubStack(page);
    const lecturer = new LecturerGuidePage(page);

    await lecturer.open('#3');
    await expect(lecturer.position()).toHaveText(`3 / ${String(COUNT)}`);
    await lecturer.tab('notes').focus();

    await page.keyboard.press('ArrowRight');
    await expect(lecturer.tab('slide')).toHaveAttribute('aria-selected', 'true');
    await expect(lecturer.tab('slide')).toBeFocused();
    await page.keyboard.press('ArrowRight');
    await expect(lecturer.tab('notes'), 'ArrowRight wraps to the first tab').toHaveAttribute('aria-selected', 'true');
    await expect(lecturer.tab('notes')).toBeFocused();
    await page.keyboard.press('ArrowLeft');
    await expect(lecturer.tab('slide'), 'ArrowLeft wraps to the last tab').toHaveAttribute('aria-selected', 'true');
    await expect(lecturer.tab('slide')).toBeFocused();
    await expect(lecturer.position(), 'the tab keys never turn the deck').toHaveText(`3 / ${String(COUNT)}`);
    await expect(page).toHaveURL(/#3$/);

    await page.keyboard.press('Home');
    await expect(lecturer.tab('notes'), 'Home selects the first tab').toHaveAttribute('aria-selected', 'true');
    await expect(lecturer.tab('notes')).toBeFocused();
    await expect(page, 'Home of the tablist keeps the hash').toHaveURL(/#3$/);
    await page.keyboard.press('End');
    await expect(lecturer.tab('slide'), 'End selects the last tab').toHaveAttribute('aria-selected', 'true');
    await expect(lecturer.tab('slide')).toBeFocused();
    await expect(page, 'End of the tablist keeps the hash').toHaveURL(/#3$/);
    await expect(lecturer.position()).toHaveText(`3 / ${String(COUNT)}`);

    await lecturer.exit().focus();
    await page.keyboard.press('ArrowRight');
    await expect(lecturer.position(), 'elsewhere the arrows step the deck').toHaveText(`4 / ${String(COUNT)}`);
    await expect(page).toHaveURL(/#4$/);
  });
});

test.describe('L35 one heading and one announcement', { tag: '@page' }, () => {
  test.use({ viewport: { width: 390, height: 844 }, hasTouch: true, isMobile: true });

  for (const lang of LANGS) {
    // Red when the layer's title stays in the accessibility tree on the tab «Слайд» (two level-1 headings), the position is read out (`aria-label`), or the live region is missing or doubled.
    test(`L35 on the tab «Слайд» one accessible h1 and one live region with the number and the title [${lang}]`, async ({ page }) => {
      await stubStack(page);
      const lecturer = new LecturerGuidePage(page, lang);

      await lecturer.open('#2');
      await expect(lecturer.notes()).toBeVisible();
      const title = (await lecturer.title().textContent()) ?? '';
      expect(title, 'the title is read').not.toBe('');
      await expect(lecturer.position()).toHaveAttribute('aria-hidden', 'true');
      await expect(lecturer.position()).not.toHaveAttribute('aria-label');

      await lecturer.tab('slide').click();
      await expect(page.getByTestId('guide-slide')).toBeVisible();

      await expect(page.getByRole('heading', { level: 1 }), 'one level-1 heading in the accessibility tree').toHaveCount(1);
      await expect(page.getByRole('heading', { level: 1 })).toHaveText(title);
      await expect(page.getByTestId('guide-announce')).toHaveCount(1);
      await expect(page.getByTestId('guide-announce')).toHaveAttribute('role', 'status');
      await expect(page.getByTestId('guide-announce')).toHaveText(`${POSITION[lang](2, COUNT)}. ${title}`);
    });
  }
});

test.describe('L36 the class deck with a wider font', { tag: '@page' }, () => {
  const SIZES = [
    { width: 360, height: 640, phone: true },
    { width: 390, height: 844, phone: true },
    { width: 1024, height: 768, phone: false },
  ] as const;

  for (const size of SIZES) {
    for (const lang of LANGS) {
      test.describe(`${String(size.width)}x${String(size.height)}`, () => {
        test.use({ viewport: { width: size.width, height: size.height }, hasTouch: size.phone, isMobile: size.phone });

        // Red when a drawing's text leaves the slide with a wider font (the SVG text of `GuideArt.tsx` without its fit) or any slide scrolls, clips or overflows in "DejaVu Sans".
        test(`L36 all 13 slides fit with every text in a wide font [${lang}]`, async ({ page }) => {
          test.setTimeout(WALK_TIMEOUT_MS);
          const guide = new GuidePage(page);

          await guide.open(withLang('/guide/lesson', lang));
          await forceWideFont(page);

          await walkClassDeck(page, size.phone, () => undefined);

          await expect(page.getByTestId('guide-slide'), 'the walk ended on the last slide').toHaveAttribute('data-slide-id', SLIDE_IDS.at(-1) ?? '');
        });
      });
    }
  }
});
