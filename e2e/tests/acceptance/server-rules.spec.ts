import { expectStatus, newCommandId, send } from '../../fixtures/api';
import { ACTION_KEYS, forward, REF_DIRECT, REF_HAZARD } from '../../fixtures/models';
import type { PupilApi } from '../../fixtures/pupil';
import { expect, test } from '../../fixtures/roles';
import type {
  AttemptList,
  ModelCommandResponse,
  ModelDiffResponse,
  ModelHistory,
  ProblemDetail,
  StartAttemptResponse,
  WorldList,
} from '../../fixtures/types';
import { PlayPage } from '../../pages/PlayPage';
import { worldTitleUk } from '../../support/language';
import { POLL, WAIT } from '../../support/poll';

/*
 * Stream tests-entry, file 4: the server's own rules over real cookies and nginx (spec 25.1 points
 * 43, 39, 48). REST only, except A48-1.
 */

function near(actual: number | null | undefined, expected: number): boolean {
  return actual !== null && actual !== undefined && Math.abs(actual - expected) <= 0.001 + 1e-9;
}

function only<T>(items: readonly T[], what: string): T {
  const [first] = items;
  if (first === undefined) throw new Error(`no ${what}`);
  return first;
}

/** One weight change of the model: `to` row, `from` column of the single weight matrix. */
function weightPatch(value: number, to = 0, from = 1): Record<string, unknown> {
  return { changes: [{ layer: 0, to, from, value }] };
}

async function versionCount(pupil: PupilApi): Promise<number> {
  return expectStatus(await pupil.get<ModelHistory>('/player/model/versions'), 200, 'GET /player/model/versions').items.length;
}

function problem(result: { body: unknown }): ProblemDetail {
  return result.body as ProblemDetail; // the body of a refusal is a problem document (contract), read at this one boundary
}

test.describe('A43-1 forged scores are not taken', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test(
    'A43-1 extra score fields change nothing and no route writes a score',
    { tag: ['@stack', '@acceptance', '@p43'] },
    async ({ session, teacherApi, pupilApis, pupilInfos }) => {
      const pupil = only(pupilApis, 'pupil');
      const info = only(pupilInfos, 'pupil info');
      await pupil.prepare(REF_DIRECT);

      const forged = await test.step('start an attempt with forged score fields', async () =>
        pupil.command<StartAttemptResponse>('POST', '/player/attempts', { combinedScore: 100, qualityScore: 100, status: 'SUCCESS' }));
      expect([400, 201]).toContain(forged.status);

      await test.step('the settled run is the real one: 94 / 88 / 100', async () => {
        if (forged.status === 201) {
          const attempt = await pupil.waitAttempt(forged.body.attempt.id);
          expect(attempt.status).toBe('SUCCESS');
          expect(near(attempt.combinedScore, 94)).toBe(true);
          expect(near(attempt.qualityScore, 88)).toBe(true);
          expect(near(attempt.speedScore, 100)).toBe(true);
        } else {
          const list = expectStatus(await pupil.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
          expect(list.items).toHaveLength(0);
          const attempt = await pupil.runAttempt();
          expect(near(attempt.combinedScore, 94)).toBe(true);
        }
      });

      await test.step('the leaderboard overall is 47', async () => {
        await expect
          .poll(
            async () => (await teacherApi.leaderboard(session.sessionId)).overall.find((row) => row.participantId === info.participantId)?.overallScore ?? -1,
            { intervals: [...POLL.intervals], timeout: WAIT.live * 3 },
          )
          .toBeCloseTo(47, 2);
      });

      await test.step('no route writes a score', async () => {
        for (const method of ['POST', 'PUT'] as const) {
          const result = await send(teacherApi.api, method, `/screen/${session.sessionId}/leaderboard`, {
            body: { participantId: info.participantId, overallScore: 100 },
          });
          expect([404, 405], `${method} /screen/{id}/leaderboard`).toContain(result.status);
        }
      });
    },
  );
});

