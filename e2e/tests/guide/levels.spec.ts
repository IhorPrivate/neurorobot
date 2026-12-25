import { expect, type Locator, type Page, test } from '@playwright/test';

import { LECTURER_TEXTS, LecturerGuidePage } from '../../pages/LecturerGuidePage';
import { expectDeckFits, WIDE_FONT_CSS } from '../../support/guide';
import { LANGS, withLang, type Lang } from '../../support/language';
import { expectInside, expectMainFits } from '../../support/layout';

/*
 * Feature 30 (guide-levels), rows P01 and P02: the longest note list of the lecturer's view and the two changed points, on the screens they are read from.
 * The teacher's API and socket are stubbed as lesson.spec.ts does. Texts are copied from the dictionaries (this project never imports from frontend/).
 */

const COUNT = 13;
const PHONE = { viewport: { width: 360, height: 640 }, hasTouch: true, isMobile: true };
const PROJECTOR = { viewport: { width: 1024, height: 768 }, hasTouch: false, isMobile: false };
/** The slide `trainer`, the eleventh: the longest note (four `SAY` items). */
const TRAINER_SLIDE = 11;
const SAY_ITEMS = 4;

/** `GUIDE_LESSON_TEXTS.SLIDES.loop.POINTS[0]`. */
const LESSON_POINT: Readonly<Record<Lang, string>> = { uk: 'До 5 рівнів: скільки встигнемо', en: 'Up to 5 levels, as time allows' };
/** `GUIDE_PUPIL_TEXTS.SLIDES.goal.POINTS[0]`. */
const PUPIL_POINT: Readonly<Record<Lang, string>> = { uk: 'До 5 рівнів: скільки встигнемо', en: 'Up to 5 levels, one after another' };

const SESSION_EXPIRES = '2030-01-01T18:00:00Z';

/** Stubs `/api/v1/**` for a logged-in teacher without a session and the admin STOMP socket (as lesson.spec.ts does). */
async function stubStack(page: Page): Promise<void> {
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    const send = (status: number, body: unknown): Promise<void> => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
    if (path.endsWith('/admin/me')) return send(200, { adminId: '11111111-1111-4111-8111-111111111111', username: 'teacher', sessionExpiresAt: SESSION_EXPIRES });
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

/** Sets every text of the page in the wide font and waits until the font is applied. */
async function forceWideFont(page: Page): Promise<void> {
  await page.addStyleTag({ content: WIDE_FONT_CSS });
  await page.evaluate(() => document.fonts.ready.then(() => undefined));
}

/** A width narrower than a point's line and wider than its longest word. */
const SQUEEZED_POINT = '11em';

/** No point of the slide is wider than its own box. */
async function expectNoCutPoint(slide: Locator): Promise<void> {
  const cut = await slide.getByRole('listitem').evaluateAll((items) => items.filter((item) => item.scrollWidth > item.clientWidth).map((item) => item.textContent));
  expect(cut, 'points that are cut').toEqual([]);
}

/** The first point of the slide on screen shows `text`, the deck fits one screen, and no point is cut, even when squeezed. */
async function expectFirstPoint(page: Page, text: string): Promise<void> {
  const slide = page.getByTestId('guide-slide');
  await forceWideFont(page);
  const point = slide.getByRole('listitem').first();
  await expect(point).toHaveText(text);
  await expectDeckFits(page);
  await expectNoCutPoint(slide);
  // at these sizes every point fits one line, so a point that stopped wrapping would look the same: squeeze each one and it has to wrap
  await slide.getByRole('listitem').evaluateAll((items, width) => {
    for (const item of items) (item as HTMLElement).style.width = width;
  }, SQUEEZED_POINT);
  await expectNoCutPoint(slide);
}

test.describe('P01 the longest note list on the smallest phone', { tag: '@page' }, () => {
  test.use(PHONE);

  for (const lang of LANGS) {
    // Red when the notes panel no longer scrolls (`overflow: hidden` on `.panel` of LecturerGuide.module.scss), a `SAY` item of `trainer` is lost, or the view outgrows the phone.
    test(`P01 slide trainer: four items to say, the last one reached by scrolling the panel, main does not scroll, the steps stay on screen [${lang}]`, async ({ page }) => {
      await stubStack(page);
      const lecturer = new LecturerGuidePage(page, lang);

      await lecturer.open(`#${String(TRAINER_SLIDE)}`);
      await expect(lecturer.position()).toHaveText(`${String(TRAINER_SLIDE)} / ${String(COUNT)}`);
      await expect(lecturer.notes()).toBeVisible();
      await forceWideFont(page);
      const say = lecturer.notes().locator('section').filter({ has: page.getByRole('heading', { name: LECTURER_TEXTS[lang].say, exact: true }) });
      await expect(say.getByRole('listitem')).toHaveCount(SAY_ITEMS);

      const facts = await lecturer.panel().evaluate((panel) => {
        // the panel's own scroll, to its end; then the last item of the note has to be in sight
        panel.scrollTop = panel.scrollHeight;
        const overflowY = getComputedStyle(panel).overflowY;
        const box = panel.getBoundingClientRect();
        const last = [...panel.querySelectorAll('li')].at(-1)?.getBoundingClientRect();
        return {
          overflowY,
          lastInside: last !== undefined && last.top >= box.top - 0.5 && last.bottom <= box.bottom + 0.5,
        };
      });
      expect(['auto', 'scroll'], 'the panel scrolls for the lecturer').toContain(facts.overflowY);
      expect(facts.lastInside, 'the last item lies inside the panel after the scroll').toBe(true);
      await expectMainFits(page);
      await expectInside(page, lecturer.prev());
      await expectInside(page, lecturer.next());
    });
  }
});

test.describe('P02 the changed point of the class deck on a projector', { tag: '@page' }, () => {
  test.use(PROJECTOR);

  for (const lang of LANGS) {
    // Red when the first point of `loop` is not the new text, is cut or pushes the slide off the screen in a wide font (`white-space: nowrap` on `.point`).
    test(`P02 /guide/lesson#3: the first point shows the text, is not cut and the deck fits [${lang}]`, async ({ page }) => {
      await page.goto(`${withLang('/guide/lesson', lang)}#3`);
      await expect(page.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', 'loop');
      await expectFirstPoint(page, LESSON_POINT[lang]);
    });
  }
});

test.describe("P02 the changed point of the pupil's guide on a phone", { tag: '@page' }, () => {
  test.use(PHONE);

  for (const lang of LANGS) {
    // Red when the first point of `goal` is not the new text, is cut or pushes the slide off the screen in a wide font (`white-space: nowrap` on `.point`).
    test(`P02 /guide#1: the first point shows the text, is not cut and the deck fits [${lang}]`, async ({ page }) => {
      await page.goto(`${withLang('/guide', lang)}#1`);
      await expect(page.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', 'goal');
      await expectFirstPoint(page, PUPIL_POINT[lang]);
    });
  }
});
