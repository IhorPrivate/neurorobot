import { expect, type Locator, type Page, test } from '@playwright/test';

import { GuidePage } from '../../pages/GuidePage';
import { expectDeckFits as expectSharedDeckFits, expectTargets, touchSwipe } from '../../support/guide';

/*
 * Feature 22: the pupil's guide `/guide` in a browser, at phone sizes, no backend (`vite preview`). Rows P13-P20 of
 * plans/feature-22-guide-pupil/test-plan.md. The texts are copied from frontend/src/constants/texts/{uk,en}/{guidePupilTexts,guideTexts,playerTexts}.ts
 * (this project never imports from frontend/). The deck helpers are those of feature 21 (`pages/GuidePage.ts`, `support/guide.ts`).
 */

type Lang = 'uk' | 'en';
const LANGS: readonly Lang[] = ['uk', 'en'];
const IDS = ['goal', 'sensors', 'architect', 'trainer', 'score', 'start'] as const;
const COUNT = IDS.length;
const SIZES = [
  { width: 360, height: 640 },
  { width: 390, height: 844 },
] as const;
/** The smallest touch target, in CSS px. */
const TARGET = 44;

const TEXTS = {
  uk: {
    titles: ['Навчи робота їхати самому', 'Робот бачить датчиками', 'Рівень 1: Архітектор', 'Рівень 2: Тренер', 'З чого складаються бали', 'Помилки — це нормально'],
    exit: 'Закрити',
    finish: 'До гри!',
    label: 'Як проходити гру',
    guideLink: 'Як грати',
    next: 'Далі',
    prev: 'Назад',
    wall: 'Стіна попереду',
    forward: 'Робот обере: Вперед',
    left: 'Робот обере: Ліворуч',
    moreCollisions: 'Більше: Зіткнення',
    joinCode: 'Код заняття',
    switchTo: 'English',
  },
  en: {
    titles: ['Teach the robot to drive itself', 'The robot sees with sensors', 'Level 1: Architect', 'Level 2: Trainer', 'What the score is made of', 'Mistakes are normal'],
    exit: 'Close',
    finish: 'Play!',
    label: 'How to play the game',
    guideLink: 'How to play',
    next: 'Next',
    prev: 'Back',
    wall: 'Wall ahead',
    forward: 'The robot will choose: Forward',
    left: 'The robot will choose: Left',
    moreCollisions: 'More: Collisions',
    joinCode: 'Lesson code',
    switchTo: 'English',
  },
} as const;

/** Title of slide `index` (0-based) in `lang`. */
const title = (lang: Lang, index: number): string => TEXTS[lang].titles[index] ?? '';

const JOIN_URL = '/player/join?code=ABCD23';

const slide = (page: Page): Locator => page.getByTestId('guide-slide');
const position = (page: Page): Locator => page.getByTestId('guide-position');
/** The two bottom buttons: «Назад» and «Далі» (or the finish link). */
const bottom = (page: Page): Locator => page.getByRole('navigation').locator('button, a');
const nextTarget = (page: Page, lang: Lang): Locator => page.getByRole('button', { name: new RegExp(TEXTS[lang].next) });

/** The path with `lang` set (the default language is Ukrainian and keeps the plain path). */
function guideUrl(lang: Lang, hash = ''): string {
  return `/guide${lang === 'en' ? '?lang=en' : ''}${hash}`;
}

/** Waits until the deck shows the slide `index` (0-based), by its `data-slide-id`. */
async function expectSlide(page: Page, index: number): Promise<void> {
  await expect(slide(page)).toHaveAttribute('data-slide-id', IDS[index] ?? '');
  await expect(position(page)).toHaveText(`${String(index + 1)} / ${String(COUNT)}`);
}

/** Waits until the finite animations of the page (the slide's entrance) have ended, so that a transform in flight is not measured as an overflow. */
async function settle(page: Page): Promise<void> {
  await page.evaluate(async () => {
    const finite = document.getAnimations().filter((animation) => animation.effect?.getComputedTiming().iterations !== Infinity);
    await Promise.all(finite.map((animation) => animation.finished.catch(() => undefined)));
  });
}

/** The shared `expectDeckFits` after the entrance animation of the slide has ended (a transform in flight would show as a 2 px overflow at 390x844). */
async function expectDeckFits(page: Page): Promise<void> {
  await expect(slide(page)).toBeVisible();
  await settle(page);
  await expectSharedDeckFits(page);
}

/** The page does not scroll sideways. */
async function expectNoSideScroll(page: Page): Promise<void> {
  const over = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect(over, 'horizontal overflow of the page in pixels').toBeLessThanOrEqual(0);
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
      for (const lang of LANGS) {
        await page.goto(guideUrl(lang));
        for (let index = 0; index < COUNT; index += 1) {
          await test.step(`${lang} slide ${String(index + 1)}`, async () => {
            await expectSlide(page, index);
            await expect(page.getByRole('heading', { level: 1 })).toHaveText(title(lang, index));
            await expectDeckFits(page);
            await expectTargets(page);
            if (index < COUNT - 1) await nextTarget(page, lang).tap();
          });
        }
      }
    });
  });
}