test.describe('A43-2 invalid weights are refused', () => {
  test.use({ pupilCount: 1, sessionStage: 1 });

  test(
    'A43-2 out of range, non-finite, bad index and stage 1 change nothing',
    { tag: ['@stack', '@acceptance', '@p43'] },
    async ({ session, teacherApi, pupilApis }) => {
      const pupil = only(pupilApis, 'pupil');

      await test.step('stage 1: any change is not editable', async () => {
        const before = await versionCount(pupil);
        const result = await pupil.command('PATCH', '/player/model/weights', weightPatch(0.5));
        expect(result.status).toBe(422);
        expect(problem(result).code).toBe('WEIGHT_NOT_EDITABLE');
        expect(await versionCount(pupil)).toBe(before);
      });

      expectStatus(await teacherApi.command(session.sessionId, 'unlock'), 200, 'unlock stage 2');
      const before = await versionCount(pupil);

      await test.step('a value of 1.5 is a validation failure', async () => {
        const result = await pupil.command('PATCH', '/player/model/weights', weightPatch(1.5));
        expect(result.status).toBe(400);
        expect(problem(result).code).toBe('VALIDATION_FAILED');
      });

      await test.step('NaN in the raw body is a malformed request', async () => {
        const version = (await pupil.snapshot()).version;
        const raw = `{"commandId":"${newCommandId()}","expectedStateVersion":${String(version)},"changes":[{"layer":0,"to":0,"from":1,"value":NaN}]}`;
        const result = await pupil.command('PATCH', '/player/model/weights', {}, { rawBody: raw });
        expect(result.status).toBe(400);
        expect(['MALFORMED_REQUEST', 'VALIDATION_FAILED']).toContain(problem(result).code);
      });

      await test.step('output index 7 on a model with three actions', async () => {
        const result = await pupil.command('PATCH', '/player/model/weights', weightPatch(0.5, 7));
        expect(result.status).toBe(422);
        expect(problem(result).code).toBe('WEIGHT_INDEX_OUT_OF_RANGE');
      });

      expect(await versionCount(pupil), 'no version was stored by the refusals').toBe(before);
    },
  );
});

test.describe('A43-3 limits', () => {
  test.use({ pupilCount: 1, sessionStage: 1 });

  test(
    'A43-3 architecture, pack, strategy, balance and repeated purchase are refused',
    { tag: ['@stack', '@acceptance', '@p43'] },
    async ({ session, teacherApi, pupilApis }) => {
      const pupil = only(pupilApis, 'pupil');

      await test.step('stage 1 refusals', async () => {
        const architecture = await pupil.command('PUT', '/player/model/architecture', { hiddenLayerSizes: [16] });
        expect(architecture.status).toBe(422);
        expect(problem(architecture).code).toBe('ARCHITECTURE_NOT_ALLOWED');

        const pack = await pupil.train('train.small', 'EXPLORER');
        expect(pack.status).toBe(422);
        expect(problem(pack).code).toBe('PACK_NOT_AVAILABLE');

        const strategy = await pupil.train('train.demo', 'CAUTIOUS');
        expect(strategy.status).toBe(422);
        expect(problem(strategy).code).toBe('STRATEGY_NOT_ALLOWED');
      });

      expectStatus(await teacherApi.command(session.sessionId, 'unlock'), 200, 'unlock stage 2');

      await test.step('stage 2: both sensors leave 30; a pack of 50 is refused and nothing is charged', async () => {
        expectStatus(await pupil.buySensor('sensor.hazard_ahead'), 200, 'buy hazard sensor');
        expectStatus(await pupil.buySensor('sensor.bonus_side'), 200, 'buy bonus sensor');
        expect((await pupil.snapshot()).walletBalance).toBe(30);

        const poor = await pupil.train('train.medium', 'EXPLORER');
        expect(poor.status).toBe(422);
        expect(problem(poor).code).toBe('INSUFFICIENT_BALANCE');
        expect((await pupil.snapshot()).walletBalance).toBe(30);
      });

      await test.step('a second purchase of a sensor is refused', async () => {
        const again = await pupil.buySensor('sensor.hazard_ahead');
        expect(again.status).toBe(422);
        expect(problem(again).code).toBe('UPGRADE_ALREADY_OWNED');
        expect((await pupil.snapshot()).walletBalance).toBe(30);
      });
    },
  );
});

