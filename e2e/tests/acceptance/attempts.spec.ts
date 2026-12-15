import { expectStatus, newCommandId } from '../../fixtures/api';
import { REF_DIRECT } from '../../fixtures/models';
import { expect, test } from '../../fixtures/roles';
import type { AttemptList, ModelCommandResponse, ModelHistory, ProblemDetail, StartAttemptResponse, WalletHistoryResponse } from '../../fixtures/types';
import { HistoryPage } from '../../pages/HistoryPage';
import { PlayPage } from '../../pages/PlayPage';
import { ReplayPage } from '../../pages/ReplayPage';
import { loseNextAnswer } from '../../support/net';
import { POLL, WAIT } from '../../support/poll';

/*
 * Scored runs and idempotency of the pupil's commands: A36-1, A42-1, A42-2.
 * A replayed command must repeat the stored request exactly (the server hashes the whole body, expectedStateVersion
 * included), so the REST replays below pass the version they read before the first send.
 */

test.describe('A36-1 three scored runs per level', () => {
  test.use({ pupilCount: 1, sessionStage: 1 });

  test('A36-1 three runs are kept, the fourth is refused, the next level starts at 0 of 3', { tag: ['@stack', '@acceptance', '@p36'] }, async ({
    pupils,
    pupilApis,
    teacherApi,
    session,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');
    test.setTimeout(150_000);
    const play = new PlayPage(page);
    await play.open();

    const settled = async (attemptNo: number): Promise<void> => {
      await expect
        .poll(
          async () => {
            const list = expectStatus(await pupil.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
            return list.items.find((item) => item.attemptNo === attemptNo)?.status ?? 'MISSING';
          },
          { intervals: [...POLL.intervals], timeout: WAIT.level1Run, message: `run ${String(attemptNo)} settles` },
        )
        .toMatch(/SUCCESS|FAILURE/);
    };

    for (const attemptNo of [1, 2]) {
      await test.step(`run ${String(attemptNo)} through the UI`, async () => {
        await play.startAttempt().click();
        await expect
          .poll(async () => ({ header: await play.attempts().textContent(), alerts: await play.message().allTextContents() }), {
            intervals: [...POLL.intervals],
            timeout: WAIT.live * 3,
            message: 'the header counts the run (the alerts are what the page told the pupil)',
          })
          .toMatchObject({ header: `${String(attemptNo)} з 3` });
        await settled(attemptNo);
        await expect(play.startAttempt()).toHaveText(`Запустити залік (залишилося ${String(3 - attemptNo)})`);
        await expect(play.startAttempt()).toBeEnabled();
      });
    }

    await test.step('the third run uses the last attempt and the level is complete', async () => {
      await play.startAttempt().click();
      await expect(play.attempts()).toHaveText('3 з 3');
      await expect(play.waitingHeading()).toBeVisible({ timeout: WAIT.level1Run });
      await settled(3);
    });

    await test.step('a fourth start is refused with STAGE_NOT_OPEN (409)', async () => {
      const refused = await pupil.startAttempt();
      expect(refused.status).toBe(409);
      expect((refused.body as unknown as ProblemDetail).code).toBe('STAGE_NOT_OPEN');
      const list = expectStatus(await pupil.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
      expect(list.items.map((item) => item.attemptNo).sort()).toEqual([1, 2, 3]);
    });

    await test.step('the history lists attempts 1, 2, 3, each with a replay', async () => {
      const history = new HistoryPage(page);
      await history.open();
      await expect(history.rows()).toHaveCount(3);
      for (const index of [0, 1, 2]) {
        await expect(history.rows().nth(index)).toContainText(`Спроба ${String(index + 1)}`);
        await expect(history.replayLink(index)).toBeVisible();
      }
      await history.openReplay(0);
      await expect(new ReplayPage(page).heading()).toHaveText('Спроба 1');
    });

    await test.step('after the unlock level 2 starts at 0 of 3', async () => {
      expectStatus(await teacherApi.command(session.sessionId, 'unlock'), 200, 'unlock level 2');
      await play.open();
      await expect(play.level('Тренер')).toBeVisible();
      await expect(play.attempts()).toHaveText('0 з 3');
    });
  });
});

test.describe('A42-1 a purchase whose answer is lost', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test('A42-1 a lost answer does not buy twice; replaying the command id repeats the stored answer', { tag: ['@stack', '@acceptance', '@p42'] }, async ({
    pupils,
    pupilApis,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');
    const play = new PlayPage(page);
    const sent: unknown[] = [];
    page.on('request', (request) => {
      if (request.method() === 'POST' && request.url().endsWith('/api/v1/player/upgrades')) sent.push(request.postDataJSON());
    });
    const lost = await loseNextAnswer(page, '**/api/v1/player/upgrades');
    await play.open();
    await play.openTab('Мозок');

    await test.step('the first answer is dropped; the page repeats the same command by itself and the sensor is bought once', async () => {
      await play.buy(/Датчик небезпеки/).click();
      // The command hook resends the same envelope after 1 s, so the pupil ends at "Куплено" without a second press.
      await expect
        .poll(async () => ({ owned: (await pupil.snapshot()).ownedUpgradeKeys, alerts: await play.message().allTextContents() }), {
          intervals: [...POLL.intervals],
          timeout: WAIT.live * 5,
          message: 'the server has the purchase (the alerts are what the page told the pupil)',
        })
        .toMatchObject({ owned: ['sensor.hazard_ahead'] });
      await expect(play.bought(/Датчик небезпеки/)).toBeVisible({ timeout: WAIT.live * 5 });
      expect(lost.lost()).toBe(true);
      await expect(play.message()).toHaveCount(0);
      await expect(play.balance()).toHaveText('60');
      await expect(play.walletRows().filter({ hasText: 'Купівля датчика' })).toHaveCount(1);
    });

    await test.step('the server shows one purchase, balance 60, one UPGRADE version', async () => {
      const wallet = expectStatus(await pupil.get<WalletHistoryResponse>('/player/wallet/transactions'), 200, 'wallet');
      expect(wallet.balance).toBe(60);
      const spends = wallet.transactions.filter((transaction) => transaction.reason === 'UPGRADE_PURCHASE');
      expect(spends).toHaveLength(1);
      expect(spends[0]?.amount).toBe(-40);
      const history = expectStatus(await pupil.get<ModelHistory>('/player/model/versions'), 200, 'versions');
      expect(history.items.filter((version) => version.origin === 'UPGRADE')).toHaveLength(1);
    });

    await test.step('replaying the same command id answers 200 with Idempotent-Replay and changes nothing', async () => {
      const original = sent[0] as { commandId: string; expectedStateVersion: number } | undefined;
      if (original === undefined) throw new Error('the purchase request was not seen');
      const replay = await pupil.command('POST', '/player/upgrades', { upgradeKey: 'sensor.hazard_ahead' }, {
        commandId: original.commandId,
        expectedStateVersion: original.expectedStateVersion,
      });
      expect(replay.status).toBe(200);
      expect(replay.headers['idempotent-replay']).toBe('true');
      const wallet = expectStatus(await pupil.get<WalletHistoryResponse>('/player/wallet/transactions'), 200, 'wallet');
      expect(wallet.balance).toBe(60);
      expect(wallet.transactions.filter((transaction) => transaction.reason === 'UPGRADE_PURCHASE')).toHaveLength(1);
    });
  });
});

test.describe('A42-2 a start sent twice', () => {
  test.use({ pupilCount: 1, sessionStage: 2 });

  test('A42-2 a double click starts one attempt; a replayed start and a replayed weights patch have one effect', { tag: ['@stack', '@acceptance', '@p42'] }, async ({
    pupils,
    pupilApis,
  }) => {
    const [page] = pupils;
    const [pupil] = pupilApis;
    if (page === undefined || pupil === undefined) throw new Error('no pupil');
    await pupil.prepare(REF_DIRECT);
    const play = new PlayPage(page);
    await play.open();

    await test.step('a double click on "Запустити залік" makes one attempt', async () => {
      await play.startAttempt().dblclick();
      await expect(play.resultCard()).toContainText('Робот дійшов до фінішу!', { timeout: WAIT.level2Run });
      await expect(play.attempts()).toHaveText('1 з 3');
      const list = expectStatus(await pupil.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
      expect(list.items).toHaveLength(1);
    });

    await test.step('REST: the same command id twice gives one attempt; another body with that id is COMMAND_ID_REUSED', async () => {
      const commandId = newCommandId();
      const { version } = await pupil.snapshot();
      const first = await pupil.command<StartAttemptResponse>('POST', '/player/attempts', {}, { commandId, expectedStateVersion: version });
      expect(first.status).toBe(201);
      expect(first.headers['idempotent-replay']).toBeUndefined();
      const second = await pupil.command<StartAttemptResponse>('POST', '/player/attempts', {}, { commandId, expectedStateVersion: version });
      expect(second.status).toBe(201);
      expect(second.headers['idempotent-replay']).toBe('true');
      expect(second.body.attempt.id).toBe(first.body.attempt.id);

      const other = await pupil.command('POST', '/player/attempts', {}, { commandId, expectedStateVersion: version + 1 });
      expect(other.status).toBe(409);
      expect((other.body as ProblemDetail).code).toBe('COMMAND_ID_REUSED');

      await pupil.waitAttempt(first.body.attempt.id);
      expect((await pupil.snapshot()).attemptsUsed).toBe(2);
      const list = expectStatus(await pupil.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
      expect(list.items).toHaveLength(2);
    });

    await test.step('REST: the same weights patch twice gives one MANUAL_WEIGHTS version', async () => {
      const count = async (): Promise<number> =>
        expectStatus(await pupil.get<ModelHistory>('/player/model/versions'), 200, 'versions').items.filter((version) => version.origin === 'MANUAL_WEIGHTS').length;
      const before = await count();
      const commandId = newCommandId();
      const { version } = await pupil.snapshot();
      const body = { changes: [{ layer: 0, to: 0, from: 0, value: 0.25 }] };
      const first = await pupil.command<ModelCommandResponse>('PATCH', '/player/model/weights', body, { commandId, expectedStateVersion: version });
      expect(first.status).toBe(200);
      const second = await pupil.command<ModelCommandResponse>('PATCH', '/player/model/weights', body, { commandId, expectedStateVersion: version });
      expect(second.status).toBe(200);
      expect(second.headers['idempotent-replay']).toBe('true');
      expect(second.body.model.id).toBe(first.body.model.id);
      expect(await count()).toBe(before + 1);
    });
  });
});
