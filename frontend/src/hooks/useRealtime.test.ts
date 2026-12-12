import { act, renderHook } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { anEvent } from '@/test/uiKitBuilders';

import { useRealtime } from './useRealtime';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

describe('useRealtime', () => {
  beforeEach(() => {
    resetFakeRealtime();
  });

  // Red when the unmount cleanup is omitted: subscriptions stay and the socket is not closed.
  it('T31 useRealtime subscribes every destination on mount, unsubscribes and disconnects on unmount, reports status', () => {
    const onEvent = vi.fn();
    const { result, unmount } = renderHook(() => useRealtime('player', ['/topic/session.s1', '/user/queue/player'], onEvent));
    const client = lastFakeClient();

    expect(client.role).toBe('player');
    expect(client.destinations()).toEqual(['/topic/session.s1', '/user/queue/player']);
    expect(client.connectCalls).toBe(1);
    expect(result.current.status).toBe('idle');
    act(() => {
      client.setStatus('online');
    });
    expect(result.current.status).toBe('online');
    const event = anEvent('session.paused', 6);
    client.emit('/topic/session.s1', event);
    expect(onEvent).toHaveBeenCalledWith(event);

    unmount();

    expect(client.destinations()).toEqual([]);
    expect(client.disconnectCalls).toBe(1);
  });

  // Red when the hook opens a new socket on every render, or keeps a stale handler.
  it('T31b a new handler is used without a new connection; changed destinations open a new connection', () => {
    const first = vi.fn();
    const second = vi.fn();
    const { rerender } = renderHook(({ handler, destinations }) => useRealtime('admin', destinations, handler), {
      initialProps: { handler: first, destinations: ['/topic/admin.s1'] },
    });
    const event = anEvent('participant.status', 6);

    rerender({ handler: second, destinations: ['/topic/admin.s1'] });
    lastFakeClient().emit('/topic/admin.s1', event);

    expect(fakeClients).toHaveLength(1);
    expect(second).toHaveBeenCalledWith(event);
    expect(first).not.toHaveBeenCalled();
    rerender({ handler: second, destinations: ['/topic/admin.s2'] });
    expect(fakeClients).toHaveLength(2);
  });
});
