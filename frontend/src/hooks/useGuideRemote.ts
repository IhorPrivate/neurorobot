import { useCallback, useEffect, useReducer, useRef } from 'react';

import { COMMAND_RETRY_DELAY_MS } from '@/constants/admin';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { useAdminContext } from '@/context/AdminContext';
import { useAdminScope } from '@/context/AdminScopeContext';
import { isApiProblem, newCommandId } from '@/services/httpClient';
import { getScreenSession } from '@/services/screenService';
import { setPresentation } from '@/services/sessionService';
import type { PresentationDto } from '@/types';
import { isUnauthorised, problemText } from '@/utils/adminProblems';
import { intentFor, isRetryable, type KeptIntent } from '@/utils/commandRetry';
import { INITIAL_REMOTE, type RemoteAction, remoteReducer, type RemoteState, slideToSend } from '@/utils/guideRemote';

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
  /** The remote works: on or off, the status text, the one button and the error of a failed command. */
  | {
      kind: 'ready';
      sessionCode: string;
      on: boolean;
      sending: boolean;
      status: string;
      toggleLabel: string;
      onToggle: () => void;
      error: string | null;
      onRetry: (() => void) | null;
    };

/** Problem codes that end the remote for this session (rule B8). */
const ENDING_CODES: ReadonlySet<string> = new Set(['SESSION_FINISHED', 'SESSION_NOT_FOUND', 'FORBIDDEN']);

/** The remote state of one session id, with the problem of its last failed read. */
interface Scoped {
  scope: string | null;
  remote: RemoteState;
  loadProblem: { problem: unknown } | null;
}

type ScopedAction =
  | { scope: string; type: 'remote'; action: RemoteAction }
  | { scope: string; type: 'loadFailed'; problem: unknown };

/** Nothing known of a session yet. */
function fresh(scope: string | null): Scoped {
  return { scope, remote: INITIAL_REMOTE, loadProblem: null };
}

/** Applies an action to the state of its session; an action of another session starts from nothing (rule B2's reset). */
function scopedReducer(state: Scoped, action: ScopedAction): Scoped {
  const base = state.scope === action.scope ? state : fresh(action.scope);
  if (action.type === 'loadFailed') return { ...base, loadProblem: { problem: action.problem } };
  const loadProblem = action.action.type === 'reset' || action.action.type === 'loaded' ? null : base.loadProblem;
  return { ...base, remote: remoteReducer(base.remote, action.action), loadProblem };
}

/** Waits; the one place the resend delay is spent. */
function wait(ms: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, ms);
  });
}

