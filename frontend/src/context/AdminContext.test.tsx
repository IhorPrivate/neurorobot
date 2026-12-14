import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { useAdminScope } from '@/context/AdminScopeContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { getAdminDashboard, listAdminSessions } from '@/services/sessionService';
import { aDashboard, aFinished, aMe, aRow, aSessionOf, aStatus, aSummary } from '@/test/adminBuilders';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';

import { AdminProvider, useAdminContext } from './AdminContext';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/sessionService', () => ({ listAdminSessions: vi.fn(), getAdminDashboard: vi.fn(), createSession: vi.fn() }));

const wrapper = ({ children }: { children: ReactNode }) => <AdminProvider admin={aMe()}>{children}</AdminProvider>;
const useAll = () => ({ context: useAdminContext(), scope: useAdminScope(), connection: useConnectionStatus() });

beforeEach(() => {
  resetFakeRealtime();
});

describe('AdminContext', () => {
  it('T36 the accessors throw outside the provider', () => {
    // React reports the render error on the console as well; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useAdminContext())).toThrow('useAdminContext must be used inside AdminProvider');
    expect(() => renderHook(() => useAdminScope())).toThrow('useAdminScope must be used inside AdminProvider');
  });

  // Red when the client is created with a null session.
  it('T36b with no current session the provider publishes the admin, no dashboard and opens no socket', async () => {
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
    const { result } = renderHook(useAll, { wrapper });
    await waitFor(() => { expect(result.current.scope.sessions.loading).toBe(false); });

    expect(result.current.context).toMatchObject({ admin: aMe(), dashboard: null, loading: false, error: null });
    expect(result.current.scope.sessionId).toBeNull();
    expect(fakeClients).toHaveLength(0);
    expect(getAdminDashboard).not.toHaveBeenCalled();
    await expect(result.current.context.refresh()).resolves.toBeUndefined();
  });

  // Red when the admin topic is omitted, or an event does not reach the reducer.
  it('T37 with a live session the client subscribes both topics, the dashboard is fetched on online and an emitted event reaches the context', async () => {
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(aSessionOf(5, { status: 'LOBBY' }))] });
    vi.mocked(getAdminDashboard).mockResolvedValue(aDashboard({ session: aSessionOf(5, { status: 'LOBBY' }), participants: [aRow('Anna')] }));
    const { result } = renderHook(useAll, { wrapper });
    await waitFor(() => { expect(fakeClients).toHaveLength(1); });

    expect(lastFakeClient().role).toBe('admin');
    expect(lastFakeClient().destinations().sort()).toEqual(['/topic/admin.s1', '/topic/session.s1']);
    expect(getAdminDashboard).not.toHaveBeenCalled();

    act(() => { lastFakeClient().setStatus('online'); });
    await waitFor(() => { expect(result.current.context.dashboard?.participants).toHaveLength(1); });
    expect(getAdminDashboard).toHaveBeenCalledWith('s1');
    expect(result.current.connection.status).toBe('online');

    act(() => { lastFakeClient().emit('/topic/admin.s1', aStatus(6, 'Boris', 'JOINED')); });
    await waitFor(() => { expect(result.current.context.dashboard?.participants.map((r) => r.participant.alias)).toEqual(['Anna', 'Boris']); });
  });

  it('T37b a session event of the dashboard is laid over the session list, and a signal reaches a scope subscriber', async () => {
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(aSessionOf(5, { status: 'LOBBY' }))] });
    vi.mocked(getAdminDashboard).mockResolvedValue(aDashboard({ session: aSessionOf(5, { status: 'LOBBY' }), participants: [aRow('Anna')] }));
    const { result } = renderHook(useAll, { wrapper });
    await waitFor(() => { expect(fakeClients).toHaveLength(1); });
    act(() => { lastFakeClient().setStatus('online'); });
    await waitFor(() => { expect(result.current.context.dashboard).not.toBeNull(); });

    const kinds: string[] = [];
    result.current.scope.subscribe((s) => { kinds.push(s.kind); });
    vi.mocked(getAdminDashboard).mockResolvedValue(aDashboard({ session: aSessionOf(6, { status: 'ACTIVE' }), participants: [aRow('Anna')] }));
    act(() => { lastFakeClient().emit('/topic/admin.s1', aFinished(6, 'Anna')); });
    await waitFor(() => { expect(kinds).toContain('event'); });
    expect(result.current.context.dashboard?.participants[0]?.stageScores).toEqual([]);
  });
});
