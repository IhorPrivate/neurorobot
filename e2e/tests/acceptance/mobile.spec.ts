import { devices, type Locator, type Page } from '@playwright/test';

import { expect, test } from '../../fixtures/roles';
import { JoinPage } from '../../pages/JoinPage';
import { PlayPage } from '../../pages/PlayPage';
import { LANGS, withLang, type Lang } from '../../support/language';
import { expectInside, expectNoOverlap, expectNoSideScroll } from '../../support/layout';

/*
 * Stream tests-entry, file 3: the phone layout (spec 25.1 point 45, handover 13 T136): a 20-character
 * alias and robot name at 360x640 and 390x844.
 */

const ALIAS = 'WWWWWWWWWWWWWWWWWW01';
/** The 20-character robot name of each language (a Ukrainian and an English one: the English cases carry no Cyrillic). */
const ROBOTS: Readonly<Record<Lang, string>> = { uk: 'Робот-дослідницький1', en: 'Explorer-robot-name1' };

/** The page's `main` does not scroll sideways (the shell fixes its height, so the page itself may never show it). */
async function expectMainNoSideScroll(page: Page): Promise<void> {
  const over = await page.getByRole('main').evaluate((main) => main.scrollWidth - main.clientWidth);
  expect(over, 'horizontal overflow of main in pixels').toBeLessThanOrEqual(0);
}

/** The element's text is shown whole (no ellipsis, no cut edge). */
async function expectNotCut(target: Locator): Promise<void> {
  const over = await target.evaluate((element) => element.scrollWidth - element.clientWidth);
  expect(over, 'text cut in pixels').toBeLessThanOrEqual(0);
}

async function checkPhone(page: Page, join: Page, width: number, lang: Lang): Promise<void> {
  const ROBOT = ROBOTS[lang];
  const form = new JoinPage(join, lang);
  await test.step('the join form fits the viewport', async () => {
    await form.open(lang === 'en' ? withLang('/player/join', 'en') : '/player/join');
    await expect(form.heading()).toBeVisible();
    expect(join.viewportSize()?.width).toBe(width);
    for (const field of [form.code(), form.alias(), form.robotName(), form.submit()]) {
      await field.scrollIntoViewIfNeeded();
      await expectInside(join, field);
    }
    await expectNoSideScroll(join);
    await expectMainNoSideScroll(join);
  });

  const play = new PlayPage(page, lang);
  await test.step('the header: names and stats do not overlap and nothing is cut', async () => {
    await play.open();
    await expect(play.robot()).toHaveText(ROBOT);
    await expect(play.alias(ALIAS)).toBeVisible();
    await expect(play.level('Архітектор')).toBeVisible();
    const names = [play.robot(), play.alias(ALIAS), play.level('Архітектор')];
    const stats = [
      page.getByText(lang === 'en' ? 'Scored runs' : 'Залікові запуски', { exact: true }),
      play.attempts(),
      page.getByText(lang === 'en' ? 'Development points' : 'Очки розвитку', { exact: true }),
      play.balance(),
    ];
    // the language switch lies inside the header and covers none of the names or stats
    const languageSwitch = page.getByTestId('language-switch');
    await expect(languageSwitch).toBeVisible();
    await expectInside(page, languageSwitch);
    for (const other of [...names, ...stats]) await expectNoOverlap(languageSwitch, other);
    for (const name of names) {
      await expectInside(page, name);
      await expectNotCut(name);
      for (const stat of stats) await expectNoOverlap(name, stat);
    }
    for (const stat of stats) {
      await expectInside(page, stat);
      await expectNotCut(stat);
    }
  });

  await test.step('each tab has no sideways scroll; the start button is inside the viewport on the map', async () => {
    for (const tab of ['Мозок', 'Історія', 'Карта'] as const) {
      await play.openTab(tab);
      await expect(play.tab(tab)).toHaveAttribute('aria-selected', 'true');
      await expectNoSideScroll(page);
      await expectMainNoSideScroll(page);
    }
    await expect(play.startAttempt()).toBeVisible();
    await expectInside(page, play.startAttempt());
  });
}

for (const lang of LANGS) {
  for (const size of [
    { id: 'A45-1', width: 360, height: 640 },
    { id: 'A45-2', width: 390, height: 844 },
  ]) {
    const sfx = lang === 'en' ? ' [en]' : '';
    test.describe(`${size.id} phone ${String(size.width)}x${String(size.height)}`, () => {
      test.use({
        pupilCount: 1,
        sessionStage: 1,
        pupilViewport: { width: size.width, height: size.height },
        pupilNames: { list: [{ alias: ALIAS, robotName: ROBOTS[lang] }] },
      });

      test(
        `${size.id} join form and play page with 20-character names fit ${String(size.width)} px${sfx}`,
        { tag: ['@stack', '@acceptance', '@p45'] },
        async ({ browser, pupils }) => {
          const [page] = pupils;
          if (page === undefined) throw new Error('no pupil');
          expect(page.viewportSize()).toEqual({ width: size.width, height: size.height });
          const context = await browser.newContext({
            ...devices['Pixel 7'],
            viewport: { width: size.width, height: size.height },
            screen: { width: size.width, height: size.height },
          });
          try {
            await checkPhone(page, await context.newPage(), size.width, lang);
          } finally {
            await context.close();
          }
        },
      );
    });
  }
}