/**
 * The projector remote of `/admin/guide`: reads the presentation of the lecturer's live session,
 * turns it on or off and makes the projector follow every slide change of the phone. One command
 * is in flight at a time and the latest slide wins; a slide the phone had before the load is never
 * sent by itself (the phone adopts the projector's slide instead). Rules B1 to B9 of feature 24.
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

  const [stored, dispatchScoped] = useReducer(scopedReducer, sessionId, fresh);
  const current = stored.scope === sessionId ? stored : fresh(sessionId);
  const { remote } = current;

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
        const screen = await getScreenSession(id);
        if (generation.current !== gen) return;
        const presentation = screen.presentation ?? { slideIndex: null, version: 0 };
        dispatchScoped({ scope: id, type: 'remote', action: { type: 'loaded', presentation, conflict } });
        const slide = presentation.slideIndex;
        if (slide !== null && slide !== latest.current.index) latest.current.onIndexChange(slide);
      } catch (failure: unknown) {
        if (generation.current !== gen) return;
        if (isUnauthorised(failure)) dispatchAdmin({ type: 'me/loaded', admin: null });
        else dispatchScoped({ scope: id, type: 'loadFailed', problem: failure });
      }
    },
    [dispatchAdmin],
  );

  // Single flight is state-derived: every send dispatches `sending` in the same task as its request, so
  // any later render (the follow effect, the toggle, the retry) sees it; `sending` ends only with the
  // answer (`confirmed`, `failed`, `ended`, or `loaded` after a conflict).
  const send = useCallback(
    async (id: string, presentation: PresentationDto, slideIndex: number | null): Promise<void> => {
      const gen = generation.current;
      const alive = (): boolean => generation.current === gen;
      const act = (action: RemoteAction): void => {
        dispatchScoped({ scope: id, type: 'remote', action });
      };
      const version = presentation.version;
      const intent = intentFor(kept.current, `${String(version)}|${String(slideIndex)}`, () => ({
        commandId: newCommandId(),
        expectedStateVersion: version,
      }));
      kept.current = intent;
      const body = { commandId: intent.commandId, expectedStateVersion: version, slideIndex };
      act({ type: 'sending' });
      try {
        let answer: PresentationDto;
        try {
          answer = await setPresentation(id, body);
        } catch (failure: unknown) {
          if (!isRetryable(failure)) throw failure;
          await wait(COMMAND_RETRY_DELAY_MS);
          if (!alive()) return;
          answer = await setPresentation(id, body);
        }
        if (!alive()) return;
        kept.current = null;
        act({ type: 'confirmed', presentation: answer });
      } catch (failure: unknown) {
        if (!alive()) return;
        if (isApiProblem(failure)) kept.current = null;
        if (isUnauthorised(failure)) dispatchAdmin({ type: 'me/loaded', admin: null });
        else if (isApiProblem(failure, 'STATE_VERSION_CONFLICT')) void load(id, true);
        else if (isApiProblem(failure) && ENDING_CODES.has(failure.code)) act({ type: 'ended' });
        else act({ type: 'failed', slideIndex, problem: failure });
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
    dispatchScoped({ scope: sessionId, type: 'remote', action: { type: 'moved', index } });
  }, [index, sessionId]);

  // B4: follow; runs again after every answer, so the latest slide wins.
  const next = slideToSend(remote);
  const { presentation } = remote;
  useEffect(() => {
    if (next === undefined || sessionId === null || presentation === null) return;
    void send(sessionId, presentation, next);
  }, [next, presentation, sessionId, send]);

  const reload = useCallback((): void => {
    if (sessionId === null) return;
    dispatchScoped({ scope: sessionId, type: 'remote', action: { type: 'reset' } });
    void load(sessionId, false);
  }, [sessionId, load]);

  const onToggle = useCallback((): void => {
    if (sessionId === null || presentation === null || remote.sending) return;
    void send(sessionId, presentation, presentation.slideIndex === null ? index : null);
  }, [sessionId, presentation, remote.sending, send, index]);

  const failedSlide = remote.failed;
  const onRetry = useCallback((): void => {
    if (sessionId === null || presentation === null || failedSlide === null) return;
    dispatchScoped({ scope: sessionId, type: 'remote', action: { type: 'retry' } });
    void send(sessionId, presentation, failedSlide.slideIndex);
  }, [sessionId, presentation, failedSlide, send]);

  const texts = ADMIN_TEXTS.GUIDE_REMOTE;
  let view: GuideRemoteView;
  if (sessionId === null) view = { kind: 'none' };
  else if (current.loadProblem !== null) view = { kind: 'failed', message: problemText(current.loadProblem.problem), onRetry: reload };
  else if (remote.ended) view = { kind: 'ended' };
  else if (presentation === null) view = { kind: 'loading' };
  else {
    const on = presentation.slideIndex !== null;
    let status: string = on ? texts.ON : texts.OFF;
    if (remote.conflict) status = texts.CONFLICT;
    else if (remote.sending) status = texts.SENDING;
    view = {
      kind: 'ready',
      sessionCode,
      on,
      sending: remote.sending,
      status,
      toggleLabel: on ? texts.TURN_OFF : texts.TURN_ON,
      onToggle,
      error: failedSlide === null ? null : problemText(failedSlide.problem),
      onRetry: failedSlide === null ? null : onRetry,
    };
  }
  return { view };
}
