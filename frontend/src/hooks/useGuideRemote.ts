import { useCallback, useEffect, useReducer, useRef } from 'react';

import { COMMAND_RETRY_DELAY_MS } from '@/constants/admin';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { useAdminContext } from '@/context/AdminContext';
import { useAdminScope } from '@/context/AdminScopeContext';
import { isApiProblem, newCommandId } from '@/services/httpClient';
import { getPresentation, setPresentation } from '@/services/sessionService';
import type { PresentationDto, ProblemCode } from '@/types';
import { isUnauthorised, problemText } from '@/utils/adminProblems';
import { delay, intentFor, isRetryable, type KeptIntent } from '@/utils/commandRetry';
import { INITIAL_REMOTE, isStale, remoteReducer, slideToSend } from '@/utils/guideRemote';

/** What `GuideRemotePanel` draws. */
export type GuideRemoteView =
  /** No live session: the slides stay on the phone. */
  | { kind: 'none' }
  /** The projector's presentation is being read. */
  | { kind: 'loading' }
  /** The session ended or is not reachable any more. */
  | { kind: 'ended' }
  /** The read failed; `onRetry` reads again. */
  | { kind: 'failed'; message: string; onRetry: () => void }
  /** The remote works: on or off, the status text, the one button (`sending` while a toggle is in flight, `busy` while any command is) and the error of a failed command. */
  | {
      kind: 'ready';
      sessionCode: string;
      on: boolean;
      sending: boolean;
      busy: boolean;
      status: string;
      toggleLabel: string;
      onToggle: () => void;
      error: string | null;
      onRetry: (() => void) | null;
    };

/** Problem codes that end the remote for this session (rule B8), on the read and on a command. */
const ENDING_CODES: ReadonlySet<ProblemCode> = new Set<ProblemCode>(['SESSION_FINISHED', 'SESSION_NOT_FOUND', 'FORBIDDEN']);

/** True for a problem that ends the remote for this session. */
function isEnding(failure: unknown): boolean {
  return isApiProblem(failure) && ENDING_CODES.has(failure.code);
}

/**
 * The projector remote of `/admin/guide`: reads the presentation of the lecturer's live session,
 * turns it on or off and makes the projector follow every slide change of the phone. One command
 * is in flight at a time and the latest slide wins; a slide the phone had before the load is never
 * sent by itself (the phone adopts the projector's slide instead). Rules B1 to B9 of feature 24.
 * `AdminProvider` remounts its subtree when the session id changes (`key` of `ConnectionProvider`),
 * so inside one instance the id only goes from a session to none.
 *
 * @param index - the phone's 0-based slide
 * @param onIndexChange - moves the phone to a slide (used once per load to join the projector)
 * @returns the view of the panel: `none`, `loading`, `ended`, `failed` (with retry) or `ready`
 */
