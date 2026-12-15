import { expectStatus } from '../../fixtures/api';
import { forward, REF_BOTH, REF_DIRECT, TURNING } from '../../fixtures/models';
import { expect, test } from '../../fixtures/roles';
import type { AttemptReplay, DecisionTraceResponse, ModelDto, ModelHistory } from '../../fixtures/types';
import { HistoryPage } from '../../pages/HistoryPage';
import { PlayPage } from '../../pages/PlayPage';
import { ReplayPage } from '../../pages/ReplayPage';
import { POLL, WAIT } from '../../support/poll';

/*
 * Level 1 (Architect) and "show math": A33-1, A44-1, A44-2 of the acceptance suite.
 * Scores of the static check and of the replay come from the reference models (plan 6); the numbers are shown
 * with two decimals and a comma (frontend/src/utils/numberFormat.ts, `formatPlain`), a negative one with U+2212.
 */

/** Titles of the three actions as the robotics manifest names them, in the order of `ACTION_KEYS`. */
const ACTION_TITLES = ['Forward', 'Left', 'Right'] as const;

/** `formatPlain(value, 2)` of the frontend: a decimal comma, U+2212 for a negative value, no sign for zero. */
function plain(value: number): string {
  const text = Math.abs(value).toFixed(2).replace('.', ',');
  return Number(text.replace(',', '.')) === 0 ? text : `${value < 0 ? '−' : ''}${text}`;
}

