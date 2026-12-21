import { expect, type Page } from '@playwright/test';

import { expectInside } from './layout';

/*
 * Layout checks of the guide deck (features 21-23). The deck is one screen: nothing scrolls, nothing is cut, the three parts
 * stay in the viewport. Layout needs a real browser.
 */

/** The document scrolls in neither direction; the slide neither scrolls nor clips; title, visual and the bottom buttons lie inside the viewport. */
export async function expectDeckFits(page: Page): Promise<void> {
  const over = await page.evaluate(() => ({
    pageY: document.documentElement.scrollHeight - document.documentElement.clientHeight,
    pageX: document.documentElement.scrollWidth - document.documentElement.clientWidth,
  }));
  expect(over, 'the document scrolls').toEqual({ pageY: 0, pageX: 0 });

  const slide = await page.getByTestId('guide-slide').evaluate((element) => ({
    y: element.scrollHeight - element.clientHeight,
    x: element.scrollWidth - element.clientWidth,
  }));
  expect(slide, 'the slide scrolls or clips').toEqual({ y: 0, x: 0 });

  await expectInside(page, page.getByRole('heading', { level: 1 }));
  await expectInside(page, page.getByTestId('guide-visual'));
  const bottom = page.getByRole('button', { name: /^(←\s*)?(Назад|Back)\b|^(Далі|Next)\b/ });
  for (let index = 0; index < (await bottom.count()); index += 1) await expectInside(page, bottom.nth(index));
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

/**
 * A swipe with real touch: `Input.dispatchTouchEvent` through CDP (touchStart, 8 touchMove steps, touchEnd) from the centre of the
 * element, 200 px across it. Needs a Chromium context with `hasTouch`. A mouse drag cannot show a `pointercancel` caused by the
 * browser claiming the gesture; this can.
 *
 * @param page - a page of a `hasTouch` Chromium context
 * @param selector - CSS selector of the element the touch starts on
 * @param direction - `left` turns to the next slide, `right` to the previous one
 */
export async function touchSwipe(page: Page, selector: string, direction: 'left' | 'right'): Promise<void> {
  const box = await page.locator(selector).first().boundingBox();
  if (box === null) throw new Error(`no box for ${selector}`);
  const y = box.y + box.height / 2;
  const from = box.x + box.width / 2 + (direction === 'left' ? 100 : -100);
  const to = from + (direction === 'left' ? -200 : 200);
  const client = await page.context().newCDPSession(page);
  const send = (type: 'touchStart' | 'touchMove' | 'touchEnd', x: number): Promise<unknown> =>
    client.send('Input.dispatchTouchEvent', { type, touchPoints: type === 'touchEnd' ? [] : [{ x, y }] });
  await send('touchStart', from);
  for (let step = 1; step <= 8; step += 1) await send('touchMove', from + ((to - from) * step) / 8);
  await send('touchEnd', to);
  await client.detach();
}