test.describe('A43-4 permissions and privacy', () => {
  test.use({ pupilCount: 2, sessionStage: 2 });

  test(
    'A43-4 a pupil is not a teacher, not another pupil, needs CSRF; a screen is not a pupil',
    { tag: ['@stack', '@acceptance', '@p43'] },
    async ({ playwright, baseURL, session, pupilApis }) => {
      const a = only(pupilApis.slice(0, 1), 'pupil A');
      const b = only(pupilApis.slice(1, 2), 'pupil B');
      await a.prepare(REF_DIRECT);
      const attempt = await a.runAttempt();
      const modelId = (await a.snapshot()).currentModel.id;

      await test.step('a pupil cookie does not open the teacher routes', async () => {
        expect((await a.get('/admin/me')).status).toBe(401);
        expect([401, 403]).toContain((await a.get(`/admin/sessions/${session.sessionId}/dashboard`)).status);
      });

      await test.step('pupil B cannot read the replay or the model of pupil A', async () => {
        const replay = await b.get(`/player/attempts/${attempt.id}/replay`);
        expect(replay.status).toBe(404);
        const model = await b.get(`/player/model?modelId=${modelId}`);
        expect(model.status).toBe(404);
        expect((await a.get(`/player/attempts/${attempt.id}/replay`)).status, 'A reads the own replay').toBe(200);
      });

      await test.step('a mutation without the CSRF header is refused', async () => {
        const result = await a.command('POST', '/player/attempts', {}, { csrf: false });
        expect(result.status).toBe(403);
        expect(problem(result).code).toBe('CSRF_INVALID');
      });

      await test.step('a screen cookie is not a pupil', async () => {
        const api = await playwright.request.newContext({ baseURL: baseURL ?? '' });
        try {
          expectStatus(await send(api, 'POST', `/screen/${session.sessionId}/access`, { body: { token: session.screenToken } }), 200, 'screen access');
          const result = await send(api, 'POST', '/player/attempts', { body: { commandId: newCommandId(), expectedStateVersion: 0 } });
          expect(result.status).toBe(401);
        } finally {
          await api.dispose();
        }
      });
    },
  );
});

test.describe('A43-5 model versions over nginx with real cookies', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test(
    'A43-5 patch, rollback and diff keep INITIAL, MANUAL_WEIGHTS, ROLLBACK in order',
    { tag: ['@stack', '@acceptance', '@handover'] },
    async ({ pupilApis }) => {
      const pupil = only(pupilApis, 'pupil');
      const initial = (await pupil.snapshot()).currentModel;
      expect(initial.origin).toBe('INITIAL');
      const cols = only(initial.parameters.weights, 'weight matrix').cols;
      const [to, from] = [0, 1];
      const original = initial.parameters.weights[0]?.values[to * cols + from];
      if (original === undefined) throw new Error('weight is missing');
      const patched = original > 0 ? -0.5 : 0.5;

      await test.step('one weight by hand: MANUAL_WEIGHTS', async () => {
        const result = await pupil.command<ModelCommandResponse>('PATCH', '/player/model/weights', weightPatch(patched, to, from));
        expect(expectStatus(result, 200, 'patch').model.origin).toBe('MANUAL_WEIGHTS');
      });

      await test.step('rollback to INITIAL: ROLLBACK with the parameters of INITIAL', async () => {
        const result = await pupil.command<ModelCommandResponse>('POST', '/player/model/rollback', { modelId: initial.id });
        const model = expectStatus(result, 200, 'rollback').model;
        expect(model.origin).toBe('ROLLBACK');
        expect(model.parameters).toEqual(initial.parameters);
      });

      await test.step('the default diff (current against its parent) shows the weight going back', async () => {
        const diff = expectStatus(await pupil.get<ModelDiffResponse>('/player/model/diff'), 200, 'diff');
        expect(diff.comparable).toBe(true);
        expect(diff.changedCount).toBe(1);
        // the diff lists every weight of the matrix; the changed one is the one whose value differs
        const change = only(diff.weights.filter((weight) => weight.delta !== 0), 'changed weight');
        expect([change.layer, change.to, change.from]).toEqual([0, to, from]);
        expect(change.before).toBeCloseTo(patched, 6);
        expect(change.after).toBeCloseTo(original, 6);
      });

      await test.step('versions, newest first', async () => {
        const history = expectStatus(await pupil.get<ModelHistory>('/player/model/versions'), 200, 'versions');
        expect(history.items.map((item) => item.origin)).toEqual(['ROLLBACK', 'MANUAL_WEIGHTS', 'INITIAL']);
      });
    },
  );
});

