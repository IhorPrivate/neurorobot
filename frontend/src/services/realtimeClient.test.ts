import { beforeEach, describe, expect, it, type MockInstance, vi } from 'vitest';

import { FakeStompClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { anEvent } from '@/test/uiKitBuilders';
import type { ConnectionStatus } from '@/types/network';

import {
  adminTopic,
  createRealtimeClient,
  parseEvent,
  PLAYER_QUEUE,
  screenTopic,
  sessionTopic,
} from './realtimeClient';

vi.mock('@stomp/stompjs', async () => {
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { Client: fakes.FakeStompClient, ReconnectionTimeMode: { EXPONENTIAL: 'exponential' } };
});

describe('destinations of events.md', () => {
  const sessionId = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';

  it('builds the session, admin and screen topics of a session', () => {
    expect(sessionTopic(sessionId)).toBe(`/topic/session.${sessionId}`);
    expect(adminTopic(sessionId)).toBe(`/topic/admin.${sessionId}`);
    expect(screenTopic(sessionId)).toBe(`/topic/screen.${sessionId}`);
  });

  it("names the participant's own queue", () => {
    expect(PLAYER_QUEUE).toBe('/user/queue/player');
  });

  // Red when a destination uses another separator or prefix than events.md section 2 (`topic/session-{id}`).
  it('T23 sessionTopic, adminTopic, screenTopic and PLAYER_QUEUE give the exact events.md 2 strings', () => {
    expect([sessionTopic('s1'), adminTopic('s1'), screenTopic('s1'), PLAYER_QUEUE]).toEqual([
      '/topic/session.s1',
      '/topic/admin.s1',
      '/topic/screen.s1',
      '/user/queue/player',
    ]);
  });
});

describe('createRealtimeClient', () => {
  let online: MockInstance<() => boolean>;

  beforeEach(() => {
    resetFakeRealtime();
    online = vi.spyOn(window.navigator, 'onLine', 'get');
    online.mockReturnValue(true);
  });

  const statuses = (client: ReturnType<typeof createRealtimeClient>): ConnectionStatus[] => {
    const seen: ConnectionStatus[] = [];
    client.onStatus((s) => seen.push(s));
    return seen;
  };

  // Red when subscriptions are not made again on a new connect: events stop after the reconnect.
  it('T24 client status goes idle, connecting, online, reconnecting, online; subscriptions are renewed after a reconnect', () => {
    const client = createRealtimeClient('player');
    const seen = statuses(client);
    const onEvent = vi.fn();
    client.subscribe('/topic/session.s1', onEvent);
    const stomp = FakeStompClient.last();
    const body = JSON.stringify(anEvent('session.paused', 6));
    expect(client.status).toBe('idle');

    client.connect();
    stomp.open();
    stomp.deliver('/topic/session.s1', body);
    stomp.drop();
    stomp.open();
    stomp.deliver('/topic/session.s1', body);

    expect(seen).toEqual(['connecting', 'online', 'reconnecting', 'online']);
    expect(onEvent).toHaveBeenCalledTimes(2);
    expect(stomp.live('/topic/session.s1')).toBe(1);
    expect(stomp.brokerURL).toMatch(/\/ws\?role=player$/);
  });

  // Red when a body that is not an envelope of events.md section 3 reaches the handler.
  it('T25 a malformed frame (bad JSON, unknown type) is dropped, the handler is not called; unsubscribe stops delivery', () => {
    const client = createRealtimeClient('admin');
    const onEvent = vi.fn();
    const stop = client.subscribe('/topic/admin.s1', onEvent);
    client.connect();
    const stomp = FakeStompClient.last();
    stomp.open();
    const valid = anEvent('participant.status', 6);
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    const dropped: Array<[string, string]> = [
      ['{not json', 'not JSON'],
      [JSON.stringify({ ...valid, type: 'nope.unknown' }), 'unknown type'],
      ['null', 'not an object'],
      ['7', 'not an object'],
      [JSON.stringify({ ...valid, id: 5 }), 'missing envelope field'],
      [JSON.stringify({ ...valid, data: null }), 'missing data'],
    ];

    dropped.forEach(([body]) => {
      stomp.deliver('/topic/admin.s1', body);
    });

    expect(onEvent).not.toHaveBeenCalled();
    expect(warn).toHaveBeenCalledTimes(dropped.length);
    dropped.forEach(([_body, reason], i) => {
      expect(warn).toHaveBeenNthCalledWith(i + 1, `Realtime frame dropped on /topic/admin.s1: ${reason}`);
    });
    expect(warn.mock.calls.flat().join(' ')).not.toContain(valid.id);

    stomp.deliver('/topic/admin.s1', JSON.stringify(valid));
    expect(onEvent).toHaveBeenCalledWith(valid);

    stop();
    stomp.deliver('/topic/admin.s1', JSON.stringify(valid));
    expect(onEvent).toHaveBeenCalledTimes(1);
    expect(parseEvent(JSON.stringify(valid))).toEqual(valid);
  });

  // Red when a short offline with the socket still open leaves the status on reconnecting for good.
  it('T25i offline then online while the socket stayed open gives online again; with the socket dropped in between it gives reconnecting', () => {
    const open = createRealtimeClient('player');
    const seenOpen = statuses(open);
    open.connect();
    FakeStompClient.last().open();

    window.dispatchEvent(new Event('offline'));
    window.dispatchEvent(new Event('online'));
    expect(seenOpen).toEqual(['connecting', 'online', 'offline', 'online']);
    open.disconnect();

    const dropped = createRealtimeClient('player');
    const seenDropped = statuses(dropped);
    dropped.connect();
    const stomp = FakeStompClient.last();
    stomp.open();
    window.dispatchEvent(new Event('offline'));
    stomp.drop();
    window.dispatchEvent(new Event('online'));

    expect(seenDropped).toEqual(['connecting', 'online', 'offline', 'reconnecting']);
  });

  // Red when the browser going offline is not shown as `offline`, or coming back is not shown as a new attempt.
  it('T25b browser offline and online events move the status to offline and back to reconnecting; a drop while offline is offline', () => {
    const client = createRealtimeClient('player');
    const seen = statuses(client);
    client.connect();
    const stomp = FakeStompClient.last();
    stomp.open();

    online.mockReturnValue(false);
    window.dispatchEvent(new Event('offline'));
    stomp.drop();
    expect(client.status).toBe('offline');
    online.mockReturnValue(true);
    window.dispatchEvent(new Event('online'));

    expect(seen).toEqual(['connecting', 'online', 'offline', 'reconnecting']);
  });

  // Red when connecting without a network is shown as `connecting`, or a second connect() opens a second socket.
  it('T25c connect while the browser is offline is offline; connect twice activates once; disconnect goes idle and stops the client', () => {
    online.mockReturnValue(false);
    const client = createRealtimeClient('screen');
    const seen = statuses(client);

    client.connect();
    client.connect();
    const stomp = FakeStompClient.last();
    client.disconnect();

    expect(seen).toEqual(['offline', 'idle']);
    expect(stomp.activated).toBe(false);
    expect(client.status).toBe('idle');
  });

  // Red when a connection that never reached `online` is reported as `reconnecting`, or a stomp error is ignored.
  it('T25d a drop before the first connect and a STOMP error give connecting, then reconnecting after being online', () => {
    const client = createRealtimeClient('player');
    const seen = statuses(client);
    client.connect();
    const stomp = FakeStompClient.last();

    stomp.drop();
    stomp.open();
    stomp.onStompError?.();

    expect(seen).toEqual(['connecting', 'online', 'reconnecting']);
  });

  // Red when every close is counted (a drop after an open or after disconnect() raises the count), or the open does not reset it.
  it('CT-13 failed opens in a row are reported as 1, 2, 3; an open reports 0; a drop after an open and a close after disconnect() are not counted', () => {
    const reported: number[] = [];
    const client = createRealtimeClient('screen', (failures) => reported.push(failures));
    client.connect();
    const stomp = FakeStompClient.last();

    stomp.drop();
    stomp.drop();
    stomp.drop();
    stomp.open();
    stomp.drop();
    stomp.drop();
    stomp.open();
    client.disconnect();
    stomp.drop();

    expect(reported).toEqual([1, 2, 3, 0, 1, 0]);
  });

  // Red when a page served over https opens a plain ws:// socket.
  it('T25f the socket URL is wss on an https page and ws on an http page', () => {
    const http = createRealtimeClient('screen');
    expect(http).toBeDefined();
    expect(FakeStompClient.last().brokerURL).toMatch(/^ws:\/\//);

    vi.stubGlobal('location', { protocol: 'https:', host: 'play.example' });
    createRealtimeClient('screen');

    expect(FakeStompClient.last().brokerURL).toBe('wss://play.example/ws?role=screen');
    vi.unstubAllGlobals();
  });

  // Red when a drop after disconnect() brings the status back from idle.
  it('T25g a socket drop after disconnect() leaves the status idle', () => {
    const client = createRealtimeClient('player');
    const seen = statuses(client);
    client.connect();
    const stomp = FakeStompClient.last();
    stomp.open();
    client.disconnect();

    stomp.drop();

    expect(seen).toEqual(['connecting', 'online', 'idle']);
  });

  // Red when coming back online before the first connect is shown as reconnecting, or unsubscribe throws while offline.
  it('T25h browser online before the first connect gives connecting; unsubscribe before any connect is harmless', () => {
    online.mockReturnValue(false);
    const client = createRealtimeClient('player');
    const seen = statuses(client);
    const stop = client.subscribe('/topic/session.s1', vi.fn());
    client.connect();
    online.mockReturnValue(true);

    window.dispatchEvent(new Event('online'));

    expect(seen).toEqual(['offline', 'connecting']);
    expect(() => {
      stop();
    }).not.toThrow();
    expect(FakeStompClient.last().live('/topic/session.s1')).toBe(0);
  });

  // Red when a status listener is still called after it was removed.
  it('T25e a removed status listener is not called again', () => {
    const client = createRealtimeClient('player');
    const listener = vi.fn();
    const remove = client.onStatus(listener);
    remove();

    client.connect();

    expect(listener).not.toHaveBeenCalled();
  });
});
