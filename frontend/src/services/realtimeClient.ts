import { Client, ReconnectionTimeMode, type StompSubscription } from '@stomp/stompjs';

import { WS_PATH } from '@/constants/api';
import { EVENT_TYPES } from '@/constants/events';
import type { NeuroRobotEvent } from '@/types';
import type { ConnectionStatus } from '@/types/network';

export type { ConnectionStatus };

/*
 * The one STOMP client wrapper (docs/contracts/events.md, docs/architecture.md f.1). Nothing
 * else imports `@stomp/stompjs`. Types and destinations are frozen.
 */

/** Role of a connection; it selects the cookie the handshake is authenticated with. */
export type RealtimeRole = 'player' | 'admin' | 'screen';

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

const HEART_BEAT_MS = 10_000;
const RECONNECT_FIRST_MS = 1_000;
const RECONNECT_MAX_MS = 10_000;

/**
 * Parses one message body; a body that is not an event envelope of events.md section 3 gives null.
 *
 * @param body - text of the STOMP message
 */
export function parseEvent(body: string): NeuroRobotEvent | null {
  const frame = readFrame(body);
  return typeof frame === 'string' ? null : frame;
}

/** The event of a frame, or why it is dropped (never containing the body). */
function readFrame(body: string): NeuroRobotEvent | string {
  let value: unknown;
  try {
    value = JSON.parse(body);
  } catch {
    return 'not JSON';
  }
  if (typeof value !== 'object' || value === null) return 'not an object';
  const { id, type, at, sessionVersion, data } = value as Record<string, unknown>;
  if (typeof id !== 'string' || typeof at !== 'string' || typeof sessionVersion !== 'number') return 'missing envelope field';
  if (!EVENT_TYPES.some((name) => name === type)) return 'unknown type';
  if (typeof data !== 'object' || data === null) return 'missing data';
  // The envelope fields are checked above; the payload is trusted to be our own backend's (arch f.1).
  return value as NeuroRobotEvent;
}

function socketUrl(role: RealtimeRole): string {
  const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws';
  return `${scheme}://${window.location.host}${WS_PATH}?role=${role}`;
}

/**
 * STOMP 1.2 over wss://<host>/ws?role=<role>, heart-beat 10 s, reconnect with backoff 1 s to 10 s.
 *
 * @param role - role of the connection
 * @param onFailedOpens - receives the number of failed opens in a row after each one, and 0 after a successful open
 */
export function createRealtimeClient(role: RealtimeRole, onFailedOpens?: (failures: number) => void): RealtimeClient {
  const subscriptions = new Map<symbol, { destination: string; onEvent: (event: NeuroRobotEvent) => void }>();
  const live = new Map<symbol, StompSubscription>();
  const listeners = new Set<(status: ConnectionStatus) => void>();
  let status: ConnectionStatus = 'idle';
  let active = false;
  let wasOnline = false;
  let opened = false;
  let failedOpens = 0;

  const setStatus = (next: ConnectionStatus): void => {
    if (next === status) return;
    status = next;
    listeners.forEach((listener) => {
      listener(next);
    });
  };

  const client = new Client();
  client.brokerURL = socketUrl(role);
  client.heartbeatIncoming = HEART_BEAT_MS;
  client.heartbeatOutgoing = HEART_BEAT_MS;
  client.reconnectDelay = RECONNECT_FIRST_MS;
  client.maxReconnectDelay = RECONNECT_MAX_MS;
  client.reconnectTimeMode = ReconnectionTimeMode.EXPONENTIAL;

  const attach = (key: symbol): void => {
    const entry = subscriptions.get(key);
    if (!entry || !client.connected || live.has(key)) return;
    live.set(
      key,
      client.subscribe(entry.destination, (message) => {
        const frame = readFrame(message.body);
        // Dropped, but visible: contract drift between backend and client must not stay silent.
        if (typeof frame === 'string') console.warn(`Realtime frame dropped on ${entry.destination}: ${frame}`);
        else entry.onEvent(frame);
      }),
    );
  };

  const lost = (): void => {
    live.clear();
    if (!active) return;
    if (!navigator.onLine) setStatus('offline');
    else setStatus(wasOnline ? 'reconnecting' : 'connecting');
  };

  client.onConnect = () => {
    wasOnline = true;
    opened = true;
    failedOpens = 0;
    onFailedOpens?.(0);
    live.clear();
    for (const key of subscriptions.keys()) attach(key);
    setStatus('online');
  };
  client.onWebSocketClose = () => {
    // A close before any CONNECTED frame is a failed open (a refused handshake or a dead server).
    if (active && !opened) {
      failedOpens += 1;
      onFailedOpens?.(failedOpens);
    }
    opened = false;
    lost();
  };
  client.onStompError = lost;

  const onBrowserOffline = (): void => {
    if (active) setStatus('offline');
  };
  const onBrowserOnline = (): void => {
    if (!active || status !== 'offline') return;
    // The socket may have stayed open through a short drop: no onConnect follows then.
    if (client.connected) setStatus('online');
    else setStatus(wasOnline ? 'reconnecting' : 'connecting');
  };

  return {
    get status(): ConnectionStatus {
      return status;
    },
    connect(): void {
      if (active) return;
      active = true;
      window.addEventListener('offline', onBrowserOffline);
      window.addEventListener('online', onBrowserOnline);
      setStatus(navigator.onLine ? 'connecting' : 'offline');
      client.activate();
    },
    disconnect(): void {
      active = false;
      window.removeEventListener('offline', onBrowserOffline);
      window.removeEventListener('online', onBrowserOnline);
      live.clear();
      void client.deactivate();
      setStatus('idle');
    },
    subscribe(destination, onEvent): () => void {
      const key = Symbol(destination);
      subscriptions.set(key, { destination, onEvent });
      attach(key);
      return () => {
        subscriptions.delete(key);
        const handle = live.get(key);
        live.delete(key);
        if (handle && client.connected) handle.unsubscribe();
      };
    },
    onStatus(listener): () => void {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
  };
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
