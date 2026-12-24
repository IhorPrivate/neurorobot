import type { PresentationDto } from '@/types';

/** What the lecturer's phone holds of the projector's presentation (feature 24, rules B1 to B9). */
export interface RemoteState {
  /** The presentation as last loaded or confirmed; null before the first load. */
  presentation: PresentationDto | null;
  /** The slide the lecturer moved to since the last load; null when he has not moved. */
  wanted: number | null;
  /** A command is in flight (or its conflict is being resolved by a load). */
  sending: boolean;
  /** The command in flight turns the presentation on or off (a toggle); false for a follow command. */
  toggling: boolean;
  /** The session can no longer be shown (finished, gone or not his). */
  ended: boolean;
  /** The last load followed a refused command: the projector was changed elsewhere. */
  conflict: boolean;
  /** The last command got no answer twice or an unexpected problem; following stops until a retry or a move. */
  failed: { slideIndex: number | null; problem: unknown } | null;
  /** The last read of the presentation failed with this problem; cleared by the next read or a reset. */
  loadFailed: { problem: unknown } | null;
}

/** Changes of `RemoteState`. */
export type RemoteAction =
  /** Another session (or none): start from nothing. */
  | { type: 'reset' }
  /** A read of the projector's presentation; `conflict` after a refused command. */
  | { type: 'loaded'; presentation: PresentationDto; conflict?: boolean }
  /** The read of the presentation failed. */
  | { type: 'loadFailed'; problem: unknown }
  /** The lecturer's phone moved to another slide. */
  | { type: 'moved'; index: number }
  /** A command was sent; `toggle` when it turns the presentation on or off. */
  | { type: 'sending'; toggle?: boolean }
  /** The answer of a command. */
  | { type: 'confirmed'; presentation: PresentationDto }
  /** A command failed without a usable answer. */
  | { type: 'failed'; slideIndex: number | null; problem: unknown }
  /** The lecturer asked to try the failed command again. */
  | { type: 'retry' }
  /** The session ended or is no longer reachable. */
  | { type: 'ended' };

/** State before the first load. */
export const INITIAL_REMOTE: RemoteState = {
  presentation: null,
  wanted: null,
  sending: false,
  toggling: false,
  ended: false,
  conflict: false,
  failed: null,
  loadFailed: null,
};

/** True when `next` is older than the held presentation. */
function isOlder(held: PresentationDto | null, next: PresentationDto): boolean {
  return held !== null && next.version < held.version;
}

/**
 * True when the projector is known not to show the phone's slide: the presentation is on, the last
 * command failed (a follow or a take-off) and the lecturer had moved to another slide than the shown one.
 *
 * @param state - the held state
 */
export function isStale(state: RemoteState): boolean {
  const { presentation, wanted, failed } = state;
  return presentation?.slideIndex != null && failed !== null && wanted !== null && wanted !== presentation.slideIndex;
}

/**
 * Reducer of the remote. A `loaded` or `confirmed` presentation with a lower version than the held
 * one is ignored (a `confirmed` one still ends the sending); `loaded` clears `wanted` and ends the
 * sending; `moved` before the first load is ignored, and one to another slide than the shown one clears the
 * `conflict` notice (joining the projector's slide after a conflict keeps it).
 *
 * @param state - the held state
 * @param action - the change
 */
export function remoteReducer(state: RemoteState, action: RemoteAction): RemoteState {
  switch (action.type) {
    case 'reset':
      return INITIAL_REMOTE;
    case 'loaded':
      if (isOlder(state.presentation, action.presentation)) return state;
      return {
        ...state,
        presentation: action.presentation,
        wanted: null,
        sending: false,
        toggling: false,
        conflict: action.conflict === true,
        failed: null,
        loadFailed: null,
      };
    case 'loadFailed':
      return { ...state, sending: false, toggling: false, loadFailed: { problem: action.problem } };
    case 'moved':
      if (state.presentation === null) return state;
      return { ...state, wanted: action.index, conflict: state.conflict && action.index === state.presentation.slideIndex, failed: null };
    case 'sending':
      return { ...state, sending: true, toggling: action.toggle === true, conflict: false, failed: null };
    case 'confirmed':
      if (isOlder(state.presentation, action.presentation)) {
        return state.sending ? { ...state, sending: false, toggling: false } : state;
      }
      return { ...state, presentation: action.presentation, sending: false, toggling: false, failed: null };
    case 'failed':
      return { ...state, sending: false, toggling: false, failed: { slideIndex: action.slideIndex, problem: action.problem } };
    case 'retry':
      return { ...state, failed: null };
    case 'ended':
      return { ...state, sending: false, toggling: false, ended: true };
  }
}

/**
 * The slide the phone must send now to make the projector follow it (rule B4): only while the
 * presentation is on, nothing is in flight, nothing failed, and the lecturer moved to a slide the
 * projector does not show.
 *
 * @param state - the held state
 * @returns the 0-based slide to send, or undefined when nothing is to be sent
 */
export function slideToSend(state: RemoteState): number | undefined {
  const { presentation, wanted } = state;
  if (presentation?.slideIndex == null) return undefined;
  if (state.sending || state.ended || state.failed !== null || wanted === null) return undefined;
  return wanted === presentation.slideIndex ? undefined : wanted;
}