export function useGuideRemote(index: number, onIndexChange: (index: number) => void): { view: GuideRemoteView } {
  const { sessions } = useAdminScope();
  const { dispatch: dispatchAdmin } = useAdminContext();
  const live = sessions.live;
  const sessionId = live?.session.id ?? null;
  const sessionCode = live?.session.code ?? '';

  const [remote, dispatch] = useReducer(remoteReducer, INITIAL_REMOTE);

  /** Grows on every change of the session and on unmount: an answer of an older generation is dropped (B9). */
  const generation = useRef(0);
  const kept = useRef<KeptIntent | null>(null);
  const lastIndex = useRef(index);
  const latest = useRef({ index, onIndexChange });
  useEffect(() => {
    latest.current = { index, onIndexChange };
  });

  const load = useCallback(
    async (id: string, conflict: boolean): Promise<void> => {
      const gen = generation.current;
      try {
        const presentation = await getPresentation(id);
        if (generation.current !== gen) return;
        dispatch({ type: 'loaded', presentation, conflict });
        const slide = presentation.slideIndex;
        if (slide !== null && slide !== latest.current.index) latest.current.onIndexChange(slide);
      } catch (failure: unknown) {
        if (generation.current !== gen) return;
        if (isUnauthorised(failure)) dispatchAdmin({ type: 'me/loaded', admin: null });
        else if (isEnding(failure)) dispatch({ type: 'ended' });
        else dispatch({ type: 'loadFailed', problem: failure });
      }
    },
    [dispatchAdmin],
  );

  // Single flight is state-derived: every send dispatches `sending` in the same task as its request, so
  // any later render (the follow effect, the toggle, the retry) sees it; `sending` ends only with the
  // answer (`confirmed`, `failed`, `ended`, or `loaded` after a conflict).
  const send = useCallback(
    async (id: string, presentation: PresentationDto, slideIndex: number | null, toggle: boolean): Promise<void> => {
      const gen = generation.current;
      const alive = (): boolean => generation.current === gen;
      const version = presentation.version;
      const intent = intentFor(kept.current, `${String(version)}|${String(slideIndex)}`, () => ({
        commandId: newCommandId(),
        expectedStateVersion: version,
      }));
      kept.current = intent;
      const body = { commandId: intent.commandId, expectedStateVersion: version, slideIndex };
      dispatch({ type: 'sending', toggle });
      try {
        let answer: PresentationDto;
        try {
          answer = await setPresentation(id, body);
        } catch (failure: unknown) {
          if (!isRetryable(failure)) throw failure;
          await delay(COMMAND_RETRY_DELAY_MS);
          if (!alive()) return;
          answer = await setPresentation(id, body);
        }
        if (!alive()) return;
        kept.current = null;
        dispatch({ type: 'confirmed', presentation: answer });
      } catch (failure: unknown) {
        if (!alive()) return;
        if (isApiProblem(failure)) kept.current = null;
        if (isUnauthorised(failure)) dispatchAdmin({ type: 'me/loaded', admin: null });
        else if (isApiProblem(failure, 'STATE_VERSION_CONFLICT')) void load(id, true);
        else if (isEnding(failure)) dispatch({ type: 'ended' });
        else dispatch({ type: 'failed', slideIndex, problem: failure });
      }
    },
    [dispatchAdmin, load],
  );

  // B2: a new live session (or none) starts a new generation and reads its presentation.
  useEffect(() => {
    generation.current += 1;
    kept.current = null;
    if (sessionId !== null) void load(sessionId, false);
    return () => {
      generation.current += 1;
    };
  }, [sessionId, load]);

  // B4: every change of the phone's slide is a move; the reducer drops a move before the load.
  useEffect(() => {
    if (index === lastIndex.current || sessionId === null) {
      lastIndex.current = index;
      return;
    }
    lastIndex.current = index;
    dispatch({ type: 'moved', index });
  }, [index, sessionId]);

  // B4: follow; runs again after every answer, so the latest slide wins.
  const next = slideToSend(remote);
  const { presentation } = remote;
  useEffect(() => {
    if (next === undefined || sessionId === null || presentation === null) return;
    void send(sessionId, presentation, next, false);
  }, [next, presentation, sessionId, send]);

  const reload = useCallback((): void => {
    if (sessionId === null) return;
    dispatch({ type: 'reset' });
    void load(sessionId, false);
  }, [sessionId, load]);

  const onToggle = useCallback((): void => {
    if (sessionId === null || presentation === null || remote.sending) return;
    void send(sessionId, presentation, presentation.slideIndex === null ? index : null, true);
  }, [sessionId, presentation, remote.sending, send, index]);

  const failedSlide = remote.failed;
  const onRetry = useCallback((): void => {
    if (sessionId === null || presentation === null || failedSlide === null) return;
    dispatch({ type: 'retry' });
    // a failed toggle is retried as a toggle (the panel says so), a failed follow as a follow
    void send(sessionId, presentation, failedSlide.slideIndex, failedSlide.slideIndex === null || presentation.slideIndex === null);
  }, [sessionId, presentation, failedSlide, send]);

  const texts = ADMIN_TEXTS.GUIDE_REMOTE;
  let view: GuideRemoteView;
  if (sessionId === null) view = { kind: 'none' };
  else if (remote.loadFailed !== null) view = { kind: 'failed', message: problemText(remote.loadFailed.problem), onRetry: reload };
  else if (remote.ended) view = { kind: 'ended' };
  else if (presentation === null) view = { kind: 'loading' };
  else {
    const on = presentation.slideIndex !== null;
    // Each state and its line: a toggle in flight -> SENDING; the answer of a refused command -> CONFLICT;
    // a failed command while the phone is on another slide than the projector -> STALE; else ON or OFF. A follow in flight keeps
    // ON (its answer comes within the live budget; if it fails, STALE replaces it) so the panel stays calm.
    let status: string = on ? texts.ON : texts.OFF;
    if (remote.toggling) status = texts.SENDING;
    else if (remote.conflict) status = texts.CONFLICT;
    else if (isStale(remote)) status = texts.STALE;
    view = {
      kind: 'ready',
      sessionCode,
      on,
      sending: remote.toggling,
      busy: remote.sending,
      status,
      toggleLabel: on ? texts.TURN_OFF : texts.TURN_ON,
      onToggle,
      error: failedSlide === null ? null : problemText(failedSlide.problem),
      onRetry: failedSlide === null ? null : onRetry,
    };
  }
  return { view };
}
