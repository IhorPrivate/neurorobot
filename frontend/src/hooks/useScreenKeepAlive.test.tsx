import { renderHook } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { type ConnectionContextValue, ConnectionProvider } from '@/context/ConnectionContext';
import { ScreenContext } from '@/context/ScreenContext';
import { aScreenSession } from '@/test/screenBuilders';
import type { ConnectionStatus } from '@/types/network';
import type { SessionStatus } from '@/types';

import { useScreenKeepAlive } from './useScreenKeepAlive';

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
});
afterEach(() => {
  vi.useRealTimers();
});

interface Setup {
  resync: ReturnType<typeof vi.fn<() => Promise<void>>>;
  unmount: () => void;
}

function setup(status: ConnectionStatus, session: SessionStatus, synced: boolean): Setup {
  const resync = vi.fn<() => Promise<void>>(() => Promise.resolve());
  const value: ConnectionContextValue = {
    status,
    syncing: false,
    lastSyncAt: synced ? '2026-12-10T09:00:00Z' : null,
    resync,
    noteVersions: () => undefined,
  };
  const screen = { screen: aScreenSession(session), leaderboard: null, authorised: true, error: null };
  const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
    <ScreenContext value={screen}>
      <ConnectionProvider value={value}>{children}</ConnectionProvider>
    </ScreenContext>
  );
  const { unmount } = renderHook(() => {
    useScreenKeepAlive();
  }, { wrapper });
  return { resync, unmount };
}

describe('useScreenKeepAlive', () => {
  // Red when the hook polls while there is no live connection.
  it('T23 idle does nothing', async () => {
    const { resync } = setup('idle', 'ACTIVE', false);
    await vi.advanceTimersByTimeAsync(600_000);
    expect(resync).not.toHaveBeenCalled();
  });

  // Red when the first fetch waits for the first period.
  it.each<ConnectionStatus>(['connecting', 'reconnecting'])('T23 %s resyncs at once and every 30 s', async (status) => {
    const { resync } = setup(status, 'ACTIVE', true);
    expect(resync).toHaveBeenCalledTimes(1);
    await vi.advanceTimersByTimeAsync(31_000);
    expect(resync).toHaveBeenCalledTimes(2);
    await vi.advanceTimersByTimeAsync(30_000);
    expect(resync).toHaveBeenCalledTimes(3);
  });

  // Red when 30 s is used while online and ACTIVE.
  it('T23 online, synced, ACTIVE refreshes only every 300 s', async () => {
    const { resync } = setup('online', 'ACTIVE', true);
    await vi.advanceTimersByTimeAsync(299_000);
    expect(resync).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(2_000);
    expect(resync).toHaveBeenCalledTimes(1);
  });

  // Red when the lobby uses the slow period.
  it('T23 online in the lobby refreshes every 30 s', async () => {
    const { resync } = setup('online', 'LOBBY', true);
    await vi.advanceTimersByTimeAsync(31_000);
    expect(resync).toHaveBeenCalledTimes(1);
  });

  // Red when the timer is not cleared on unmount.
  it('T23 unmount stops the timer', async () => {
    const { resync, unmount } = setup('connecting', 'ACTIVE', true);
    unmount();
    resync.mockClear();
    await vi.advanceTimersByTimeAsync(120_000);
    expect(resync).not.toHaveBeenCalled();
  });
});
