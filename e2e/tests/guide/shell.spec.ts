import { expect, test } from '@playwright/test';

import { GuidePage } from '../../pages/GuidePage';
import { SpaPage } from '../../pages/SpaPage';

// What the web server and the build owe the guide tree (feature 21), whichever feature owns its pages.
test.describe('guide shell', { tag: '@page' }, () => {
  // Red when the `*` route of GuideRoutes is removed: an unknown guide address would show an empty page.
  test('D31 a full page load of /guide/zzz shows the not-found page', async ({ page }) => {
    const guide = new GuidePage(page);

    await guide.open('/guide/zzz');

    await expect(page.getByRole('heading', { name: 'Сторінку не знайдено' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Приєднатися до заняття' })).toHaveAttribute('href', '/player/join');
  });

  // Red when AppRoutes imports GuideRoutes statically: the chunk disappears (the guide address then loads no `GuideRoutes-` file), and a
  // dynamic import started early would put the chunk on the join page.
  test('D32 /player/join requests no asset whose name starts with GuideRoutes-; /guide/zzz does', async ({ page }) => {
    const assets: string[] = [];
    page.on('request', (request) => assets.push(new URL(request.url()).pathname));
    const isGuideChunk = (path: string): boolean => /\/GuideRoutes-[^/]*$/.test(path);
    const spa = new SpaPage(page);

    await spa.open('/player/join');
    await expect(spa.main()).toBeVisible();

    expect(assets.length, 'the page requested assets').toBeGreaterThan(0);
    expect(assets.filter(isGuideChunk)).toEqual([]);

    await spa.open('/guide/zzz');
    await expect(page.getByRole('heading', { name: 'Сторінку не знайдено' })).toBeVisible();

    expect(assets.filter(isGuideChunk), 'the guide address loads its own chunk').not.toEqual([]);
  });
});
