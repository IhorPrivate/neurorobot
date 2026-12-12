import { useCallback, useEffect, useRef, useState } from 'react';

import { toApiProblem } from '@/services/authService';
import { type ApiProblem, isApiProblem, newCommandId } from '@/services/httpClient';
import { createSession, listAdminSessions } from '@/services/sessionService';
import type { AdminSessionSummaryDto, CreateSessionResponse } from '@/types';

/** Result of `useAdminSessions`. */
export interface UseAdminSessionsResult {
  sessions: AdminSessionSummaryDto[];
  /** The session that is in the lobby or active, if any. */
  live: AdminSessionSummaryDto | null;
  create: (worldKey: string, worldVersion: string) => Promise<CreateSessionResponse>;
  loading: boolean;
  pending: boolean;
  error: ApiProblem | null;
}

/**
 * The teacher's sessions and creation of a new one. The list is loaded on mount and again after a
 * successful `create`. A `create` that failed without an answer keeps its command id, so the next
 * click repeats the same intent.
 *
 * @returns the sessions, the live one, `create` and the request states
 */
export function useAdminSessions(): UseAdminSessionsResult {
  const [sessions, setSessions] = useState<AdminSessionSummaryDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiProblem | null>(null);
  const commandId = useRef<string | null>(null);
  const busy = useRef(false);

  const load = useCallback(async (): Promise<void> => {
    try {
      const answer = await listAdminSessions();
      setSessions(answer.items);
      setError(null);
    } catch (failure) {
      setError(toApiProblem(failure));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let current = true;
    listAdminSessions().then(
      (answer) => {
        if (!current) return;
        setSessions(answer.items);
        setLoading(false);
      },
      (failure: unknown) => {
        if (!current) return;
        setError(toApiProblem(failure));
        setLoading(false);
      },
    );
    return () => {
      current = false;
    };
  }, []);

  const create = useCallback(
    async (worldKey: string, worldVersion: string): Promise<CreateSessionResponse> => {
      if (busy.current) throw new Error('A session is already being created');
      busy.current = true;
      setPending(true);
      commandId.current ??= newCommandId();
      try {
        const answer = await createSession({ commandId: commandId.current, worldKey, worldVersion });
        commandId.current = null;
        await load();
        return answer;
      } catch (failure) {
        if (isApiProblem(failure)) commandId.current = null;
        throw failure;
      } finally {
        busy.current = false;
        setPending(false);
      }
    },
    [load],
  );

  const live = sessions.find((item) => item.session.status === 'LOBBY' || item.session.status === 'ACTIVE') ?? null;
  return { sessions, live, create, loading, pending, error };
}
