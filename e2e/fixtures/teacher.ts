import type { APIRequest, APIRequestContext } from '@playwright/test';

import {
  expectStatus,
  loginTeacher,
  newCommandId,
  send,
  teacherCredentials,
  type StorageState,
} from './api';
import type { AdminDashboard, AdminSessionList, ApiResult, LeaderboardView, ScreenTokenResponse, SessionSnapshot } from './types';

export type { ApiResult } from './types';

/** A teacher command of a live session. */
export type SessionCommandKind = 'start' | 'pause' | 'resume' | 'unlock' | 'finish' | 'cancel';

/** The teacher's REST client: one request context, logged in once per worker, renewed on demand. */
export class TeacherApi {
  constructor(readonly api: APIRequestContext) {}

  /** Opens a request context of its own (not logged in yet). */
  static async open(playwright: { request: APIRequest }, baseURL: string): Promise<TeacherApi> {
    return new TeacherApi(await playwright.request.newContext({ baseURL }));
  }

  /** Logs in when `GET /admin/me` answers 401 (a case revoked the token, or the first use). */
  async ensureLoggedIn(): Promise<void> {
    const me = await send(this.api, 'GET', '/admin/me');
    if (me.status === 401) await loginTeacher(this.api, teacherCredentials());
    else expectStatus(me, 200, 'GET /admin/me');
  }

  /** The teacher's cookies, for a browser context. */
  async storageState(): Promise<StorageState> {
    return this.api.storageState();
  }

  /** `GET /admin/sessions/{id}/dashboard`; throws on any answer but 200. */
  async dashboard(sessionId: string): Promise<AdminDashboard> {
    return expectStatus(await send<AdminDashboard>(this.api, 'GET', `/admin/sessions/${sessionId}/dashboard`), 200, 'dashboard');
  }

  /** The version of a session now (the sessions list is cheaper than the dashboard and holds the same `SessionSnapshot`). */
  private async version(sessionId: string): Promise<number> {
    const list = expectStatus(await send<AdminSessionList>(this.api, 'GET', '/admin/sessions'), 200, 'GET /admin/sessions');
    const found = list.items.find((item) => item.session.id === sessionId);
    if (found === undefined) throw new Error(`session ${sessionId} is not among the teacher's latest sessions`);
    return found.session.version;
  }

  /**
   * A session command with a fresh `commandId` and the version just read; `unlock` opens `opts.stage` (default 2).
   * The problem body of a refusal is returned, not thrown.
   */
  async command(
    sessionId: string,
    kind: SessionCommandKind,
    opts: { message?: string; commandId?: string; expectedStateVersion?: number; stage?: number } = {},
  ): Promise<ApiResult<SessionSnapshot>> {
    const body: Record<string, unknown> = {
      commandId: opts.commandId ?? newCommandId(),
      expectedStateVersion: opts.expectedStateVersion ?? (await this.version(sessionId)),
    };
    if (kind === 'pause' && opts.message !== undefined) body.message = opts.message;
    if (kind === 'unlock') body.stage = opts.stage ?? 2;
    return send<SessionSnapshot>(this.api, 'POST', `/admin/sessions/${sessionId}/${kind}`, { body });
  }

  /** `POST /admin/sessions/{id}/screen-token`: the old token and its cookies stop working. */
  async rotateScreenToken(sessionId: string): Promise<{ screenToken: string; screenPath: string }> {
    const issued = expectStatus(await send<ScreenTokenResponse>(this.api, 'POST', `/admin/sessions/${sessionId}/screen-token`), 200, 'rotate screen token');
    const url = new URL(issued.screenUrl);
    return { screenToken: issued.screenToken, screenPath: `${url.pathname}${url.search}${url.hash}` };
  }

  /** `GET /screen/{id}/leaderboard` with the admin cookie; throws on any answer but 200. A frame is 30 to 34 KB for 30 pupils. */
  async leaderboard(sessionId: string): Promise<LeaderboardView> {
    return expectStatus(await send<LeaderboardView>(this.api, 'GET', `/screen/${sessionId}/leaderboard`), 200, 'leaderboard');
  }

  /** Any admin GET under the API prefix (the inspector routes). */
  async get<T = unknown>(path: string): Promise<ApiResult<T>> {
    return send<T>(this.api, 'GET', path);
  }

  /** `POST /admin/logout`: revokes every token of the teacher (the answer is returned). */
  async logout(): Promise<ApiResult> {
    return send(this.api, 'POST', '/admin/logout');
  }

  /** Releases the request context. */
  async dispose(): Promise<void> {
    await this.api.dispose();
  }
}
