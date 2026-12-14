import type { APIRequest, APIRequestContext } from '@playwright/test';
import { expect } from '@playwright/test';

import { expectStatus, joinAsPupil, newCommandId, send, type JoinOptions, type PupilInfo, type StorageState } from './api';
import { sensorsOf, type ReferenceModel } from './models';
import { POLL, WAIT } from '../support/poll';
import type {
  ApiResult,
  AttemptDto,
  AttemptList,
  DecisionTraceResponse,
  ModelCommandResponse,
  PlayerSnapshot,
  PurchaseResponse,
  StartAttemptResponse,
  TrainResponse,
  TrainingJobDto,
  TrainingStrategy,
} from './types';

/** The three training strategies. */
export type Strategy = TrainingStrategy;
/** The two purchasable sensors of the robotics world. */
export type SensorKey = 'sensor.hazard_ahead' | 'sensor.bonus_side';

/** One pupil's REST client with a request context of its own (own cookies, CSRF cookie and principal). */
export class PupilApi {
  private constructor(
    readonly info: PupilInfo,
    private readonly api: APIRequestContext,
  ) {}

  /** Joins a pupil in a new request context. */
  static async join(playwright: { request: APIRequest }, baseURL: string, joinCode: string, options: JoinOptions): Promise<PupilApi> {
    const api = await playwright.request.newContext({ baseURL });
    try {
      return new PupilApi(await joinAsPupil(api, joinCode, options), api);
    } catch (error) {
      await api.dispose();
      throw error;
    }
  }

  /** `POST /recover` from a fresh context; the answer is returned (its cookie lives in that context only). */
  static async recover(playwright: { request: APIRequest }, baseURL: string, joinCode: string, recoveryCode: string): Promise<ApiResult> {
    const api = await playwright.request.newContext({ baseURL });
    try {
      return await send(api, 'POST', '/recover', { body: { sessionCode: joinCode, recoveryCode } });
    } finally {
      await api.dispose();
    }
  }

  /** The pupil's current cookies, for a browser context. */
  async storageState(): Promise<StorageState> {
    return this.api.storageState();
  }

  /** `GET /player/me/snapshot`; throws on any answer but 200. */
  async snapshot(): Promise<PlayerSnapshot> {
    return expectStatus(await send<PlayerSnapshot>(this.api, 'GET', '/player/me/snapshot'), 200, `snapshot of ${this.info.alias}`);
  }

  /** Any pupil GET under the API prefix. */
  async get<T = unknown>(path: string): Promise<ApiResult<T>> {
    return send<T>(this.api, 'GET', path);
  }

  /**
   * A player command. Fills `commandId` (a new UUID) and `expectedStateVersion` (the snapshot's
   * `version`, read now) unless `opts` gives them. `rawBody` sends that text as it is; `csrf: false`
   * leaves the CSRF header out. The problem body of a refusal is returned.
   */
  async command<T = unknown>(
    method: 'POST' | 'PUT' | 'PATCH',
    path: string,
    body: Record<string, unknown>,
    opts: { commandId?: string; expectedStateVersion?: number; rawBody?: string; csrf?: boolean } = {},
  ): Promise<ApiResult<T>> {
    if (opts.rawBody !== undefined) return send<T>(this.api, method, path, { rawBody: opts.rawBody, ...(opts.csrf === undefined ? {} : { csrf: opts.csrf }) });
    const expectedStateVersion = opts.expectedStateVersion ?? (await this.snapshot()).version;
    return send<T>(this.api, method, path, {
      body: { commandId: opts.commandId ?? newCommandId(), expectedStateVersion, ...body },
      ...(opts.csrf === undefined ? {} : { csrf: opts.csrf }),
    });
  }

  /**
   * Sets every weight and bias of an architecture-`[]` model in one `PATCH /player/model/weights`.
   * Columns are mapped by observation key, so the order the server keeps does not matter.
   *
   * @throws Error when the current model has hidden layers or other inputs than the model
   */
  async setModel(model: ReferenceModel): Promise<ApiResult<ModelCommandResponse>> {
    const snapshot = await this.snapshot();
    const { architecture } = snapshot.currentModel;
    const keys = architecture.observationKeys;
    if (architecture.layers.length !== 2) throw new Error(`${model.name} needs architecture [], the model has ${String(architecture.layers.length - 2)} hidden layers`);
    if (keys.length !== model.observationKeys.length || keys.some((key) => !model.observationKeys.some((own) => own === key))) {
      throw new Error(`${model.name} reads [${model.observationKeys.join(', ')}], the model has [${keys.join(', ')}]`);
    }
    const changes: Record<string, unknown>[] = [];
    model.weights.forEach((row, to) => {
      keys.forEach((key, from) => {
        const column = model.observationKeys.findIndex((own) => own === key);
        changes.push({ layer: 0, to, from, value: row[column] ?? 0 });
      });
    });
    const biasChanges = model.biases.map((value, index) => ({ layer: 0, index, value }));
    return this.command<ModelCommandResponse>('PATCH', '/player/model/weights', { changes, biasChanges }, { expectedStateVersion: snapshot.version });
  }

