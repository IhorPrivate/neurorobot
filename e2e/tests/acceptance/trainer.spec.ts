import { expectStatus } from '../../fixtures/api';
import { forward, REF_DIRECT } from '../../fixtures/models';
import type { PupilApi } from '../../fixtures/pupil';
import { expect, test } from '../../fixtures/roles';
import type { ModelDiffResponse, ModelDto, ModelHistory } from '../../fixtures/types';
import { AdminHomePage } from '../../pages/AdminHomePage';
import { PlayPage } from '../../pages/PlayPage';
import { worldTitleUk } from '../../support/language';
import { POLL, WAIT } from '../../support/poll';

/*
 * Level 2 (Trainer): A34-1, A34-2, A34-3 and A35-1 of the acceptance suite.
 * Numbers on screen: `formatPlain` / `formatSigned` of frontend/src/utils/numberFormat.ts (decimal comma, U+2212).
 */

const ACTION_TITLES = ['Вперед', 'Ліворуч', 'Праворуч'] as const;

function plain(value: number): string {
  const text = Math.abs(value).toFixed(2).replace('.', ',');
  return Number(text.replace(',', '.')) === 0 ? text : `${value < 0 ? '−' : ''}${text}`;
}

function signed(value: number): string {
  const text = Math.abs(value).toFixed(2).replace('.', ',');
  if (Number(text.replace(',', '.')) === 0) return text;
  return `${value < 0 ? '−' : '+'}${text}`;
}

/** The weights of an architecture-`[]` model as rows (actions) and columns (observation keys). */
function paramsOf(model: ModelDto): { weights: number[][]; biases: number[] } {
  const tensor = model.parameters.weights[0];
  if (tensor === undefined) throw new Error('the model has no weights');
  const weights = Array.from({ length: tensor.rows }, (_unused, row) => tensor.values.slice(row * tensor.cols, (row + 1) * tensor.cols));
  return { weights, biases: model.parameters.biases[0] ?? [] };
}

/** Waits until the server has finished a job of the pupil, then until the page says so; a refusal the page showed is part of the failure text. */
async function expectTrained(play: PlayPage, pupil: PupilApi, finishedBefore: string | null = null): Promise<void> {
  await expect
    .poll(
      async () => {
        const last = (await pupil.snapshot()).lastTraining;
        return { job: last !== null && last.id !== finishedBefore ? last.status : null, alerts: await play.message().allTextContents() };
      },
      { intervals: [...POLL.intervals], timeout: WAIT.job, message: 'the server finishes the job (the alerts are what the page told the pupil)' },
    )
    .toMatchObject({ job: 'COMPLETED' });
  await expect(play.trainingStatus('Навчання завершено')).toBeVisible({ timeout: WAIT.live * 2 });
}

