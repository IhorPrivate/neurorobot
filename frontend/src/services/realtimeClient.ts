import { FEATURE } from '@/constants/features';
import type { NeuroRobotEvent } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * The one STOMP client wrapper (docs/contracts/events.md, docs/architecture.md f.1). Nothing
 * else imports `@stomp/stompjs`. Types and destinations are frozen; `createRealtimeClient`
 * belongs to feature/05-ui-kit.
 */

/** Role of a connection; it selects the cookie the handshake is authenticated with. */
export type RealtimeRole = 'player' | 'admin' | 'screen';

/** State of the socket as the interface shows it. */
export type ConnectionStatus = 'idle' | 'connecting' | 'online' | 'reconnecting' | 'offline';

/** One STOMP connection of one role. */
export interface RealtimeClient {
  /** Current state of the socket. */
  readonly status: ConnectionStatus;
  /** Opens the socket; subscriptions made before or after are (re)established on every connect. */
  connect(): void;
  /** Closes the socket and stops reconnecting. */
  disconnect(): void;
  /** Subscribes to one destination of events.md; returns the unsubscribe function. */
  subscribe(destination: string, onEvent: (event: NeuroRobotEvent) => void): () => void;
  /** Registers a listener of status changes; returns the function that removes it. */
  onStatus(listener: (status: ConnectionStatus) => void): () => void;
}

/**
 * STOMP 1.2 over wss://<host>/ws?role=<role>, heart-beat 10 s, reconnect with backoff 1 s to 10 s.
 *
 * @param role - role of the connection
 */
export function createRealtimeClient(role: RealtimeRole): RealtimeClient {
  return notImplemented(FEATURE.UI_KIT, role);
}

/**
 * Destination of the events everyone in a session receives: `/topic/session.{id}`.
 *
 * @param sessionId - id of the session
 */
export function sessionTopic(sessionId: string): string {
  return `/topic/session.${sessionId}`;
}

/**
 * Destination of the teacher's events: `/topic/admin.{id}`.
 *
 * @param sessionId - id of the session
 */
export function adminTopic(sessionId: string): string {
  return `/topic/admin.${sessionId}`;
}

/**
 * Destination of the projector's events: `/topic/screen.{id}`.
 *
 * @param sessionId - id of the session
 */
export function screenTopic(sessionId: string): string {
  return `/topic/screen.${sessionId}`;
}

/** Destination of the events of one participant (the participant's own queue). */
export const PLAYER_QUEUE = '/user/queue/player' as const;