  /** `POST /player/upgrades` for a sensor. */
  async buySensor(key: SensorKey, opts: { commandId?: string } = {}): Promise<ApiResult<PurchaseResponse>> {
    return this.command<PurchaseResponse>('POST', '/player/upgrades', { upgradeKey: key }, opts);
  }

  /** Buys the sensors the model needs and does not own, then sets the model; asserts every answer is 200. */
  async prepare(model: ReferenceModel): Promise<void> {
    const owned = (await this.snapshot()).ownedUpgradeKeys;
    for (const sensor of sensorsOf(model)) {
      if (!owned.includes(sensor)) expectStatus(await this.buySensor(sensor), 200, `${this.info.alias} buys ${sensor}`);
    }
    expectStatus(await this.setModel(model), 200, `${this.info.alias} sets ${model.name}`);
  }

  /** `POST /player/attempts`. */
  async startAttempt(opts: { commandId?: string } = {}): Promise<ApiResult<StartAttemptResponse>> {
    return this.command<StartAttemptResponse>('POST', '/player/attempts', {}, opts);
  }

  /** Polls the own attempts until the attempt is no longer RUNNING; returns it. */
  async waitAttempt(attemptId: string, timeoutMs: number = WAIT.level2Run): Promise<AttemptDto> {
    const seen: { attempt: AttemptDto | undefined } = { attempt: undefined };
    await expect
      .poll(
        async () => {
          const list = expectStatus(await this.get<AttemptList>('/player/attempts'), 200, 'GET /player/attempts');
          seen.attempt = list.items.find((item) => item.id === attemptId);
          return seen.attempt?.status ?? 'MISSING';
        },
        { intervals: [...POLL.intervals], timeout: timeoutMs, message: `attempt ${attemptId} of ${this.info.alias} settles` },
      )
      .not.toMatch(/RUNNING|MISSING/);
    if (seen.attempt === undefined) throw new Error('attempt vanished');
    return seen.attempt;
  }

  /** Starts a scored run (201 asserted) and waits for it to settle. */
  async runAttempt(): Promise<AttemptDto> {
    const started = expectStatus(await this.startAttempt(), 201, `${this.info.alias} starts an attempt`);
    return this.waitAttempt(started.attempt.id);
  }

  /** `POST /player/train`. */
  async train(packKey: string, strategy: Strategy, opts: { commandId?: string } = {}): Promise<ApiResult<TrainResponse>> {
    return this.command<TrainResponse>('POST', '/player/train', { packKey, strategy }, opts);
  }

  /** Polls `GET /player/train/{jobId}` until COMPLETED, FAILED or CANCELLED; returns the job with its `episodes`. */
  async waitJob(jobId: string, timeoutMs: number = WAIT.job): Promise<TrainingJobDto> {
    const seen: { job: TrainingJobDto | undefined } = { job: undefined };
    await expect
      .poll(
        async () => {
          seen.job = expectStatus(await this.get<TrainingJobDto>(`/player/train/${jobId}`), 200, 'GET /player/train/{jobId}');
          return seen.job.status;
        },
        { intervals: [...POLL.intervals], timeout: timeoutMs, message: `job ${jobId} of ${this.info.alias} finishes` },
      )
      .toMatch(/COMPLETED|FAILED|CANCELLED/);
    if (seen.job === undefined) throw new Error('job vanished');
    return seen.job;
  }

  /** `GET /player/model/trace`: a static observation (values in the order of the model's keys) or a recorded step. */
  async trace(query: { observation?: number[]; modelId?: string; attemptId?: string; stepNo?: number }): Promise<ApiResult<DecisionTraceResponse>> {
    const params = new URLSearchParams();
    if (query.observation !== undefined) params.set('observation', query.observation.join(','));
    if (query.modelId !== undefined) params.set('modelId', query.modelId);
    if (query.attemptId !== undefined) params.set('attemptId', query.attemptId);
    if (query.stepNo !== undefined) params.set('stepNo', String(query.stepNo));
    return this.get<DecisionTraceResponse>(`/player/model/trace?${params.toString()}`);
  }

  /** Releases the request context. */
  async dispose(): Promise<void> {
    await this.api.dispose();
  }
}