test.describe('A34-1 level 2 by hand', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test('A34-1 a hand-set weight is saved as a version, the static check shows it, training shows before and after', { tag: ['@stack', '@acceptance', '@p34'] }, async ({
    pupils,
    pupilApis,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');
    const play = new PlayPage(page);
    await play.open();
    await play.openTab('Мозок');

    const before = expectStatus(await pupil.get<ModelDto>('/player/model'), 200, 'GET /player/model');
    const keys = before.architecture.observationKeys;
    const from = keys.indexOf('goal_ahead');
    const tensor = before.parameters.weights[0];
    if (from < 0 || tensor === undefined) throw new Error('goal_ahead is not an input of the model');
    const saved = tensor.values[from] ?? 0; // row 0 is MOVE_FORWARD
    const target = saved >= 0 ? -0.9 : 0.9;

    await test.step('the weight "Фініш попереду -> Вперед" is set with the editor and saved', async () => {
      await expect(play.weightLab()).toBeVisible();
      await play.setWeight('Фініш попереду', 'Вперед', target);
      await expect(play.draft()).toHaveText('Незбережених змін немає');
      await expect(play.version(/Ваги змінено вручну/)).toBeVisible();
      await page.getByRole('button', { name: 'Закрити' }).click();
    });

    const edited = await test.step('the server holds the value and one MANUAL_WEIGHTS version', async () => {
      await expect
        .poll(async () => expectStatus(await pupil.get<ModelDto>('/player/model'), 200, 'GET /player/model').parameters.weights[0]?.values[from] ?? Number.NaN, {
          intervals: [...POLL.intervals],
          timeout: WAIT.live * 2,
        })
        .toBeCloseTo(target, 2);
      const history = expectStatus(await pupil.get<ModelHistory>('/player/model/versions'), 200, 'GET /player/model/versions');
      expect(history.items.filter((version) => version.origin === 'MANUAL_WEIGHTS')).toHaveLength(1);
      return expectStatus(await pupil.get<ModelDto>('/player/model'), 200, 'GET /player/model');
    });

    await test.step('the static check shows the new arithmetic', async () => {
      const observation = keys.map((key) => (key === 'goal_ahead' ? 1 : 0));
      const expected = forward(paramsOf(edited), observation);
      await play.sensor('Фініш попереду').click();
      await play.check().click();
      await expect(play.checkScores()).toHaveText(ACTION_TITLES.map((title, index) => `${title}: ${plain(expected[index] ?? 0)}`));
    });

    await test.step('after training "Що змінилося у вагах" matches the diff of the trained version', async () => {
      await play.startTraining().click();
      await expectTrained(play, pupil);
      await expect(play.weightChanges()).toBeVisible();

      const job = (await pupil.snapshot()).lastTraining;
      const outputModelId = job?.outputModelId;
      if (job === null || outputModelId === null || outputModelId === undefined) throw new Error('no trained model');
      expect(job.strategy).toBe('EXPLORER');
      const diff = expectStatus(
        await pupil.get<ModelDiffResponse>(`/player/model/diff?from=${job.inputModelId}&to=${job.outputModelId}`),
        200,
        'GET /player/model/diff',
      );
      const byDefault = expectStatus(await pupil.get<ModelDiffResponse>('/player/model/diff'), 200, 'GET /player/model/diff (default)');
      expect(byDefault.toModelId).toBe(job.outputModelId);
      expect(byDefault.fromModelId).toBe(job.inputModelId);
      expect(diff.comparable).toBe(true);
      expect(diff.changedCount).toBeGreaterThan(0);

      await expect(page.getByText(`Змінено значень: ${String(diff.changedCount)}`)).toBeVisible();
      const biggest = [...diff.weights].sort((a, b) => Math.abs(b.delta) - Math.abs(a.delta))[0];
      if (biggest === undefined) throw new Error('the diff lists no weight');
      await expect(page.getByRole('img', { name: 'Схема робота: що змінилося після навчання' })).toContainText(signed(biggest.after));
    });
  });
});

test.describe('A34-2 no reload between actions', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test('A34-2 controls are usable again after a run and after a training job without a reload', { tag: ['@stack', '@acceptance', '@handover'] }, async ({
    pupils,
    pupilApis,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');
    await pupil.prepare(REF_DIRECT);
    const play = new PlayPage(page);
    await play.open();

    await test.step('the first run settles and the start button is back with 2 runs left', async () => {
      await play.startAttempt().click();
      await expect(play.resultCard()).toContainText('Робот дійшов до фінішу!', { timeout: WAIT.level2Run });
      await expect(play.startAttempt()).toHaveText('Запустити залік (залишилося 2)');
      await expect(play.startAttempt()).toBeEnabled();
      await expect(play.running()).toHaveCount(0);
    });

    await test.step('a training job finishes and both training and the weight lab are usable again', async () => {
      await play.openTab('Мозок');
      await expect(play.startTraining()).toBeEnabled();
      await play.startTraining().click();
      await expectTrained(play, pupil);
      await expect(play.startTraining()).toBeEnabled();

      await play.selectEdge('Фініш попереду', 'Вперед');
      await expect(play.editor()).toBeVisible();
      await expect(play.weightSlider()).toBeEnabled();
    });
  });
});

test.describe('A34-3 compare across a sensor purchase', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test('A34-3 versions with different inputs are "not comparable", never "weights unchanged"', { tag: ['@stack', '@acceptance', '@handover'] }, async ({
    pupils,
    pupilApis,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');
    const earlier = (await pupil.snapshot()).currentModel;
    expectStatus(await pupil.buySensor('sensor.hazard_ahead'), 200, 'buy the hazard sensor');

    const play = new PlayPage(page);
    await play.open();
    await play.openTab('Мозок');
    await play.compare(new RegExp(`Версія ${String(earlier.revision)}(?!\\d)`)).click();

    await expect(play.compareSummary(/Ці версії не можна порівняти за вагами/)).toBeVisible();
    await expect(page.getByText('Ваги не змінилися')).toHaveCount(0);

    const diff = expectStatus(await pupil.get<ModelDiffResponse>(`/player/model/diff?from=${earlier.id}`), 200, 'GET /player/model/diff');
    expect(diff.comparable).toBe(false);
  });
});

