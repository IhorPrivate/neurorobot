import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { SessionSnapshot } from '@/types';
import type { ConnectionStatus } from '@/types/network';

/** The teacher's commands. */
export type ControlKind = 'start' | 'pause' | 'resume' | 'unlock' | 'finish' | 'cancel' | 'rotate';

/** Whether one command can be sent, and if not, why (as text). */
export interface ControlState {
  enabled: boolean;
  reason: string | null;
}

/** State of every command. */
export type ControlStates = Record<ControlKind, ControlState>;

const T = ADMIN_TEXTS.CONTROLS;

/** Reason a command is not allowed in the session's state, or null when it is. */
function stateReason(kind: ControlKind, session: SessionSnapshot): string | null {
  const lobby = session.status === 'LOBBY';
  const active = session.status === 'ACTIVE';
  switch (kind) {
    case 'start':
      return lobby ? null : T.ONLY_LOBBY;
    case 'pause':
      if (!active) return T.ONLY_ACTIVE;
      return session.paused ? T.ALREADY_PAUSED : null;
    case 'resume':
      if (!active) return T.ONLY_ACTIVE;
      return session.paused ? null : T.NOT_PAUSED;
    case 'unlock':
      if (!active) return T.ONLY_ACTIVE;
      return session.stage === 1 ? null : T.ONLY_STAGE_1;
    case 'finish':
      return active ? null : T.ONLY_ACTIVE;
    case 'cancel':
    case 'rotate':
      return lobby || active ? null : T.ONLY_LIVE;
  }
}

/**
 * Availability of every command: by the session state, the connection and a running command.
 *
 * @param session - the session as the dashboard holds it
 * @param connection - state of the socket
 * @param pending - a command is running
 */
export function controlStates(session: SessionSnapshot, connection: ConnectionStatus, pending: boolean): ControlStates {
  const lost = connection === 'connecting' || connection === 'reconnecting' || connection === 'offline';
  const state = (kind: ControlKind): ControlState => {
    const reason = pending ? T.PENDING : lost ? T.OFFLINE : stateReason(kind, session);
    return { enabled: reason === null, reason };
  };
  return {
    start: state('start'),
    pause: state('pause'),
    resume: state('resume'),
    unlock: state('unlock'),
    finish: state('finish'),
    cancel: state('cancel'),
    rotate: state('rotate'),
  };
}
