import { test as base, devices, type Page } from '@playwright/test';

import { closeSession, createSessionAsTeacher, joinAsPupil, type PupilInfo, type SessionInfo } from './api';

/**
 * Fixtures of multi-role scenarios: one browser context per participant, so that cookies and
 * sockets are as separate as on separate devices. Never two roles in one context.
 *
 * A test that uses them is tagged `@multi` and runs in the `desktop` project only: the fixtures
 * choose the device of each role themselves (teacher and screen on a desktop, pupils on a phone).
 *
 *   import { expect, test } from '../../fixtures/roles';
 *   test('teacher pauses, pupils see the overlay', { tag: '@multi' }, async ({ teacher, pupils, projector }) => { ... });
 *
 * The API helpers they call are stubs until feature/16-e2e-acceptance (fixtures/api.ts).
 */
export interface RoleOptions {
  /** How many pupils join before the test starts; override with `test.use({ pupilCount: 3 })`. */
  pupilCount: number;
}

export interface RoleFixtures {
  /** A session created through the API by the teacher; closed after the test. */
  session: SessionInfo;
  /** The teacher's page: desktop context that carries the teacher's cookies. */
  teacher: Page;
  /** The pupils as joined through the API, in joining order. */
  pupilInfos: PupilInfo[];
  /** One phone-sized page per pupil, each in its own context with that pupil's cookies. */
  pupils: Page[];
  /**
   * The projector: desktop context opened on the read-only `/screen/{sessionId}` page of the session.
   * Not named `screen`: that is a built-in Playwright option (the emulated screen size).
   */
  projector: Page;
}

export const test = base.extend<RoleOptions & RoleFixtures>({
  pupilCount: [2, { option: true }],

  session: async ({ playwright, baseURL }, use) => {
    const api = await playwright.request.newContext({ baseURL });
    const session = await createSessionAsTeacher(api);
    await use(session);
    await closeSession(api, session);
    await api.dispose();
  },

  teacher: async ({ browser, session }, use) => {
    const context = await browser.newContext({ ...devices['Desktop Chrome'], storageState: session.teacherState });
    await use(await context.newPage());
    await context.close();
  },

  pupilInfos: async ({ playwright, baseURL, session, pupilCount }, use) => {
    const infos: PupilInfo[] = [];
    for (let index = 0; index < pupilCount; index += 1) {
      // an own request context per pupil: the join answer sets that pupil's cookie
      const api = await playwright.request.newContext({ baseURL });
      infos.push(await joinAsPupil(api, session.joinCode, { alias: `Pupil ${index + 1}` }));
      await api.dispose();
    }
    await use(infos);
  },

  pupils: async ({ browser, pupilInfos }, use) => {
    const contexts = await Promise.all(
      pupilInfos.map((info) => browser.newContext({ ...devices['Pixel 7'], storageState: info.pupilState })),
    );
    await use(await Promise.all(contexts.map((context) => context.newPage())));
    await Promise.all(contexts.map((context) => context.close()));
  },

  projector: async ({ browser, session }, use) => {
    const context = await browser.newContext({ ...devices['Desktop Chrome'] });
    const page = await context.newPage();
    await page.goto(session.screenPath);
    await use(page);
    await context.close();
  },
});

export { expect } from '@playwright/test';
