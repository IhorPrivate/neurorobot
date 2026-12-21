import { devices } from '@playwright/test';

import { expect, test } from '../../fixtures/roles';
import { JoinPage } from '../../pages/JoinPage';

/*
 * Feature 22, row P21 (CI only: it needs the real stack). Texts are those of frontend/src/constants/texts/uk/{guidePupilTexts,playerTexts}.ts.
 */

const GUIDE_LINK = 'Як грати';
const FINISH = 'До гри!';
const ARCHITECT_TITLE = 'Рівень 1: Архітектор';

test.describe('P21 the pupil\'s guide on the real stack', () => {
  test.use({ pupilCount: 1, sessionStage: 0 });

  // Red when the lobby or the join page loses its link, the server does not answer /guide with the app, or the way back does not lead to the lobby.
  test(
    'P21 the lobby has «Як грати»; a tap opens the guide and «До гри!» returns to the lobby with the same robot; /guide#3 loads with 200; the join page of the session has the link too',
    { tag: ['@stack', '@acceptance'] },
    async ({ browser, session, pupils, pupilInfos }) => {
      const page = pupils[0];
      const info = pupilInfos[0];
      if (page === undefined || info === undefined) throw new Error('one pupil expected');
      const robotHeading = page.getByRole('heading', { level: 1 });

      await test.step('the lobby shows the link; a tap opens the guide', async () => {
        await page.goto('/player/play');
        await expect(robotHeading).toHaveText(info.robotName);
        await page.getByRole('link', { name: GUIDE_LINK }).click();
        await expect(page).toHaveURL(/\/guide$/);
        await expect(page.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', 'goal');
      });

      await test.step('«До гри!» on the last slide returns to the lobby with the same robot name', async () => {
        await page.keyboard.press('End');
        await page.getByRole('link', { name: FINISH }).click();
        await expect(page).toHaveURL(/\/player\/play$/);
        await expect(robotHeading).toHaveText(info.robotName);
        await expect(page.getByRole('link', { name: GUIDE_LINK })).toBeVisible();
      });

      await test.step('a full page load of /guide#3 answers 200 and shows slide 3', async () => {
        const response = await page.goto('/guide#3');
        expect(response?.status()).toBe(200);
        await expect(page.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', 'architect');
        await expect(page.getByRole('heading', { level: 1, name: ARCHITECT_TITLE })).toBeVisible();
      });

      await test.step('a second phone at the join path of the session has the link', async () => {
        const context = await browser.newContext({ ...devices['Pixel 7'] });
        try {
          const second = await context.newPage();
          await new JoinPage(second).open(session.joinPath);
          await expect(second.getByRole('link', { name: GUIDE_LINK })).toBeVisible();
        } finally {
          await context.close();
        }
      });
    },
  );
});
