import { useCallback, useEffect, useRef, useState } from 'react';

import { COMMAND_TEXTS, PROBLEM_TEXTS } from '@/constants/playerTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { type ApiProblem, isApiProblem, newCommandId } from '@/services/httpClient';
import { intentFor, isRetryable, type KeptIntent, RETRY_DELAYS_MS } from '@/utils/commandRetry';

/** The two fields every player command carries besides its own. */
export interface CommandEnvelope {
  commandId: string;
  expectedStateVersion: number;
}

/** What one command needs. */
export interface PlayerCommandOptions<TInput, TResponse> {
  /** Calls the service with the complete DTO. */
  send: (input: TInput, envelope: CommandEnvelope) => Promise<TResponse>;
  /** The participant state version of the response, reported to the sync rules. */
  stateVersionOf: (response: TResponse) => number;
  /** Applies the response (for example `state/patched`). */
  onSuccess?: (response: TResponse) => void;
}

/** Result of `usePlayerCommand`. */
export interface UsePlayerCommandResult<TInput, TResponse> {
  /** Null: refused, failed or already pending. */
  run: (input: TInput) => Promise<TResponse | null>;
  pending: boolean;
  /** Null for a network error. */
  error: ApiProblem | null;
  /** Text for the pupil from `PROBLEM_TEXTS` or `COMMAND_TEXTS`. */
  message: string | null;
  clear: () => void;
}

const CONFLICTS = new Set<string>(['STATE_VERSION_CONFLICT', 'COMMAND_ID_REUSED']);
const UNAUTHORISED = 401;
const TOO_MANY = 429;
const CONFLICT = 409;
const DEFAULT_RETRY_SECONDS = 1;

function wait(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * The one command pattern of the player app (plan 3.2): a new `commandId` per intent, the state
 * version read at call time, resend after a network error with the same envelope, a refetch on a
 * conflict and one resync after every success so that permissions stay the server's.
 *
 * @param options - the call, the version of its response and the success handler
 */
export function usePlayerCommand<TInput, TResponse>(
  options: PlayerCommandOptions<TInput, TResponse>,
): UsePlayerCommandResult<TInput, TResponse> {
  const { snapshot, refresh } = usePlayerContext();
  const { noteVersions, resync } = useConnectionStatus();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiProblem | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const kept = useRef<KeptIntent | null>(null);
  const busy = useRef(false);
  const alive = useRef(false);
  const latest = useRef({ options, snapshot, refresh, noteVersions, resync });

  useEffect(() => {
    latest.current = { options, snapshot, refresh, noteVersions, resync };
  });
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);

  const clear = useCallback(() => {
    setError(null);
    setMessage(null);
  }, []);

  const run = useCallback(async (input: TInput): Promise<TResponse | null> => {
    const start = latest.current;
    if (busy.current || start.snapshot === null) return null;
    busy.current = true;
    setPending(true);
    setError(null);
    setMessage(null);
    const version = start.snapshot.version;
    // A kept intent is reused only while the state has not moved on: if the lost request did reach
    // the server, the version is higher now and a replay would return the old answer (R1-08).
    const reusable = kept.current !== null && kept.current.expectedStateVersion === version ? kept.current : null;
    const intent = intentFor(reusable, JSON.stringify(input), () => ({
      commandId: newCommandId(),
      expectedStateVersion: version,
    }));
    kept.current = intent;
    const envelope: CommandEnvelope = { commandId: intent.commandId, expectedStateVersion: intent.expectedStateVersion ?? version };
    const finish = (text: string | null, problem: ApiProblem | null): void => {
      busy.current = false;
      if (!alive.current) return;
      setPending(false);
      setMessage(text);
      setError(problem);
    };

    for (let attempt = 0; ; attempt += 1) {
      try {
        const response = await start.options.send(input, envelope);
        kept.current = null;
        const now = latest.current;
        now.noteVersions({ stateVersion: now.options.stateVersionOf(response) });
        now.options.onSuccess?.(response);
        await now.resync();
        finish(null, null);
        return response;
      } catch (caught: unknown) {
        const delay = RETRY_DELAYS_MS[attempt];
        if (isRetryable(caught) && delay !== undefined) {
          await wait(delay);
          continue;
        }
        if (!isApiProblem(caught)) {
          // No answer arrived: keep the envelope, the next run with an equal input reuses it.
          finish(isRetryable(caught) ? COMMAND_TEXTS.NETWORK : null, null);
          return null;
        }
        kept.current = null;
        // A code outside the contract has no text: the pupil still reads that the action failed.
        let text = (PROBLEM_TEXTS as Partial<Record<string, string>>)[caught.code] ?? COMMAND_TEXTS.FAILED;
        if (CONFLICTS.has(caught.code)) {
          await latest.current.resync();
          text = COMMAND_TEXTS.CONFLICT;
        } else if (caught.status === CONFLICT) {
          await latest.current.resync();
        } else if (caught.status === UNAUTHORISED) {
          await latest.current.refresh();
        } else if (caught.status === TOO_MANY) {
          text = COMMAND_TEXTS.RATE_LIMITED(caught.problem.retryAfterSeconds ?? DEFAULT_RETRY_SECONDS);
        }
        finish(text, caught);
        return null;
      }
    }
  }, []);

  return { run, pending, error, message, clear };
}
