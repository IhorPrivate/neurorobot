import { act, render, renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ConnectionBanner } from '@/components/connection/ConnectionBanner';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import type { SnapshotVersions } from '@/hooks/useSnapshotSync';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { anEvent } from '@/test/uiKitBuilders';

import { type ConnectionContextValue, ConnectionProvider, useConnectionContext } from './ConnectionContext';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const VERSIONS: SnapshotVersions = { sessionVersion: 5, stateVersion: null, leaderboardVersion: null };

describe('ConnectionContext', () => {
  it('throws from the accessor outside its provider', () => {
    // React reports the render error on the console as well; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useConnectionContext())).toThrow(
      'useConnectionContext must be used inside ConnectionProvider',
    );
  });

  it('publishes the empty state of the skeleton inside its provider', () => {
    const { result } = renderHook(() => useConnectionContext(), { wrapper: ConnectionProvider });

    expect(result.current).toMatchObject({ status: 'idle', syncing: false, lastSyncAt: null });
  });

  it('publishes the value it is given', () => {
    const value: ConnectionContextValue = { status: 'online', syncing: true, lastSyncAt: '2026-12-10T09:00:00Z', resync: () => Promise.resolve(), noteVersions: () => undefined };
    const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
      <ConnectionProvider value={value}>{children}</ConnectionProvider>
    );

    const { result } = renderHook(() => useConnectionContext(), { wrapper });

    expect(result.current).toBe(value);
  });

  it('has a resync that does nothing yet', async () => {
    const { result } = renderHook(() => useConnectionContext(), { wrapper: ConnectionProvider });

    await expect(result.current.resync()).resolves.toBeUndefined();
  });

  describe('with a live connection', () => {
    beforeEach(() => {
      resetFakeRealtime();
    });

    const liveWrapper =
      (fetchSnapshot: () => Promise<SnapshotVersions>, now = () => new Date('2026-12-10T09:30:00Z')) =>
      ({ children }: { children: ReactNode }): ReactElement => (
        <ConnectionProvider role="player" destinations={['/topic/session.s1']} sync={{ fetchSnapshot, applyEvent: vi.fn() }} now={now}>
          {children}
        </ConnectionProvider>
      );

    // Red when the snapshot is fetched only on the first connect, so a reconnect shows stale data.
    it('T32 ConnectionProvider resyncs when the status turns online after reconnecting; lastSyncAt is set after success', async () => {
      const fetchSnapshot = vi.fn(() => Promise.resolve(VERSIONS));
      const { result } = renderHook(() => useConnectionContext(), { wrapper: liveWrapper(fetchSnapshot) });
      expect(result.current).toMatchObject({ status: 'idle', lastSyncAt: null });

      act(() => {
        lastFakeClient().setStatus('online');
      });
      await waitFor(() => {
        expect(result.current.lastSyncAt).toBe('2026-12-10T09:30:00.000Z');
      });
      expect(fetchSnapshot).toHaveBeenCalledTimes(1);

      act(() => {
        lastFakeClient().setStatus('reconnecting');
      });
      expect(result.current.status).toBe('reconnecting');
      act(() => {
        lastFakeClient().setStatus('online');
      });

      await waitFor(() => {
        expect(fetchSnapshot).toHaveBeenCalledTimes(2);
      });
      await waitFor(() => {
        expect(result.current.syncing).toBe(false);
      });
    });

    // Red when a connection is opened although no role was given.
    it('T33 ConnectionProvider without role renders children with status idle and opens no socket', () => {
      render(
        <ConnectionProvider>
          <p>child</p>
        </ConnectionProvider>,
      );

      expect(screen.getByText('child')).toBeInTheDocument();
      expect(fakeClients).toHaveLength(0);
      const { result } = renderHook(() => useConnectionContext(), { wrapper: ConnectionProvider });
      expect(result.current.status).toBe('idle');
      expect(fakeClients).toHaveLength(0);
    });

    // Red when a role without sync options fetches a snapshot or applies events, or the status is not live.
    it('T33b ConnectionProvider with a role and no sync options publishes the live status and never syncs', () => {
      const { result } = renderHook(() => useConnectionContext(), {
        wrapper: ({ children }: { children: ReactNode }): ReactElement => (
          <ConnectionProvider role="screen" destinations={['/topic/screen.s1']}>
            {children}
          </ConnectionProvider>
        ),
      });

      act(() => {
        lastFakeClient().setStatus('online');
      });
      act(() => {
        lastFakeClient().emit('/topic/screen.s1', anEvent('session.paused', 6));
      });

      expect(result.current).toMatchObject({ status: 'online', syncing: false, lastSyncAt: null });
      return expect(result.current.resync()).resolves.toBeUndefined();
    });

    // Red when the published noteVersions does not reach the hook, or throws without sync options.
    it('T32c ConnectionProvider publishes a noteVersions that reaches the hook; without sync and in the idle state it is a no-op', async () => {
      const fetchSnapshot = vi.fn(() => Promise.resolve({ sessionVersion: 5, stateVersion: 5, leaderboardVersion: null }));
      const applyEvent = vi.fn();
      const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
        <ConnectionProvider role="player" destinations={['/topic/session.s1']} sync={{ fetchSnapshot, applyEvent }}>
          {children}
        </ConnectionProvider>
      );
      const { result } = renderHook(() => useConnectionContext(), { wrapper });
      act(() => {
        lastFakeClient().setStatus('online');
      });
      await waitFor(() => {
        expect(result.current.lastSyncAt).not.toBeNull();
      });
      await waitFor(() => {
        expect(result.current.syncing).toBe(false);
      });
      const event = anEvent('attempt.finished', 5, { participantId: 'p1', stateVersion: 7 });

      act(() => {
        result.current.noteVersions({ stateVersion: 6 });
      });
      act(() => {
        lastFakeClient().emit('/topic/session.s1', event);
      });

      expect(applyEvent).toHaveBeenCalledWith(event);
      expect(fetchSnapshot).toHaveBeenCalledTimes(1);

      const bare = renderHook(() => useConnectionContext(), {
        wrapper: ({ children }: { children: ReactNode }): ReactElement => (
          <ConnectionProvider role="screen" destinations={[]}>
            {children}
          </ConnectionProvider>
        ),
      });
      const idle = renderHook(() => useConnectionContext(), { wrapper: ConnectionProvider });
      expect(() => {
        bare.result.current.noteVersions({ stateVersion: 1 });
        idle.result.current.noteVersions({ sessionVersion: 1 });
      }).not.toThrow();
    });

    // Red when a delivered live event is judged but its applying is skipped, or the retry does not resync.
    it('T32b a live event that passes the rules is applied; resync of the context fetches again', async () => {
      const fetchSnapshot = vi.fn(() => Promise.resolve(VERSIONS));
      const applyEvent = vi.fn();
      const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
        <ConnectionProvider role="admin" destinations={['/topic/admin.s1']} sync={{ fetchSnapshot, applyEvent }}>
          {children}
        </ConnectionProvider>
      );
      const { result } = renderHook(() => useConnectionContext(), { wrapper });
      act(() => {
        lastFakeClient().setStatus('online');
      });
      await waitFor(() => {
        expect(fetchSnapshot).toHaveBeenCalledTimes(1);
      });
      await waitFor(() => {
        expect(result.current.syncing).toBe(false);
      });
      const event = anEvent('participant.status', 5);

      act(() => {
        lastFakeClient().emit('/topic/admin.s1', event);
      });
      await act(async () => {
        await result.current.resync();
      });

      expect(applyEvent).toHaveBeenCalledWith(event);
      expect(fetchSnapshot).toHaveBeenCalledTimes(2);
    });

    // Red when the status is not published to the context: the banner never appears, or it never goes away.
    it('T52 ConnectionProvider + ConnectionBanner: a drop shows the lost-connection text, a reconnect and a load hide it', async () => {
      const fetchSnapshot = vi.fn(() => Promise.resolve(VERSIONS));
      function Banner(): ReactElement {
        const { status, syncing, resync } = useConnectionStatus();
        return (
          <ConnectionBanner
            status={status}
            syncing={syncing}
            onRetry={() => {
              void resync();
            }}
          />
        );
      }
      render(<Banner />, { wrapper: liveWrapper(fetchSnapshot) });
      expect(screen.queryByRole('status')).not.toBeInTheDocument();
      act(() => {
        lastFakeClient().setStatus('online');
      });
      await waitFor(() => {
        expect(screen.queryByRole('status')).not.toBeInTheDocument();
      });

      act(() => {
        lastFakeClient().setStatus('reconnecting');
      });
      expect(screen.getByRole('status')).toHaveTextContent(NETWORK_TEXTS.RECONNECTING);

      act(() => {
        lastFakeClient().setStatus('online');
      });
      await waitFor(() => {
        expect(fetchSnapshot).toHaveBeenCalledTimes(2);
      });
      await waitFor(() => {
        expect(screen.queryByRole('status')).not.toBeInTheDocument();
      });
    });
  });
});
