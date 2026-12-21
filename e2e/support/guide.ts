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
