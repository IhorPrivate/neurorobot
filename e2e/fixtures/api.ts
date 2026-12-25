import { randomUUID } from 'node:crypto';

import type { APIRequestContext } from '@playwright/test';

import type {
  AdminSessionList,
  ApiResult,
  CreateSessionResponse,
  ProblemDetail,
  SessionSnapshot,
  WorldList,
} from './types';

/**
 * Arranging a test through REST (fast and deterministic); only the behaviour under test goes
 * through the UI. The bodies follow docs/contracts/openapi.yaml (this project never imports frontend/src).
 *
 * Every mutating call reads the CSRF token once per request context (`GET /api/v1/csrf`), sends it in
 * the header `X-XSRF-TOKEN` and carries a fresh `commandId` (UUID) unless the caller gives one. A
 * problem body is returned to the caller (`ApiResult`), never thrown: the cases assert the codes.
 * The helpers of this file that must succeed throw {@link ApiError} with the problem code.
 */

/** Prefix of every REST route, relative to `baseURL`. */
export const API_PREFIX = '/api/v1';

/** Cookies and local storage of one browser context, as `browser.newContext({ storageState })` takes them. */
export type StorageState = Awaited<ReturnType<APIRequestContext['storageState']>>;

/** Teacher account of the stack under test (`NEUROROBOT_AUTH_ADMIN_*` of the backend env file). */
export interface TeacherCredentials {
  username: string;
  password: string;
}

/** What a test needs to know about the session it created. */
export interface SessionInfo {
  /** `SessionSnapshot.id`. */
  sessionId: string;
  /** `SessionSnapshot.code`: what a pupil types or scans. */
  joinCode: string;
  /** Path and fragment of the projector page: `/screen/{sessionId}#token=...`. */
  screenPath: string;
  /** The teacher's cookies after login, for the teacher's browser context. */
  teacherState: StorageState;
  /** The read-only screen token of the fragment of `screenPath` (only `createSession` and `rotateScreenToken` return it). */
  screenToken: string;
  /** Path of the student link, `/player/join?code=XXXXXX` (the path of `CreateSessionResponse.joinUrl`). */
  joinPath: string;
}

/** One pupil joined through the API. */
export interface PupilInfo {
  /** `JoinResponse.participantId`. */
  participantId: string;
  /** Nickname the pupil joined with. */
  alias: string;
  /** `JoinResponse.recoveryCode`. */
  recoveryCode: string;
  /** The pupil's cookies after joining, for the pupil's browser context. */
  pupilState: StorageState;
  /** Name of the pupil's robot. */
  robotName: string;
}

/** Options of {@link createSessionAsTeacher}. */
export interface CreateSessionOptions {
  /** World to play; the default is the first world of `GET /admin/worlds`. */
  worldKey?: string;
  worldVersion?: string;
  /** Start the session (stage 1) after creating it; the default leaves it in the lobby. Implied by `stage` 1 or 2. */
  start?: boolean;
  /** Stage to bring the session to: 0 lobby (default), 1 started, 2 to 5 started and unlocked up to that level. */
  stage?: 0 | 1 | 2 | 3 | 4 | 5;
}

/** Look of a robot: cosmetic only. */
export interface Avatar {
  bodyColor: string;
  eyeStyle: string;
  detail: string;
}

/** Options of {@link joinAsPupil}. */
export interface JoinOptions {
  alias: string;
  /** Default: `Bot <alias>` cut to 20 characters. */
  robotName?: string;
  /** Default: teal, round eyes, antenna. */
  avatar?: Avatar;
  /** Default: a new UUID. */
  commandId?: string;
}

/** Thrown by the helpers that must succeed; carries the status and the problem body of the answer. */
export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly problem: ProblemDetail | undefined,
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

/** A new UUID for a `commandId`. */
export function newCommandId(): string {
  return randomUUID();
}

/** Teacher account from `E2E_ADMIN_USERNAME` and `E2E_ADMIN_PASSWORD`; the defaults are those of `backend.env.example`. */
export function teacherCredentials(): TeacherCredentials {
  return {
    username: process.env.E2E_ADMIN_USERNAME ?? 'teacher',
    password: process.env.E2E_ADMIN_PASSWORD ?? 'change-me-local-only',
  };
}

/** Options of {@link send}. */
export interface SendOptions {
  /** JSON body. */
  body?: Record<string, unknown>;
  /** Exact text to send as the body (a malformed or non-finite number on purpose); wins over `body`. */
  rawBody?: string;
  /** `false` sends no CSRF header (a case about the refusal). Default: true for every method but GET. */
  csrf?: boolean;
}

