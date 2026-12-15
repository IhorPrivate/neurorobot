import { closeSession, createSessionAsTeacher, send } from '../../fixtures/api';
import { forward, REF_BOTH, REF_DIRECT, REF_HAZARD, SLOW_CLEAN, TURNING, type ReferenceModel } from '../../fixtures/models';
import { expect, test } from '../../fixtures/roles';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { PlayPage } from '../../pages/PlayPage';
import { ScreenPage } from '../../pages/ScreenPage';
import { WAIT } from '../../support/poll';

/*
 * Canary cases H01 to H03 of the acceptance suite: they prove the fixtures, the page objects and the
 * five reference models on the real stack before any other case relies on them.
 */

test.describe('harness canary', () => {
  test.describe('H01 fixtures work on the real stack', () => {
    test.use({ pupilNames: { list: [{ alias: 'Анна', robotName: 'Робот Анны' }, { alias: 'Борис', robotName: 'Робот Бориса' }] } });

    test('H01 a lobby session with two pupils is visible to the teacher, the pupils and the projector', { tag: ['@stack', '@acceptance', '@handover'] }, async ({
      teacher,
      pupils,
      projector,
      session,
      pupilInfos,
      teacherApi,
    }) => {
      await test.step('the teacher lists both aliases', async () => {
        await new AdminHomePage(teacher).open();
        const home = new AdminHomePage(teacher);
        for (const info of pupilInfos) await expect(home.participant(info.alias)).toBeVisible({ timeout: WAIT.live * 2 });
        await expect(home.code()).toHaveText(session.joinCode);
      });

      await test.step('each pupil sees the lobby and the own robot', async () => {
        await Promise.all(
          pupils.map(async (page, index) => {
            const info = pupilInfos[index];
            if (info === undefined) throw new Error('no pupil info');
            const play = new PlayPage(page);
            await play.open();
            await expect(play.lobbyHeading()).toBeVisible();
            await expect(play.robotLine(info.robotName)).toBeVisible();
          }),
        );
      });

      await test.step('the projector shows the code and the head count', async () => {
        const screen = new ScreenPage(projector);
        await expect(screen.joinCode(session.joinCode)).toBeVisible();
        await expect(screen.headCount(2)).toBeVisible({ timeout: WAIT.live * 2 });
      });

      await test.step('the session is closed and a second one can be created', async () => {
        await closeSession(teacherApi.api, session);
        const second = await createSessionAsTeacher(teacherApi.api);
        try {
          expect(second.sessionId).not.toBe(session.sessionId);
        } finally {
          await closeSession(teacherApi.api, second);
        }
      });
    });
  });

  test.describe('H02 the five reference models give their expected runs', () => {
    test.use({
      pupilCount: 5,
      sessionStage: 2,
      pupilNames: { list: ['Direct', 'Hazard', 'Both', 'Turning', 'Slow'].map((alias) => ({ alias })) },
    });

    test('H02 every field of ExpectedRun for REF_DIRECT, REF_HAZARD, REF_BOTH, TURNING and SLOW_CLEAN', { tag: ['@stack', '@acceptance', '@handover'] }, async ({ pupilApis }) => {
      const models: ReferenceModel[] = [REF_DIRECT, REF_HAZARD, REF_BOTH, TURNING, SLOW_CLEAN];

      expect(forward(REF_DIRECT, [0, 1, 0, 0])).toEqual([0.5, 0.05, 0]);

      const runs = await Promise.all(
        pupilApis.map(async (pupil, index) => {
          const model = models[index];
          if (model === undefined) throw new Error('no model');
          await pupil.prepare(model);
          return { model, attempt: await pupil.runAttempt() };
        }),
      );

      // Scores are 3-decimal values; a value derived from halves may differ by one unit of the last place.
      const near = (actual: number | null, expected: number): boolean => actual !== null && Math.abs(actual - expected) <= 0.001 + 1e-9;
      for (const { model, attempt } of runs) {
        const want = model.expected;
        const label = model.name;
        expect.soft(attempt.status, `${label} status`).toBe('SUCCESS');
        expect.soft(attempt.simulatedTicks, `${label} ticks`).toBe(want.ticks);
        expect.soft(attempt.collisions, `${label} collisions`).toBe(want.collisions);
        expect.soft(attempt.dangerousDecisions, `${label} dangerousDecisions`).toBe(want.dangerousDecisions);
        expect.soft(attempt.otherMistakes, `${label} otherMistakes`).toBe(want.otherMistakes);
        expect.soft(attempt.bonusesCollected, `${label} bonusesCollected`).toBe(want.bonusesCollected);
        expect.soft(near(attempt.qualityScore, want.qualityScore), `${label} quality: expected ${String(want.qualityScore)}, got ${String(attempt.qualityScore)}`).toBe(true);
        expect.soft(near(attempt.speedScore, want.speedScore), `${label} speed: expected ${String(want.speedScore)}, got ${String(attempt.speedScore)}`).toBe(true);
        expect.soft(near(attempt.combinedScore, want.combinedScore), `${label} combined: expected ${String(want.combinedScore)}, got ${String(attempt.combinedScore)}`).toBe(true);
      }
    });
  });

  test('H03 the shared teacher login recovers after a logout, and the server revoked the old token', { tag: ['@stack', '@acceptance', '@handover'] }, async ({
    teacherApi,
    playwright,
    baseURL,
  }) => {
    await teacherApi.ensureLoggedIn();
    // the client jar forgets the cookie at logout, so 401 from the same context proves nothing: keep the value
    const before = (await teacherApi.storageState()).cookies.find((cookie) => cookie.name === 'nr_admin');
    expect(before, 'the teacher cookie nr_admin before the logout').toBeDefined();

    const out = await teacherApi.logout();
    expect(out.status).toBe(204);
    expect((await teacherApi.get('/admin/me')).status).toBe(401);

    await test.step('the pre-logout cookie, replayed from a fresh context, is refused', async () => {
      const replay = await playwright.request.newContext({ baseURL: baseURL ?? '', storageState: { cookies: before ? [before] : [], origins: [] } });
      try {
        expect((await send(replay, 'GET', '/admin/me')).status).toBe(401);
      } finally {
        await replay.dispose();
      }
    });

    await teacherApi.ensureLoggedIn();
    expect((await teacherApi.get('/admin/me')).status).toBe(200);

    const session = await createSessionAsTeacher(teacherApi.api);
    await closeSession(teacherApi.api, session);
  });
});