test.describe('A43-6 pause guards', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test(
    'A43-6 a paused session refuses every mutation and still shows the state',
    { tag: ['@stack', '@acceptance', '@p39'] },
    async ({ session, teacherApi, pupilApis }) => {
      const pupil = only(pupilApis, 'pupil');
      expectStatus(await teacherApi.command(session.sessionId, 'pause'), 200, 'pause');

      await test.step('weights, purchase, training and attempt start answer 409 SESSION_PAUSED', async () => {
        const refused = [
          await pupil.command('PATCH', '/player/model/weights', weightPatch(0.5)),
          await pupil.buySensor('sensor.hazard_ahead'),
          await pupil.train('train.small', 'EXPLORER'),
          await pupil.startAttempt(),
        ];
        for (const result of refused) {
          expect(result.status).toBe(409);
          expect(problem(result).code).toBe('SESSION_PAUSED');
        }
      });

      await test.step('reading still works', async () => {
        expect((await pupil.get('/player/model')).status).toBe(200);
        expect((await pupil.get('/player/me/snapshot')).status).toBe(200);
      });

      await test.step('after resume the same patch passes', async () => {
        expectStatus(await teacherApi.command(session.sessionId, 'resume'), 200, 'resume');
        expectStatus(await pupil.command('PATCH', '/player/model/weights', weightPatch(0.5)), 200, 'patch after resume');
      });
    },
  );
});

test.describe('A48-1 the client draws the texts of the world', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test(
    'A48-1 sensor and action labels of the static check equal the titles of the world',
    { tag: ['@stack', '@acceptance', '@p48'] },
    async ({ teacherApi, pupils, pupilApis }) => {
      const page = only(pupils, 'pupil page');
      const pupil = only(pupilApis, 'pupil');
      await pupil.prepare(REF_HAZARD);
      const snapshot = await pupil.snapshot();
      const play = new PlayPage(page);
      const escape = (text: string): string => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

      await test.step('the session runs the first world of the teacher\'s list', async () => {
        const worlds = expectStatus(await teacherApi.get<WorldList>('/admin/worlds'), 200, 'GET /admin/worlds');
        expect(snapshot.world.worldKey).toBe(only(worlds.items, 'world').worldKey);
      });

      await test.step('every sensor label is a title of an observation of the world', async () => {
        await play.open();
        await play.openTab('Мозок');
        const keys = snapshot.currentModel.architecture.observationKeys;
        expect(keys).toContain('hazard_ahead');
        const check = play.staticCheck();
        await expect(check).toBeVisible();
        // one toggle per sensor, plus the button «Перевірити»
        await expect(check.getByRole('button')).toHaveCount(keys.length + 1);
        for (const key of keys) {
          if (snapshot.world.observations.find((observation) => observation.key === key) === undefined) throw new Error(`no title for ${key}`);
          // the pupil's page draws the Ukrainian text of the world; the REST snapshot carries the server's English one
          const title = worldTitleUk('observations', key);
          await expect(check.getByRole('button', { name: new RegExp(`^${escape(title)}\\s*(увімкнений|вимкнений)$`) })).toHaveCount(1);
        }
      });

      await test.step('the chosen action and every score label are titles of an action of the world', async () => {
        const q = forward(REF_HAZARD, [0, 0, 0, 0, 0]);
        const best = q.indexOf(Math.max(...q));
        const chosenKey = ACTION_KEYS[best];
        if (chosenKey === undefined || snapshot.world.actions.find((action) => action.key === chosenKey) === undefined) throw new Error('no title of the chosen action');
        const chosenTitle = worldTitleUk('actions', chosenKey);
        await play.check().click();
        await expect(play.checkResult()).toHaveText(`Робот обере: ${chosenTitle}`);
        for (const action of snapshot.world.actions) {
          await expect(play.staticCheck().getByRole('listitem').filter({ hasText: new RegExp(`^${escape(worldTitleUk('actions', action.key))}: `) })).toHaveCount(1);
        }
      });
    },
  );
});