/** Parses a response body: JSON when it is, the text otherwise, `undefined` when empty. The shape is the contract's, trusted at this one boundary. */
// eslint-disable-next-line @typescript-eslint/no-unnecessary-type-parameters -- the caller names the contract type of the body
function parseBody<T>(text: string): T {
  if (text === '') return undefined as T;
  try {
    return JSON.parse(text) as T;
  } catch {
    return text as T;
  }
}

/**
 * One REST call under {@link API_PREFIX} with the cookies of `api`. Mutations send the CSRF header.
 *
 * @param path - route relative to the prefix, with its query, for example `/player/attempts?stage=1`
 */
export async function send<T = unknown>(
  api: APIRequestContext,
  method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE',
  path: string,
  options: SendOptions = {},
): Promise<ApiResult<T>> {
  const mutation = method !== 'GET';
  const headers: Record<string, string> = options.csrf === false || !mutation ? {} : await csrfHeaders(api);
  const hasBody = options.rawBody !== undefined || options.body !== undefined;
  if (hasBody) headers['Content-Type'] = 'application/json';
  const response = await api.fetch(`${API_PREFIX}${path}`, {
    method,
    headers,
    ...(options.rawBody !== undefined ? { data: options.rawBody } : options.body !== undefined ? { data: options.body } : {}),
  });
  return { status: response.status(), body: parseBody<T>(await response.text()), headers: response.headers() };
}

/** Throws {@link ApiError} unless the result has the status; returns its body. */
export function expectStatus<T>(result: ApiResult<T>, status: number, what: string): T {
  if (result.status !== status) {
    const problem = isProblem(result.body) ? result.body : undefined;
    const code = problem === undefined ? JSON.stringify(result.body) : `${problem.code}${problem.detail === undefined ? '' : ` (${problem.detail})`}`;
    throw new ApiError(`${what}: expected ${String(status)}, got ${String(result.status)} ${code}`, result.status, problem);
  }
  return result.body;
}

function isProblem(body: unknown): body is ProblemDetail {
  return typeof body === 'object' && body !== null && 'code' in body && 'status' in body;
}

/**
 * The CSRF header of a request context. `GET /csrf` runs once per context (it sets the readable
 * cookie `XSRF-TOKEN`); afterwards the token is read from the context's cookie jar, so the header
 * always equals the cookie the context sends, whatever the server rotates.
 */
export async function csrfHeaders(api: APIRequestContext): Promise<Record<string, string>> {
  let token = await readCsrfCookie(api);
  if (token === undefined) {
    const response = await api.get(`${API_PREFIX}/csrf`);
    if (!response.ok()) throw new ApiError(`GET /csrf answered ${String(response.status())}`, response.status(), undefined);
    token = await readCsrfCookie(api);
    if (token === undefined) throw new ApiError('GET /csrf set no XSRF-TOKEN cookie', response.status(), undefined);
  }
  return { 'X-XSRF-TOKEN': token };
}

async function readCsrfCookie(api: APIRequestContext): Promise<string | undefined> {
  const state = await api.storageState();
  return state.cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value;
}

/** Logs the teacher in (`POST /admin/login`); throws on any answer but 200. */
export async function loginTeacher(api: APIRequestContext, credentials: TeacherCredentials = teacherCredentials()): Promise<void> {
  const result = await send(api, 'POST', '/admin/login', { body: { ...credentials } });
  expectStatus(result, 200, 'teacher login');
}

/** Logs in only when `GET /admin/me` answers 401. */
async function ensureLogin(api: APIRequestContext, credentials: TeacherCredentials): Promise<void> {
  const me = await send(api, 'GET', '/admin/me');
  if (me.status === 401) await loginTeacher(api, credentials);
  else expectStatus(me, 200, 'GET /admin/me');
}

/** Runs `action`; when it ends in a 401 (a revoked cookie), logs in and runs it once more. */
async function withLogin<T>(api: APIRequestContext, credentials: TeacherCredentials, action: () => Promise<T>): Promise<T> {
  try {
    return await action();
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      await loginTeacher(api, credentials);
      return action();
    }
    throw error;
  }
}

/** The teacher's sessions, newest first; the live one, if any, is first. */
async function listSessions(api: APIRequestContext): Promise<SessionSnapshot[]> {
  const list = expectStatus(await send<AdminSessionList>(api, 'GET', '/admin/sessions'), 200, 'GET /admin/sessions');
  return list.items.map((item) => item.session);
}

/** Cancels a LOBBY or ACTIVE session with the version just read. */
async function cancelSnapshot(api: APIRequestContext, session: SessionSnapshot): Promise<void> {
  const result = await send(api, 'POST', `/admin/sessions/${session.id}/cancel`, {
    body: { commandId: newCommandId(), expectedStateVersion: session.version },
  });
  expectStatus(result, 200, `cancel session ${session.code}`);
}

