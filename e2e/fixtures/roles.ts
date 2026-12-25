import { test as base, devices, type Page } from '@playwright/test';

import { closeSession, createSessionAsTeacher, type PupilInfo, type SessionInfo } from './api';
import { evidenceEnabled, installEvidence } from '../support/evidence';
import { PupilApi } from './pupil';
import { TeacherApi } from './teacher';

/**
 * Fixtures of multi-role scenarios: one browser context per participant, so that cookies and
 * sockets are as separate as on separate devices. Never two roles in one context (the cases A38-3 and
 * A38-4 break this rule on purpose and say so).
 *
 * A test that uses them is tagged `@multi` (or, in the acceptance project, `@stack @acceptance`):
 * the fixtures choose the device of each role themselves (teacher and projector on a desktop, pupils on a phone).
 *
 *   import { expect, test } from '../../fixtures/roles';
 *   test('teacher pauses, pupils see the overlay', { tag: '@multi' }, async ({ teacher, pupils, projector }) => { ... });
 *
 * The stack allows one live session per teacher account: cases that use `session` run one at a time
 * (the `acceptance` project has one worker) and the fixture cancels a live session a crashed case left.
 */
export interface RoleOptions {
  /** How many pupils join before the test starts; override with `test.use({ pupilCount: 3 })`. */
  pupilCount: number;
  /** Stage the session is brought to before the test: 0 lobby, 1 started, 2 to 5 started and unlocked up to that level. */
  sessionStage: 0 | 1 | 2 | 3 | 4 | 5;
  /** Viewport of the pupils' phones; `null` is a Pixel 7. */
  pupilViewport: { width: number; height: number } | null;
  /**
   * Aliases and robot names of the pupils, as `{ list: [...] }` (its length replaces `pupilCount`); `null` is `Pupil 1`, `Pupil 2`, ...
   * An object holds the list on purpose: Playwright reads an array given to `test.use` as `[value, options]` and would pass the first element only.
   */
  pupilNames: { list: { alias: string; robotName?: string }[] } | null;
  /**
   * Opt-out of the guard that fails a case when a page of it gets 403 `CSRF_INVALID`; for a case that
   * makes a page send a missing or wrong CSRF header on purpose. Cases that do it through the REST helpers need no opt-out.
   */
  allowCsrfRefusal: boolean;
}

export interface RoleFixtures {
  /** A session created through the API by the teacher; cancelled after the test unless it ended. */
  session: SessionInfo;
  /** The teacher's page: desktop context that carries the teacher's cookies. */
  teacher: Page;
  /** The pupils as joined through the API, in joining order. */
  pupilInfos: PupilInfo[];
  /** The REST clients of the pupils, one request context each. */
  pupilApis: PupilApi[];
  /** One phone-sized page per pupil, each in its own context with that pupil's cookies. */
  pupils: Page[];
  /**
   * The projector: desktop context opened on the read-only `/screen/{sessionId}` page of the session.
   * Not named `screen`: that is a built-in Playwright option (the emulated screen size).
   */
  projector: Page;
}

export interface RoleAutoFixtures {
  /** Hooks the contexts of the case for evidence lines; automatic. */
  evidence: undefined;
}

export interface RoleWorkerFixtures {
  /** The teacher's REST client: one request context per worker, logged in once, renewed when a case revokes the token. */
  teacherApi: TeacherApi;
}

export const test = base.extend<RoleOptions & RoleFixtures & RoleAutoFixtures, RoleWorkerFixtures>({
  // Guard and evidence (support/evidence.ts). Always on: a case fails when a page of it received a 403
  // CSRF_INVALID (the client repeats such a request once, which would hide the refusal), unless the
  // case sets `allowCsrfRefusal`. The evidence lines for the job log print when E2E_EVIDENCE=true.
  evidence: [
    async ({ browser, allowCsrfRefusal }, use, testInfo) => {
      const { sink, undo } = installEvidence(browser, testInfo, evidenceEnabled());
      await use(undefined);
      undo();
      await Promise.allSettled(sink.pending);
      if (!allowCsrfRefusal && sink.csrfRefusals.length > 0) {
        throw new Error(`a page received 403 CSRF_INVALID (the client's one repeat hides it): ${sink.csrfRefusals.join('; ')}`);
      }
    },
    { auto: true },
  ],

  allowCsrfRefusal: [false, { option: true }],

  pupilCount: [2, { option: true }],
  sessionStage: [0, { option: true }],
  pupilViewport: [null, { option: true }],
  pupilNames: [null, { option: true }],

  teacherApi: [
    async ({ playwright }, use, workerInfo) => {
      const baseURL = workerInfo.project.use.baseURL;
      if (baseURL === undefined) throw new Error('baseURL is not configured');
      const teacher = await TeacherApi.open(playwright, baseURL);
      await teacher.ensureLoggedIn();
      await use(teacher);
      await teacher.dispose();
    },
    { scope: 'worker' },
  ],

  session: async ({ teacherApi, sessionStage }, use) => {
    await teacherApi.ensureLoggedIn();
    const session = await createSessionAsTeacher(teacherApi.api, undefined, { stage: sessionStage });
    await use(session);
    await closeSession(teacherApi.api, session);
  },

  teacher: async ({ browser, teacherApi, session: _session }, use) => {
    // the state is read now: the session fixture may have logged in again since the worker started
    const context = await browser.newContext({ ...devices['Desktop Chrome'], storageState: await teacherApi.storageState() });
    await use(await context.newPage());
    await context.close();
  },

  pupilApis: async ({ playwright, baseURL, session, pupilCount, pupilNames }, use) => {
    const names = pupilNames?.list ?? Array.from({ length: pupilCount }, (_unused, index) => ({ alias: `Pupil ${String(index + 1)}` }));
    // each pupil its own request context: the join answer sets that pupil's cookie
    const apis = await Promise.all(names.map((name) => PupilApi.join(playwright, baseURL ?? '', session.joinCode, name)));
    await use(apis);
    await Promise.all(apis.map((api) => api.dispose()));
  },

  pupilInfos: async ({ pupilApis }, use) => {
    await use(pupilApis.map((api) => api.info));
  },

  pupils: async ({ browser, pupilApis, pupilViewport }, use) => {
    const device = pupilViewport === null ? devices['Pixel 7'] : { ...devices['Pixel 7'], viewport: pupilViewport, screen: pupilViewport };
    const contexts = await Promise.all(
      pupilApis.map(async (api) => browser.newContext({ ...device, storageState: await api.storageState() })),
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
