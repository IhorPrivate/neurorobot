import { useRef, useState } from 'react';

import { COMMAND_RETRY_DELAY_MS, PAUSE_MESSAGE_MAX } from '@/constants/admin';
import { useAdminContext } from '@/context/AdminContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { type ApiProblem, isApiProblem, newCommandId } from '@/services/httpClient';
import {
  cancelSession,
  finishSession,
  pauseSession,
  resumeSession,
  rotateScreenToken,
  startSession,
  unlockStage,
} from '@/services/sessionService';
import type { ScreenTokenResponse, SessionSnapshot } from '@/types';
import { isUnauthorised } from '@/utils/adminProblems';

/** Result of `useSessionControl`. */
export interface UseSessionControlResult {
  start: () => Promise<void>;
  pause: (message?: string) => Promise<void>;
  resume: () => Promise<void>;
  unlock: () => Promise<void>;
  finish: () => Promise<void>;
  cancel: () => Promise<void>;
  rotateScreen: () => Promise<ScreenTokenResponse>;
  pending: boolean;
  error: ApiProblem | null;
}

type CommandKind = 'start' | 'pause' | 'resume' | 'unlock' | 'finish' | 'cancel';

/** A command id kept after a network error, with the version and body (its intent) it was sent with. */
interface KeptCommand {
  id: string;
  intent: string;
}

/** Waits; the one place the retry delay is spent. */
function pause(ms: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, ms);
  });
}

/**
 * Teacher commands of one session. A command sends `commandId` and the dashboard's session
 * version; the id is kept after a network error (one automatic retry after
 * `COMMAND_RETRY_DELAY_MS`, and a later click with the same version and body sends the same id; a
 * click with another version or body gets a new id) and dropped after an answer.
 * One command runs at a time; a call while one runs sends nothing. Each command rejects with its
 * final error after it was handled here (conflict: resync; 401: sign out).
 *
 * @param sessionId - id of the session
 * @returns the commands and their request state
 */
export function useSessionControl(sessionId: string): UseSessionControlResult {
  const { dashboard, dispatch } = useAdminContext();
  const { resync, noteVersions } = useConnectionStatus();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiProblem | null>(null);
  const busy = useRef(false);
  const commandIds = useRef(new Map<CommandKind, KeptCommand>());

  /** Runs `work` as the only running command; handles an answer with a problem code. */
  const guarded = async <T>(work: () => Promise<T>, onProblem?: (problem: ApiProblem) => Promise<void>): Promise<T> => {
    setPending(true);
    setError(null);
    try {
      return await work();
    } catch (failure) {
      if (isApiProblem(failure)) {
        setError(failure);
        if (isUnauthorised(failure)) dispatch({ type: 'me/loaded', admin: null });
        else await onProblem?.(failure);
      }
      throw failure;
    } finally {
      busy.current = false;
      setPending(false);
    }
  };

  /** Sends one command as the only running one; see the hook's description. */
  const run = async (
    kind: CommandKind,
    send: (id: string, version: number, body: { message?: string }) => Promise<SessionSnapshot>,
    message?: string,
  ): Promise<void> => {
    if (busy.current || dashboard === null || sessionId === '') return;
    busy.current = true;
    const version = dashboard.session.version;
    const trimmed = message?.trim().slice(0, PAUSE_MESSAGE_MAX);
    const body = trimmed === undefined || trimmed === '' ? {} : { message: trimmed };
    // The server answers a known id with another body by COMMAND_ID_REUSED: an id is reused only for the same version and body.
    const intent = `${String(version)}|${body.message ?? ''}`;
    const kept = commandIds.current.get(kind);
    const commandId = kept?.intent === intent ? kept.id : newCommandId();
    commandIds.current.set(kind, { id: commandId, intent });
    await guarded(
      async () => {
        let session: SessionSnapshot;
        try {
          session = await send(commandId, version, body);
        } catch (failure) {
          if (isApiProblem(failure)) throw failure;
          await pause(COMMAND_RETRY_DELAY_MS);
          session = await send(commandId, version, body);
        }
        commandIds.current.delete(kind);
        dispatch({ type: 'session/changed', session });
        noteVersions({ sessionVersion: session.version });
      },
      async (problem) => {
        commandIds.current.delete(kind);
        if (problem.code === 'STATE_VERSION_CONFLICT' || problem.code === 'ILLEGAL_TRANSITION') await resync();
      },
    );
  };

  const base = (id: string, version: number): { commandId: string; expectedStateVersion: number } => ({
    commandId: id,
    expectedStateVersion: version,
  });

  const rotateScreen = async (): Promise<ScreenTokenResponse> => {
    if (busy.current || sessionId === '') throw new Error('A command is already running');
    busy.current = true;
    return guarded(() => rotateScreenToken(sessionId));
  };

  return {
    start: () => run('start', (id, version) => startSession(sessionId, base(id, version))),
    pause: (message) => run('pause', (id, version, body) => pauseSession(sessionId, { ...base(id, version), ...body }), message),
    resume: () => run('resume', (id, version) => resumeSession(sessionId, base(id, version))),
    unlock: () =>
      run('unlock', (id, version) => unlockStage(sessionId, { ...base(id, version), stage: (dashboard?.session.stage ?? 0) + 1 })),
    finish: () => run('finish', (id, version) => finishSession(sessionId, base(id, version))),
    cancel: () => run('cancel', (id, version) => cancelSession(sessionId, base(id, version))),
    rotateScreen,
    pending,
    error,
  };
}
