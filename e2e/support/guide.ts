import { expect, type Page } from '@playwright/test';

import { expectInside } from './layout';

/*
 * Layout checks of the guide deck (features 21-23). The deck is one screen: nothing scrolls, nothing is cut, the three parts
 * stay in the viewport. Layout needs a real browser.
 */

/** Waits until the finite animations of the page have ended (the slide's entrance transform moves boxes while it runs); infinite ones are left alone. */
export async function settleAnimations(page: Page): Promise<void> {
  await page.evaluate(async () => {
    const finite = document.getAnimations().filter((animation) => animation.effect?.getComputedTiming().iterations !== Infinity);
    await Promise.all(finite.map((animation) => animation.finished.catch(() => undefined)));
  });
}

/** A font wider than this machine's default font (the CI runner's default may be as wide), forced on every element: the content of a style tag. */
export const WIDE_FONT_CSS = '* { font-family: "DejaVu Sans" !important }';

/** Options of {@link expectDeckFits}. */
export interface DeckFitOptions {
  /** The deck has the bottom bar with two controls (default); `false` is for a deck without controls, such as the projector's, and then the bar must be absent. */
  controls?: boolean;
}

/**
 * The deck fits one screen: the document scrolls in neither direction; `main` and the slide neither scroll nor clip; nothing of the
 * slide leaves `main` or the viewport; `main` never scrolls sideways (`overflow-x: hidden`: headless Chromium draws no scrollbar, so only the
 * style shows that the entering slide cannot bring one); the visual holds its own content; title, visual and the bottom buttons lie inside the viewport
 * and their text is not clipped. Waits first for the finite animations (the slide's entrance transform would show as a 2 px overflow
 * at 390x844).
 *
 * @param page - the page with the deck
 * @param options - `{ controls: false }` for a deck without the bottom bar (default: with it)
 */
export async function expectDeckFits(page: Page, { controls = true }: DeckFitOptions = {}): Promise<void> {
  await expect(page.getByTestId('guide-slide')).toBeVisible();
  await settleAnimations(page);
  const facts = await page.evaluate(() => {
    const root = document.documentElement;
    const main = document.querySelector('main');
    const mainBox = main?.getBoundingClientRect();
    const view = { width: window.innerWidth, height: window.innerHeight };
    const label = (element: Element): string => `${element.tagName.toLowerCase()}[${element.getAttribute('data-testid') ?? ''}]`;
    const shown = (element: Element): boolean => {
      const box = element.getBoundingClientRect();
      return box.width !== 0 || box.height !== 0;
    };
    const leaves = (box: DOMRect, bounds: { left: number; top: number; right: number; bottom: number }): boolean =>
      box.bottom > bounds.bottom + 0.5 || box.right > bounds.right + 0.5 || box.left < bounds.left - 0.5 || box.top < bounds.top - 0.5;
    const viewport = { left: 0, top: 0, right: view.width, bottom: view.height };
    const inSlide = [...document.querySelectorAll('[data-testid="guide-slide"] *')].filter(shown);
    const visual = document.querySelector('[data-testid="guide-visual"]');
    const visualBox = visual?.getBoundingClientRect();
    const bar = document.querySelector('nav');
    const barParts = bar === null ? [] : [...bar.querySelectorAll('button, a')];
    return {
      pageY: root.scrollHeight - root.clientHeight,
      pageX: root.scrollWidth - root.clientWidth,
      mainY: main === null ? -1 : main.scrollHeight - main.clientHeight,
      mainX: main === null ? -1 : main.scrollWidth - main.clientWidth,
      mainOverflowX: main === null ? '' : getComputedStyle(main).overflowX,
      outsideMain: inSlide.filter((element) => mainBox !== undefined && leaves(element.getBoundingClientRect(), mainBox)).map(label),
      outsideViewport: inSlide.filter((element) => leaves(element.getBoundingClientRect(), viewport)).map(label),
      outsideVisual: [...(visual?.querySelectorAll('*') ?? [])]
        .filter((element) => shown(element) && visualBox !== undefined && leaves(element.getBoundingClientRect(), visualBox))
        .map(label),
      outsideBar: barParts
        .flatMap((part) => [part, ...part.querySelectorAll('*')])
        .filter((element) => shown(element) && (leaves(element.getBoundingClientRect(), viewport) || (bar !== null && leaves(element.getBoundingClientRect(), bar.getBoundingClientRect()))))
        .map(label),
      clippedBar: barParts.filter((part) => part.scrollWidth > part.clientWidth || part.scrollHeight > part.clientHeight).map(label),
    };
  });
  expect(facts, 'the deck scrolls, clips or overflows').toEqual({
    pageY: 0,
    pageX: 0,
    mainY: 0,
    mainX: 0,
    mainOverflowX: 'hidden',
    outsideMain: [],
    outsideViewport: [],
    outsideVisual: [],
    outsideBar: [],
    clippedBar: [],
  });

  const slide = await page.getByTestId('guide-slide').evaluate((element) => ({
    y: element.scrollHeight - element.clientHeight,
    x: element.scrollWidth - element.clientWidth,
  }));
  expect(slide, 'the slide scrolls or clips').toEqual({ y: 0, x: 0 });

  await expectInside(page, page.getByRole('heading', { level: 1 }));
  await expectInside(page, page.getByTestId('guide-visual'));
  const bottom = page.getByRole('navigation').locator('button, a');
  if (!controls) {
    await expect(bottom, 'a deck without controls has no bottom buttons').toHaveCount(0);
    return;
  }
  // the bottom bar is the deck's only navigation: two controls (a button and a button, or a button and the finish link); a missing one fails here
  await expect(bottom, 'both bottom buttons are found').toHaveCount(2);
  await expectInside(page, bottom.first());
  await expectInside(page, bottom.last());
}

