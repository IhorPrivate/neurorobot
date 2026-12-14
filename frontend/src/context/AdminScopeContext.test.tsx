import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { AdminProvider } from '@/context/AdminContext';
import { listAdminSessions } from '@/services/sessionService';
import { aMe, aSessionOf, aSummary } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';

import { useAdminScope } from './AdminScopeContext';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/sessionService', () => ({ listAdminSessions: vi.fn(), getAdminDashboard: vi.fn(), createSession: vi.fn() }));

const wrapper = ({ children }: { children: ReactNode }) => <AdminProvider admin={aMe()}>{children}</AdminProvider>;
const LINK = { sessionId: 's1', screenUrl: 'https://x.test/screen/s1#token=T', screenToken: 'T' };

beforeEach(() => {
  resetFakeRealtime();
  sessionStorage.clear();
  localStorage.clear();
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(aSessionOf(5, { status: 'LOBBY' }))] });
});

describe('AdminScopeContext', () => {
  // Red when the link is persisted in `sessionStorage`, or survives a remount.
  it('T38 setScreenLink publishes the link; a remount starts without it; nothing is written to Web Storage', async () => {
    const first = renderHook(() => useAdminScope(), { wrapper });
    await waitFor(() => { expect(first.result.current.sessionId).toBe('s1'); });
    act(() => { first.result.current.setScreenLink(LINK); });
    expect(first.result.current.screenLink).toEqual(LINK);
    expect(sessionStorage).toHaveLength(0);
    expect(localStorage).toHaveLength(0);

    act(() => { first.result.current.setScreenLink(null); });
    expect(first.result.current.screenLink).toBeNull();
    act(() => { first.result.current.setScreenLink(LINK); });
    first.unmount();

    const second = renderHook(() => useAdminScope(), { wrapper });
    await waitFor(() => { expect(second.result.current.sessionId).toBe('s1'); });
    expect(second.result.current.screenLink).toBeNull();
  });

  it('T38b a link of another session is not published', async () => {
    const { result } = renderHook(() => useAdminScope(), { wrapper });
    await waitFor(() => { expect(result.current.sessionId).toBe('s1'); });
    act(() => { result.current.setScreenLink({ ...LINK, sessionId: 'other' }); });
    expect(result.current.screenLink).toBeNull();
  });
});