test.describe('A33-1 level 1 on the phone', () => {
  test.use({ pupilCount: 1, sessionStage: 1 });

  test('A33-1 architecture, training with its curve, a scored run and its replay on the phone', { tag: ['@stack', '@acceptance', '@p33'] }, async ({
    pupils,
    pupilApis,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');
    const play = new PlayPage(page);
    await play.open();

    await test.step('the chooser offers the three allowed architectures and 2 hidden neurons is built', async () => {
      await play.openTab('Мозг');
      await expect(play.architectureChoices()).toHaveCount(3);
      await play.architectureChoice(/2 нейрона/).check();
      await play.applyArchitecture().click();
      await expect(play.architectureChoice(/2 нейрона \(сейчас\)/)).toBeVisible();

      // the graph: 4 inputs + 2 hidden + 3 actions
      const graph = play.graph();
      for (const title of ['Wall ahead', 'Finish in front', 'Finish to the left', 'Finish to the right']) {
        await expect(graph.getByText(title, { exact: true })).toBeVisible();
      }
      await expect(graph.getByText('Н1', { exact: true })).toBeVisible();
      await expect(graph.getByText('Н2', { exact: true })).toBeVisible();
      await expect(graph.getByText('Н3', { exact: true })).toHaveCount(0);
      for (const title of ACTION_TITLES) await expect(graph.getByText(title, { exact: true })).toBeVisible();
    });

    await test.step('the server holds the new architecture: 4 + 2 + 3 neurons, 14 connections, one ARCHITECTURE version', async () => {
      await expect
        .poll(async () => expectStatus(await pupil.get<ModelDto>('/player/model'), 200, 'GET /player/model').architecture.layers.map((layer) => layer.units), {
          intervals: [...POLL.intervals],
          timeout: WAIT.live * 2,
        })
        .toEqual([4, 2, 3]);
      const model = expectStatus(await pupil.get<ModelDto>('/player/model'), 200, 'GET /player/model');
      const connections = model.parameters.weights.reduce((sum, tensor) => sum + tensor.values.length, 0);
      expect(connections).toBe(14);
      const history = expectStatus(await pupil.get<ModelHistory>('/player/model/versions'), 200, 'GET /player/model/versions');
      expect(history.items.filter((version) => version.origin === 'ARCHITECTURE')).toHaveLength(1);
    });

    await test.step('the training panel offers the free demo pack and only the explorer strategy', async () => {
      await expect(page.getByRole('group', { name: 'Пакет обучения' }).getByRole('radio')).toHaveCount(1);
      await expect(play.pack(/Demo training/)).toBeChecked();
      await expect(play.strategies()).toHaveCount(3);
      await expect(play.strategy('Исследователь')).toBeEnabled();
      await expect(play.strategy('Исследователь')).toBeChecked();
      await expect(play.strategy('Осторожный')).toBeDisabled();
      await expect(play.strategy('Ориентированный на награду')).toBeDisabled();
    });

    await test.step('training ends, with the summary and the curve of the finished job', async () => {
      await play.startTraining().click();
      await expect
        .poll(async () => ({ job: (await pupil.snapshot()).lastTraining?.status ?? null, alerts: await play.message().allTextContents() }), {
          intervals: [...POLL.intervals],
          timeout: WAIT.job,
          message: 'the server finishes the job (the alerts are what the page told the pupil)',
        })
        .toMatchObject({ job: 'COMPLETED' });
      await expect(play.trainingStatus('Обучение завершено')).toBeVisible({ timeout: WAIT.live * 2 });
      await expect(play.trainingSummary()).toBeVisible();
      await expect(play.trainingChart()).toBeVisible();

      const job = (await pupil.snapshot()).lastTraining;
      expect(job?.status).toBe('COMPLETED');
      if (job === null) throw new Error('no finished job');
      const finished = await pupil.waitJob(job.id);
      expect(finished.episodes?.length ?? 0).toBeGreaterThan(0);
    });

    await test.step('a scored run settles and shows its result card', async () => {
      await play.openTab('Карта');
      await play.startAttempt().click();
      await expect(play.resultCard()).toContainText(/Робот дошёл до финиша!|Нейросеть попробовала другой маршрут/, { timeout: WAIT.level1Run });
      await expect(play.attempts()).toHaveText('1 из 3');
    });

    await test.step('the history lists the attempt and its replay opens', async () => {
      await play.openTab('История');
      const history = new HistoryPage(page);
      await expect(history.rows()).toHaveCount(1);
      await history.openReplay(0);
      await expect(new ReplayPage(page).heading()).toHaveText('Попытка 1');
    });
  });
});

test.describe('A44-1 show math of the static check', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test('A44-1 the static check shows the numbers of the model, the bonus sensor is a signed group', { tag: ['@stack', '@acceptance', '@p44'] }, async ({
    pupils,
    pupilApis,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');
    await pupil.prepare(REF_DIRECT);
    const play = new PlayPage(page);
    await play.open();
    await play.openTab('Мозг');

    await test.step('only "Finish in front" on: the scores equal forward(REF_DIRECT, [0,1,0,0]) and the REST trace', async () => {
      const observation = [0, 1, 0, 0];
      const expected = forward(REF_DIRECT, observation);
      expect(expected).toEqual([0.5, 0.05, 0]);

      await play.sensor('Finish in front').click();
      await expect(play.sensor('Finish in front')).toHaveAttribute('aria-pressed', 'true');
      await play.check().click();
      await expect(play.checkResult()).toHaveText('Робот выберет: Forward');
      await expect(play.checkScores()).toHaveText(ACTION_TITLES.map((title, index) => `${title}: ${plain(expected[index] ?? 0)}`));
      await expect(play.checkScores()).toHaveText(['Forward: 0,50', 'Left: 0,05', 'Right: 0,00']);

      const trace = expectStatus(await pupil.trace({ observation }), 200, 'GET /player/model/trace');
      expect(trace.chosenAction).toBe('MOVE_FORWARD');
      trace.actionScores.forEach((score, index) => {
        expect(score.value).toBeCloseTo(expected[index] ?? Number.NaN, 2);
      });
    });

    await test.step('with the bonus sensor, "Bonus beside" is a group of -1, 0, +1 with 0 chosen', async () => {
      await pupil.prepare(REF_BOTH);
      await page.reload();
      await play.openTab('Мозг');

      const group = play.staticCheck().getByRole('group', { name: 'Bonus beside' });
      await expect(group.getByRole('button')).toHaveText(['−1', '0', '+1']);
      await expect(play.sensorChoice('Bonus beside', '0')).toHaveAttribute('aria-pressed', 'true');
    });

    await test.step('"Finish to the left" on and bonus -1: action and scores equal forward(REF_BOTH, [0,0,1,0,0,-1])', async () => {
      const observation = [0, 0, 1, 0, 0, -1];
      const expected = forward(REF_BOTH, observation);
      await play.sensor('Finish to the left').click();
      await play.sensorChoice('Bonus beside', '−1').click();
      await expect(play.sensorChoice('Bonus beside', '−1')).toHaveAttribute('aria-pressed', 'true');
      await play.check().click();

      const best = expected.indexOf(Math.max(...expected));
      await expect(play.checkResult()).toHaveText(`Робот выберет: ${ACTION_TITLES[best] ?? ''}`);
      await expect(play.checkScores()).toHaveText(ACTION_TITLES.map((title, index) => `${title}: ${plain(expected[index] ?? 0)}`));

      const trace = expectStatus<DecisionTraceResponse>(await pupil.trace({ observation }), 200, 'GET /player/model/trace');
      expect(trace.chosenAction).toBe(['MOVE_FORWARD', 'MOVE_LEFT', 'MOVE_RIGHT'][best]);
      trace.actionScores.forEach((score, index) => {
        expect(score.value).toBeCloseTo(expected[index] ?? Number.NaN, 2);
      });
    });
  });
});

test.describe('A44-2 math of a recorded step', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test('A44-2 the replay math of a step is the frozen model of the attempt, not the current one', { tag: ['@stack', '@acceptance', '@p44'] }, async ({
    pupils,
    pupilApis,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');

    const run = await test.step('a REF_DIRECT run settles, then the model becomes TURNING', async () => {
      await pupil.prepare(REF_DIRECT);
      const attempt = await pupil.runAttempt();
      expect(attempt.status).toBe('SUCCESS');
      expect(attempt.simulatedTicks).toBe(REF_DIRECT.expected.ticks);
      expectStatus(await pupil.setModel(TURNING), 200, 'set TURNING');
      return attempt;
    });

    const replay = expectStatus(await pupil.get<AttemptReplay>(`/player/attempts/${run.id}/replay`), 200, 'GET replay');

    // Step 3 when the two models differ there, else the first step where they do (a step where the turning weights do not matter proves nothing).
    const differs = (stepNo: number): boolean => {
      const observation = replay.steps[stepNo - 1]?.observation ?? [];
      const frozen = forward(REF_DIRECT, observation);
      const current = forward(TURNING, observation);
      return frozen.some((value, index) => Math.abs(value - (current[index] ?? 0)) > 0.01);
    };
    const candidates = [3, ...replay.steps.map((_step, index) => index + 1)];
    const stepNo = candidates.find((candidate) => candidate <= replay.steps.length && differs(candidate));
    if (stepNo === undefined) throw new Error('no step where REF_DIRECT and TURNING differ');
    const step = replay.steps[stepNo - 1];
    if (step === undefined) throw new Error('no step');
    const expected = forward(REF_DIRECT, step.observation);

    await test.step('the REST trace of the recorded step equals the frozen model, and so does the recorded step', async () => {
      const trace = expectStatus(await pupil.trace({ attemptId: run.id, stepNo }), 200, 'GET /player/model/trace by attempt');
      trace.actionScores.forEach((score, index) => {
        expect(score.value).toBeCloseTo(expected[index] ?? Number.NaN, 2);
      });
      step.qValues.forEach((value, index) => {
        expect(value).toBeCloseTo(expected[index] ?? Number.NaN, 2);
      });
    });

    await test.step(`the replay page shows step ${String(stepNo)} and its math with the same numbers`, async () => {
      const replayPage = new ReplayPage(page);
      await replayPage.open(run.id);
      await expect(replayPage.heading()).toHaveText('Попытка 1');
      await replayPage.goToStep(stepNo);
      await expect(replayPage.position()).toHaveText(`Шаг ${String(stepNo)} из ${String(replay.steps.length)}`);
      await expect(replayPage.stepScores()).toHaveCount(3);
      for (const [index, title] of ACTION_TITLES.entries()) {
        await expect(replayPage.stepScores().nth(index)).toHaveText(new RegExp(`^${title}\\s*${plain(expected[index] ?? 0)}`));
      }

      await replayPage.mathToggle().click();
      await expect(replayPage.mathScores()).toHaveCount(3);
      for (const [index, title] of ACTION_TITLES.entries()) {
        await expect(replayPage.mathScores().nth(index)).toContainText(`${title}: ${plain(expected[index] ?? 0)}`);
      }
    });
  });
});