test.describe("pupil's guide, gestures and widgets at 360x640", { tag: '@page' }, () => {
  test.use({ viewport: SIZES[0], hasTouch: true, isMobile: true });

  // Red when `.stage` loses `touch-action: pan-y` (the browser claims the touch), the signs in `swipeStep` are swapped, a swipe that starts on a widget control moves the slide, or the tap zones are swapped.
  test('P14 a real touch swipe left on the title goes on and sets #2, right goes back, one that starts on a widget control moves nothing, a drag down does nothing; the right half of the bottom bar goes on, the left half back', async ({ page }) => {
    const guide = new GuidePage(page);
    await guide.open('/guide#1');
    await expectSlide(page, 0);

    await touchSwipe(page, 'h1', 'left');
    await expect(page).toHaveURL(/#2$/);
    await expectSlide(page, 1);
    await touchSwipe(page, '[data-testid="guide-sensors"] button', 'left');
    await expect(page).toHaveURL(/#2$/);
    await expectSlide(page, 1);
    await touchSwipe(page, 'h1', 'right');
    await expect(page).toHaveURL(/#1$/);
    await expectSlide(page, 0);
    await guide.swipe('down');
    await expect(page).toHaveURL(/#1$/);
    await expectSlide(page, 0);

    const bar = await page.getByRole('navigation').boundingBox();
    expect(bar, 'the bottom bar has a box').not.toBeNull();
    if (bar === null) return;
    await page.touchscreen.tap(bar.x + bar.width * 0.75, bar.y + bar.height / 2);
    await expect(page).toHaveURL(/#2$/);
    await expectSlide(page, 1);
    await page.touchscreen.tap(bar.x + bar.width * 0.25, bar.y + bar.height / 2);
    await expect(page).toHaveURL(/#1$/);
    await expectSlide(page, 0);
  });

  // Red when a widget grows its slide by touch: the sensor result, the training chart or the score bars push a bottom button out of the viewport.
  test('P17 taps: a sensor toggle changes the decision; «Тренувати» four times disables the button; «+» on collisions lowers the score; the slide still fits after each', async ({ page }) => {
    const t = TEXTS.uk;
    await page.goto('/guide#2');
    await expectSlide(page, 1);

    await test.step('sensors', async () => {
      await expect(page.getByTestId('guide-sensors-result')).toHaveText(t.forward);
      await page.getByTestId('guide-sensors').getByRole('button', { name: t.wall }).tap();
      await expect(page.getByTestId('guide-sensors-result')).toHaveText(t.left);
      await expectDeckFits(page);
    });

    await test.step('training', async () => {
      await nextTarget(page, 'uk').tap();
      await nextTarget(page, 'uk').tap();
      await expectSlide(page, 3);
      // the first button of the widget starts a training pack, the second starts over (its text is not part of this row)
      const train = page.getByTestId('guide-training').getByRole('button').first();
      for (let pack = 0; pack < 4; pack += 1) {
        await expect(train).toBeEnabled();
        await train.tap();
        await expectDeckFits(page);
      }
      await expect(train).toBeDisabled();
    });

    await test.step('score', async () => {
      await nextTarget(page, 'uk').tap();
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
    await page.goto(JOIN_URL);
    await expect(page.getByLabel(t.joinCode)).toHaveValue('ABCD23');
    const link = page.getByRole('link', { name: t.guideLink });
    await expect(link).toBeVisible();
    await expectNoSideScroll(page);

    await link.tap();
    await expect(page).toHaveURL(/\/guide$/);
    await expectSlide(page, 0);
    for (let index = 1; index < COUNT; index += 1) await nextTarget(page, 'uk').tap();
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

    const deck = page.getByTestId('guide-deck');
    await expect(deck).toHaveAttribute('data-variant', 'phone');
    // the deck fills the window; the column that holds the title is one phone wide: at most 30rem (`--guide-phone-column`), centred
    const box = await slide(page).getByRole('heading', { level: 1 }).locator('..').boundingBox();
    expect(box, 'the column has a box').not.toBeNull();
    if (box === null) return;
    expect(Math.abs(box.x + box.width / 2 - 640), 'the column is centred').toBeLessThanOrEqual(1);
    expect(box.width, 'the column is no wider than 30rem').toBeLessThanOrEqual(480.5);
    await expectDeckFits(page);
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
    await page.getByRole('button', { name: TEXTS.uk.switchTo }).click();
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
      const animations = (): Promise<number> => page.evaluate(() => document.getAnimations().length);
      // animations that have started since the page loaded (an animation too short to be caught by `getAnimations` still counts)
      const started = (): Promise<number> => page.evaluate(() => (window as unknown as { __started?: number }).__started ?? 0);
      await page.goto('/guide#3');
      await expectSlide(page, 2);
      await page.evaluate(() => {
        const counter = window as unknown as { __started?: number };
        counter.__started = 0;
        document.addEventListener('animationstart', () => { counter.__started = (counter.__started ?? 0) + 1; }, true);
      });

      await nextTarget(page, 'uk').click();
      await expectSlide(page, 3);
      await expect(page.getByRole('heading', { level: 1 })).toHaveText(title('uk', 3));
      expect(await animations(), 'animations after a slide change').toBe(0);
      await page.getByTestId('guide-training').getByRole('button').first().click();
      await expect(page.getByTestId('guide-training-episodes')).not.toHaveText(/\b0$/);
      expect(await animations(), 'animations after training').toBe(0);
      expect(await started(), 'animations started with reduced motion').toBe(0);

      await page.emulateMedia({ reducedMotion: 'no-preference' });
      await nextTarget(page, 'uk').click();
      await expectSlide(page, 4);
      await expect.poll(started, { message: 'a slide change starts an animation' }).toBeGreaterThan(0);
    });
  });
});
