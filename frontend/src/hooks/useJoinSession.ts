import { useCallback, useEffect, useRef, useState } from 'react';

import { type ApiProblem, isApiProblem, newCommandId } from '@/services/httpClient';
import { joinSession, lookupSessionByCode } from '@/services/participantService';
import type { AvatarDto, JoinResponse, SessionLookupResponse } from '@/types';
import { intentFor, isRetryable, type KeptIntent, RETRY_DELAYS_MS } from '@/utils/commandRetry';
import { isSessionCode } from '@/utils/joinValidation';

/** What the pupil enters on the join page. */
export interface JoinForm {
  alias: string;
  robotName: string;
  avatar: AvatarDto;
}

/** Result of `useJoinSession`. */
export interface UseJoinSessionResult {
  /** Public data of the session of the code; null while loading or when the code is unknown. */
  lookup: SessionLookupResponse | null;
  /** Rejects with the `ApiProblem`, or the network error after the resends, once `error` is set; a call while one runs returns that one's promise. */
  join: (form: JoinForm) => Promise<JoinResponse>;
  joining: boolean;
  /** The refused join; else the refused lookup (for example `SESSION_NOT_FOUND`); null for a network error. */
  error: ApiProblem | null;
}

interface Looked {
  code: string;
  lookup: SessionLookupResponse | null;
  error: ApiProblem | null;
}

function wait(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * Looks a session up by its code and joins it. A join that failed without an answer keeps its
 * `commandId`, so the same intent is never counted twice (specification 16.3).
 *
 * @param code - session code of the link or the form
 * @returns the lookup, `join` and its request state
 */
export function useJoinSession(code: string): UseJoinSessionResult {
  const [looked, setLooked] = useState<Looked | null>(null);
  const [joining, setJoining] = useState(false);
  const [joinError, setJoinError] = useState<ApiProblem | null>(null);
  const kept = useRef<KeptIntent | null>(null);
  const running = useRef<Promise<JoinResponse> | null>(null);
  const valid = isSessionCode(code);

  useEffect(() => {
    if (!valid) return;
    let cancelled = false;
    lookupSessionByCode(code).then(
      (lookup) => {
        if (!cancelled) setLooked({ code, lookup, error: null });
      },
      (caught: unknown) => {
        if (!cancelled) setLooked({ code, lookup: null, error: isApiProblem(caught) ? caught : null });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [code, valid]);

  const send = useCallback(
    async (form: JoinForm): Promise<JoinResponse> => {
      setJoining(true);
      setJoinError(null);
      const sessionCode = code;
      const alias = form.alias.trim();
      const robotName = form.robotName.trim();
      const intent = intentFor(kept.current, JSON.stringify({ sessionCode, alias, robotName, avatar: form.avatar }), () => ({
        commandId: newCommandId(),
        expectedStateVersion: null,
      }));
      kept.current = intent;
      try {
        for (let attempt = 0; ; attempt += 1) {
          try {
            const response = await joinSession({ commandId: intent.commandId, sessionCode, alias, robotName, avatar: form.avatar });
            kept.current = null;
            return response;
          } catch (caught: unknown) {
            const delay = RETRY_DELAYS_MS[attempt];
            if (isRetryable(caught) && delay !== undefined) {
              await wait(delay);
              continue;
            }
            if (isApiProblem(caught)) {
              kept.current = null;
              setJoinError(caught);
            }
            throw caught;
          }
        }
      } finally {
        setJoining(false);
      }
    },
    [code],
  );

  // A second join while one runs shares its outcome instead of failing as "Немає зв’язку" (R1-11).
  const join = useCallback(
    (form: JoinForm): Promise<JoinResponse> => {
      if (running.current !== null) return running.current;
      const once = send(form).finally(() => {
        running.current = null;
      });
      running.current = once;
      return once;
    },
    [send],
  );

  const current = valid && looked?.code === code ? looked : null;
  return { lookup: current?.lookup ?? null, join, joining, error: joinError ?? current?.error ?? null };
}
