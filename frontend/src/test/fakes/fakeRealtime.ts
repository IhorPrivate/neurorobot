import type { ConnectionStatus, RealtimeClient, RealtimeRole } from '@/services/realtimeClient';
import type { NeuroRobotEvent } from '@/types';

/*
 * Two fakes of the realtime layer:
 * - `FakeStompClient` replaces `@stomp/stompjs` `Client` (tests of `services/realtimeClient`);
 * - `createFakeRealtimeClient` replaces `createRealtimeClient` (tests of hooks and components).
 */

interface FakeSubscription {
  destination: string;
  callback: (message: { body: string }) => void;
  active: boolean;
}

/** Stand-in of the STOMP `Client`: records subscriptions and lets a test connect, drop and deliver frames. */
export class FakeStompClient {
  static instances: FakeStompClient[] = [];

  brokerURL: string | undefined;
  heartbeatIncoming = 0;
  heartbeatOutgoing = 0;
  reconnectDelay = 0;
  maxReconnectDelay = 0;
  reconnectTimeMode: unknown;
  connected = false;
  activated = false;
  onConnect: (() => void) | undefined;
  onWebSocketClose: (() => void) | undefined;
  onStompError: (() => void) | undefined;
  readonly subscriptions: FakeSubscription[] = [];

  constructor() {
    FakeStompClient.instances.push(this);
  }

  /** The client the wrapper under test has created last. */
  static last(): FakeStompClient {
    const client = FakeStompClient.instances[FakeStompClient.instances.length - 1];
    if (client === undefined) throw new Error('no STOMP client was created');
    return client;
  }

  activate(): void {
    this.activated = true;
  }

  deactivate(): Promise<void> {
    this.activated = false;
    this.connected = false;
    return Promise.resolve();
  }

  subscribe(destination: string, callback: (message: { body: string }) => void): { id: string; unsubscribe: () => void } {
    const entry: FakeSubscription = { destination, callback, active: true };
    this.subscriptions.push(entry);
    return {
      id: `sub-${String(this.subscriptions.length)}`,
      unsubscribe: () => {
        entry.active = false;
      },
    };
  }

  /** The broker accepts the connection. */
  open(): void {
    this.connected = true;
    this.onConnect?.();
  }

  /** The socket breaks; the real client forgets its subscriptions. */
  drop(): void {
    this.connected = false;
    this.subscriptions.forEach((s) => {
      s.active = false;
    });
    this.onWebSocketClose?.();
  }

  /** The broker sends one frame to every live subscription of a destination. */
  deliver(destination: string, body: string): void {
    this.subscriptions.filter((s) => s.active && s.destination === destination).forEach((s) => {
      s.callback({ body });
    });
  }

  /** Subscriptions of a destination that are still live. */
  live(destination: string): number {
    return this.subscriptions.filter((s) => s.active && s.destination === destination).length;
  }
}

/** Stand-in of a `RealtimeClient` for hook and component tests. */
export class FakeRealtimeClient implements RealtimeClient {
  status: ConnectionStatus = 'idle';
  connectCalls = 0;
  disconnectCalls = 0;
  readonly role: RealtimeRole;
  /** The callback the code under test gave for the count of failed opens; a test calls it as the real client would. */
  readonly onFailedOpens: ((failures: number) => void) | undefined;
  private readonly handlers = new Map<symbol, { destination: string; onEvent: (event: NeuroRobotEvent) => void }>();
  private readonly listeners = new Set<(status: ConnectionStatus) => void>();

  constructor(role: RealtimeRole, onFailedOpens?: (failures: number) => void) {
    this.role = role;
    this.onFailedOpens = onFailedOpens;
  }

  connect(): void {
    this.connectCalls += 1;
  }

  disconnect(): void {
    this.disconnectCalls += 1;
  }

  subscribe(destination: string, onEvent: (event: NeuroRobotEvent) => void): () => void {
    const key = Symbol(destination);
    this.handlers.set(key, { destination, onEvent });
    return () => {
      this.handlers.delete(key);
    };
  }

  onStatus(listener: (status: ConnectionStatus) => void): () => void {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  }

  /** Destinations that are subscribed now. */
  destinations(): string[] {
    return Array.from(this.handlers.values()).map((h) => h.destination);
  }

  /** Delivers an event to the subscribers of a destination. */
  emit(destination: string, event: NeuroRobotEvent): void {
    this.handlers.forEach((h) => {
      if (h.destination === destination) h.onEvent(event);
    });
  }

  /** The socket changes state. */
  setStatus(next: ConnectionStatus): void {
    this.status = next;
    this.listeners.forEach((listener) => {
      listener(next);
    });
  }
}

/** Every fake client created through `createFakeRealtimeClient` since the last `resetFakeRealtime`. */
export const fakeClients: FakeRealtimeClient[] = [];

/** Drop-in of `createRealtimeClient`. */
export function createFakeRealtimeClient(role: RealtimeRole, onFailedOpens?: (failures: number) => void): FakeRealtimeClient {
  const client = new FakeRealtimeClient(role, onFailedOpens);
  fakeClients.push(client);
  return client;
}

/** The fake client created last. */
export function lastFakeClient(): FakeRealtimeClient {
  const client = fakeClients[fakeClients.length - 1];
  if (client === undefined) throw new Error('no realtime client was created');
  return client;
}

/** Forgets the clients of the previous test. */
export function resetFakeRealtime(): void {
  fakeClients.length = 0;
  FakeStompClient.instances.length = 0;
}