test.describe('A35-1 three strategies', () => {
  test.use({ pupilCount: 3, sessionStage: 1 });

  test('A35-1 one strategy at level 1, three at level 2; each trains with its own strategy; analytics count 1 / 1 / 1', { tag: ['@stack', '@acceptance', '@p35'] }, async ({
    pupils,
    pupilApis,
    teacher,
    teacherApi,
    session,
  }) => {
    const [page] = pupils;
    const [first, second, third] = pupilApis;
    if (page === undefined || first === undefined || second === undefined || third === undefined) throw new Error('no pupils');
    const play = new PlayPage(page);
    await play.open();

    await test.step('level 1 offers only "Дослідник"', async () => {
      await play.openTab('Мозок');
      await expect(play.strategies()).toHaveCount(3);
      await expect(play.strategy('Дослідник')).toBeEnabled();
      await expect(play.strategy('Обережний')).toBeDisabled();
      await expect(play.strategy('Шукач винагород')).toBeDisabled();
    });

    await test.step('level 2 offers three, each with the description of the world', async () => {
      expectStatus(await teacherApi.command(session.sessionId, 'unlock'), 200, 'unlock level 2');
      await expect(play.level('Тренер')).toBeVisible();
      await play.openTab('Мозок');
      await expect(play.strategy('Дослідник')).toBeEnabled();
      await expect(play.strategy('Обережний')).toBeEnabled();
      await expect(play.strategy('Шукач винагород')).toBeEnabled();
      const world = (await first.snapshot()).world;
      expect(world.strategies).toHaveLength(3);
      // the page shows the Ukrainian text of the world; the REST snapshot carries the server's English one
      for (const strategy of world.strategies) await expect(page.getByText(worldTitleUk('strategies', strategy.strategy), { exact: true })).toBeVisible();
    });

    await test.step('pupil 1 trains "Коротке навчання" with the explorer through the UI, pupils 2 and 3 through REST', async () => {
      await play.pack(/Коротке навчання/).check();
      await play.strategy('Дослідник').check();
      await play.startTraining().click();
      await expectTrained(play, first);

      const cautious = expectStatus(await second.train('train.small', 'CAUTIOUS'), 202, 'train cautious');
      const seeker = expectStatus(await third.train('train.small', 'REWARD_SEEKER'), 202, 'train reward seeker');
      const explorerJob = (await first.snapshot()).lastTraining;
      if (explorerJob === null) throw new Error('no job of pupil 1');

      const jobs = [
        { api: first, id: explorerJob.id, strategy: 'EXPLORER' },
        { api: second, id: cautious.job.id, strategy: 'CAUTIOUS' },
        { api: third, id: seeker.job.id, strategy: 'REWARD_SEEKER' },
      ] as const;
      for (const { api, id, strategy } of jobs) {
        const job = await api.waitJob(id);
        expect(job.status, strategy).toBe('COMPLETED');
        expect(job.strategy).toBe(strategy);
        expect(job.outputModelId, strategy).not.toBeNull();
        const diff = expectStatus(
          await api.get<ModelDiffResponse>(`/player/model/diff?from=${job.inputModelId}&to=${job.outputModelId ?? ''}`),
          200,
          'GET /player/model/diff',
        );
        expect(diff.comparable).toBe(true);
        expect(diff.changedCount, `${strategy} changed some weights`).toBeGreaterThan(0);
      }
    });

    await test.step('the teacher\'s analytics count one of each', async () => {
      await expect
        .poll(async () => (await teacherApi.dashboard(session.sessionId)).analytics.strategyCounts, {
          intervals: [...POLL.intervals],
          timeout: WAIT.live * 3,
        })
        .toEqual({ EXPLORER: 1, CAUTIOUS: 1, REWARD_SEEKER: 1 });

      const home = new AdminHomePage(teacher);
      await home.open();
      for (const label of ['Дослідник', 'Обережний', 'Шукач винагород']) {
        await expect(home.analyticsLine(label)).toHaveText(new RegExp(`${label}\\s*1$`), { timeout: WAIT.live * 3 });
      }
    });
  });
});
