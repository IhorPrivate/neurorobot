import type { APIRequestContext } from '@playwright/test';

/**
 * Arranging a test through REST (fast and deterministic); only the behaviour under test goes
 * through the UI. The skeleton fixes the types and the signatures; feature/16-e2e-acceptance
 * writes the bodies against docs/contracts/openapi.yaml (this project never imports frontend/src).
 *
 * Every mutating call must first read the CSRF token (`GET /api/v1/csrf`), send it in the header
 * `X-XSRF-TOKEN` and carry a fresh `commandId` (UUID).
 */

/** Prefix of every REST route, relative to `baseURL`. */
export const API_PREFIX = '/api/v1';

/** Branch that implements the helpers of this file. */
const OWNER = 'feature/16-e2e-acceptance';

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
}

/** Options of {@link createSessionAsTeacher}. */
export interface CreateSessionOptions {
  /** World to play; the default is the pilot robotics world. */
  worldKey?: string;
  worldVersion?: string;
  /** Start the session (stage 1) after creating it; the default leaves it in the lobby. */
  start?: boolean;
}

/** Options of {@link joinAsPupil}. */
export interface JoinOptions {
  alias: string;
  robotName?: string;
}

/** Teacher account from `E2E_ADMIN_USERNAME` and `E2E_ADMIN_PASSWORD`; the defaults are those of `backend.env.example`. */
export function teacherCredentials(): TeacherCredentials {
  return {
    username: process.env.E2E_ADMIN_USERNAME ?? 'teacher',
    password: process.env.E2E_ADMIN_PASSWORD ?? 'change-me-local-only',
  };
}

function notImplemented(helper: string): never {
  throw new Error(`not implemented: ${helper} (${OWNER})`);
}

/**
 * Logs the teacher in and creates a session: `POST /admin/login`, `POST /admin/sessions`,
 * optionally `POST /admin/sessions/{sessionId}/start`.
 */
export async function createSessionAsTeacher(
  _api: APIRequestContext,
  _credentials: TeacherCredentials = teacherCredentials(),
  _options: CreateSessionOptions = {},
): Promise<SessionInfo> {
  return notImplemented('createSessionAsTeacher');
}

/** Joins one pupil with its own request context: `POST /join`. */
export async function joinAsPupil(_api: APIRequestContext, _joinCode: string, _options: JoinOptions): Promise<PupilInfo> {
  return notImplemented('joinAsPupil');
}

/** Ends a session the test created, so that runs do not pile up live sessions: `POST /admin/sessions/{sessionId}/cancel` or `/finish`. */
export async function closeSession(_api: APIRequestContext, _session: SessionInfo): Promise<void> {
  return notImplemented('closeSession');
}