/**
 * Cancels the live (LOBBY or ACTIVE) session of the teacher left by a crashed case: the stack allows
 * one per teacher (`ACTIVE_SESSION_EXISTS`). Needs a logged-in context.
 */
export async function ensureNoLiveSession(api: APIRequestContext): Promise<void> {
  const live = (await listSessions(api)).find((session) => session.status === 'LOBBY' || session.status === 'ACTIVE');
  if (live !== undefined) await cancelSnapshot(api, live);
}

/** Path and query/fragment of an absolute URL the API returned (the stack's public base URL is not the test's `baseURL` host in every setup). */
function pathOf(url: string): string {
  const parsed = new URL(url);
  return `${parsed.pathname}${parsed.search}${parsed.hash}`;
}

/**
 * Logs the teacher in (only when `GET /admin/me` answers 401), cancels a live session of an earlier
 * case and creates a session: `POST /admin/sessions`, then `start` and `unlock` as `options` ask.
 *
 * @param api - the teacher's request context; its cookies become `SessionInfo.teacherState`
 */
export async function createSessionAsTeacher(
  api: APIRequestContext,
  credentials: TeacherCredentials = teacherCredentials(),
  options: CreateSessionOptions = {},
): Promise<SessionInfo> {
  await ensureLogin(api, credentials);
  await withLogin(api, credentials, () => ensureNoLiveSession(api));

  let { worldKey, worldVersion } = options;
  if (worldKey === undefined || worldVersion === undefined) {
    const worlds = expectStatus(await send<WorldList>(api, 'GET', '/admin/worlds'), 200, 'GET /admin/worlds');
    const world = worlds.items.find((item) => worldKey === undefined || item.worldKey === worldKey);
    if (world === undefined) throw new Error(`no installed world ${worldKey ?? ''}`);
    worldKey = world.worldKey;
    worldVersion = options.worldVersion ?? world.worldVersion;
  }
  const created = expectStatus(
    await send<CreateSessionResponse>(api, 'POST', '/admin/sessions', { body: { commandId: newCommandId(), worldKey, worldVersion } }),
    201,
    'create session',
  );

  const stage = options.stage ?? (options.start === true ? 1 : 0);
  let snapshot = created.session;
  if (stage >= 1) {
    snapshot = expectStatus(
      await send<SessionSnapshot>(api, 'POST', `/admin/sessions/${snapshot.id}/start`, {
        body: { commandId: newCommandId(), expectedStateVersion: snapshot.version },
      }),
      200,
      'start session',
    );
  }
  for (let next = 2; next <= stage; next += 1) {
    snapshot = expectStatus(
      await send<SessionSnapshot>(api, 'POST', `/admin/sessions/${snapshot.id}/unlock`, {
        body: { commandId: newCommandId(), expectedStateVersion: snapshot.version, stage: next },
      }),
      200,
      `unlock stage ${String(next)}`,
    );
  }

  return {
    sessionId: snapshot.id,
    joinCode: snapshot.code,
    screenPath: pathOf(created.screenUrl),
    teacherState: await api.storageState(),
    screenToken: created.screenToken,
    joinPath: pathOf(created.joinUrl),
  };
}

/** The look a pupil gets when a case does not care. */
const DEFAULT_AVATAR: Avatar = { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' };

/**
 * Joins one pupil: `POST /join`. Use a request context of its own per pupil, because the answer sets
 * that pupil's cookie. Throws on any answer but 201.
 */
export async function joinAsPupil(api: APIRequestContext, joinCode: string, options: JoinOptions): Promise<PupilInfo> {
  const robotName = options.robotName ?? `Bot ${options.alias}`.slice(0, 20).trim();
  const result = await send<{ participantId: string; recoveryCode: string }>(api, 'POST', '/join', {
    body: {
      commandId: options.commandId ?? newCommandId(),
      sessionCode: joinCode,
      alias: options.alias,
      robotName,
      avatar: options.avatar ?? DEFAULT_AVATAR,
    },
  });
  const joined = expectStatus(result, 201, `join as ${options.alias}`);
  return {
    participantId: joined.participantId,
    alias: options.alias,
    recoveryCode: joined.recoveryCode,
    pupilState: await api.storageState(),
    robotName,
  };
}

/**
 * Ends a session the test created, so that runs do not pile up live sessions: cancels it unless it
 * is FINISHED or CANCELLED already; logs in again when a case revoked the teacher's token.
 */
export async function closeSession(api: APIRequestContext, session: SessionInfo, credentials: TeacherCredentials = teacherCredentials()): Promise<void> {
  await withLogin(api, credentials, async () => {
    const current = (await listSessions(api)).find((item) => item.id === session.sessionId);
    if (current !== undefined && (current.status === 'LOBBY' || current.status === 'ACTIVE')) await cancelSnapshot(api, current);
  });
}
