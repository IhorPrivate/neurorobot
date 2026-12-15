import { expect, type Locator, type Page } from '@playwright/test';

/*
 * Layout checks of the acceptance suite. The first three are copies of the helpers of
 * tests/screen/fit.spec.ts (that file stays as it is); the last two are new. Layout needs a real browser.
 */

/** The element's box lies inside the viewport. */
export async function expectInside(page: Page, target: Locator): Promise<void> {
  const box = await target.boundingBox();
  const viewport = page.viewportSize();
  expect(box, 'element has a box').not.toBeNull();
  expect(viewport).not.toBeNull();
  if (box === null || viewport === null) return;
  expect(box.x).toBeGreaterThanOrEqual(-0.5);
  expect(box.y).toBeGreaterThanOrEqual(-0.5);
  expect(box.x + box.width).toBeLessThanOrEqual(viewport.width + 0.5);
  expect(box.y + box.height).toBeLessThanOrEqual(viewport.height + 0.5);
}

/** `main` neither scrolls nor clips, in both directions. */
export async function expectMainFits(page: Page): Promise<void> {
  const over = await page.getByRole('main').evaluate((main) => ({
    y: main.scrollHeight - main.clientHeight,
    x: main.scrollWidth - main.clientWidth,
  }));
  expect(over).toEqual({ y: 0, x: 0 });
}

/** Rows of a table: count, one line each (equal heights), caption above the header, no cut edge cell, every row inside the viewport. */
export async function expectTableFits(page: Page, table: Locator, rows: number): Promise<void> {
  const facts = await table.evaluate((element) => {
    const t = element as HTMLTableElement;
    const body = [...t.querySelectorAll('tbody tr')];
    const edge = [...t.querySelectorAll('tr')].flatMap((r) => [r.firstElementChild, r.lastElementChild]);
    return {
      rows: body.length,
      rowHeights: body.map((r) => Math.round(r.getBoundingClientRect().height)),
      captionAboveHeader:
        t.caption !== null && t.tHead !== null && t.caption.getBoundingClientRect().bottom <= t.tHead.getBoundingClientRect().top + 0.5,
      cutEdgeCells: edge.filter((cell) => cell !== null && cell.scrollWidth > cell.clientWidth + 0.5).length,
    };
  });
  expect(facts.rows).toBe(rows);
  expect(facts.captionAboveHeader).toBe(true);
  expect(facts.cutEdgeCells).toBe(0);
  expect(new Set(facts.rowHeights).size, 'every row has the height of the first (one line)').toBe(1);
  const body = table.locator('tbody tr');
  for (let index = 0; index < rows; index += 1) await expectInside(page, body.nth(index));
}

/** The page does not scroll sideways (document width equals the viewport width). */
export async function expectNoSideScroll(page: Page): Promise<void> {
  const over = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect(over, 'horizontal overflow of the page in pixels').toBeLessThanOrEqual(0);
}

/** The two elements' boxes do not intersect. */
export async function expectNoOverlap(a: Locator, b: Locator): Promise<void> {
  const [boxA, boxB] = [await a.boundingBox(), await b.boundingBox()];
  expect(boxA, 'first element has a box').not.toBeNull();
  expect(boxB, 'second element has a box').not.toBeNull();
  if (boxA === null || boxB === null) return;
  const apart =
    boxA.x + boxA.width <= boxB.x + 0.5 ||
    boxB.x + boxB.width <= boxA.x + 0.5 ||
    boxA.y + boxA.height <= boxB.y + 0.5 ||
    boxB.y + boxB.height <= boxA.y + 0.5;
  expect(apart, `boxes overlap: ${JSON.stringify(boxA)} and ${JSON.stringify(boxB)}`).toBe(true);
}