/** Every visible button and link of the deck is at least 44 x 44 px (touch targets). */
export async function expectTargets(page: Page): Promise<void> {
  const targets = page.getByTestId('guide-deck').locator('button:visible, a:visible');
  const count = await targets.count();
  expect(count, 'the deck has buttons or links').toBeGreaterThan(0);
  for (let index = 0; index < count; index += 1) {
    const target = targets.nth(index);
    const box = await target.boundingBox();
    expect(box, `target ${String(index)} has a box`).not.toBeNull();
    if (box === null) continue;
    const name = (await target.textContent())?.trim() ?? String(index);
    expect(box.width, `width of "${name}"`).toBeGreaterThanOrEqual(44);
    expect(box.height, `height of "${name}"`).toBeGreaterThanOrEqual(44);
  }
}

/** The shortest move {@link touchSwipe} makes: twice the deck's threshold of 48 px. */
const MIN_SWIPE_PX = 100;

/**
 * A swipe with real touch: `Input.dispatchTouchEvent` through CDP (touchStart, 8 touchMove steps, touchEnd). It starts at the centre
 * of the element and moves 200 px from there, clamped to the viewport; at least 100 px, so that it is a swipe wherever it starts. Needs a Chromium context with `hasTouch`. A mouse drag cannot
 * show a `pointercancel` caused by the browser claiming the gesture; this can.
 *
 * @param page - a page of a `hasTouch` Chromium context
 * @param selector - CSS selector of the element the touch starts on
 * @param direction - `left` turns to the next slide, `right` to the previous one
 * @throws Error when the element has no box or is nearer than 100 px to the edge it moves to
 */
export async function touchSwipe(page: Page, selector: string, direction: 'left' | 'right'): Promise<void> {
  await settleAnimations(page);
  const box = await page.locator(selector).first().boundingBox();
  const viewport = page.viewportSize();
  if (box === null || viewport === null) throw new Error(`no box for ${selector}`);
  const y = box.y + box.height / 2;
  const from = box.x + box.width / 2;
  const to = direction === 'left' ? Math.max(1, from - 200) : Math.min(viewport.width - 1, from + 200);
  if (Math.abs(to - from) < MIN_SWIPE_PX) throw new Error(`no room for a swipe ${direction} from ${selector}: ${String(Math.abs(to - from))} px`);
  const client = await page.context().newCDPSession(page);
  const send = (type: 'touchStart' | 'touchMove' | 'touchEnd', x: number): Promise<unknown> =>
    client.send('Input.dispatchTouchEvent', { type, touchPoints: type === 'touchEnd' ? [] : [{ x, y }] });
  await send('touchStart', from);
  for (let step = 1; step <= 8; step += 1) await send('touchMove', from + ((to - from) * step) / 8);
  await send('touchEnd', to);
  await client.detach();
}
