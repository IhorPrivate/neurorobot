import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { createSession, listAdminSessions } from '@/services/sessionService';
import { aProblem, aSessionOf, aSummary } from '@/test/adminBuilders';
import { deferred } from '@/test/renderAdmin';

import { useAdminSessions } from './useAdminSessions';

vi.mock('@/services/sessionService', () => ({ createSession: vi.fn(), listAdminSessions: vi.fn() }));

const CREATED = { session: aSessionOf(1), joinUrl: 'j', screenUrl: 's', screenToken: 't' };
const ids = (...values: string[]) => {
  const spy = vi.spyOn(crypto, 'randomUUID');
  values.forEach((v) => spy.mockReturnValueOnce(v as `${string}-${string}-${string}-${string}-${string}`));
};

describe('useAdminSessions', () => {
  it('T21 loads the list; live is the first LOBBY or ACTIVE; a failed load is an error', async () => {
    vi.mocked(listAdminSessions).mockResolvedValueOnce({ items: [aSummary(aSessionOf(1, { id: 'f', status: 'FINISHED' })), aSummary(aSessionOf(2, { id: 'l', status: 'LOBBY' }))] });
    const { result } = renderHook(() => useAdminSessions());
    expect(result.current.loading).toBe(true);
    await waitFor(() => { expect(result.current.loading).toBe(false); });
    expect(result.current.sessions).toHaveLength(2);
    expect(result.current.live?.session.id).toBe('l');

    vi.mocked(listAdminSessions).mockRejectedValueOnce(new Error('Network Error'));
    const failed = renderHook(() => useAdminSessions());
    await waitFor(() => { expect(failed.result.current.error?.status).toBe(0); });
    expect(failed.result.current.live).toBeNull();
  });

  it('T21b ignores a list that arrives after unmount', async () => {
    const list = deferred<{ items: never[] }>();
    vi.mocked(listAdminSessions).mockReturnValueOnce(list.promise);
    const { result, unmount } = renderHook(() => useAdminSessions());
    unmount();
    list.resolve({ items: [] });
    await Promise.resolve();
    expect(result.current.loading).toBe(true);

    const failing = deferred<never>();
    vi.mocked(listAdminSessions).mockReturnValueOnce(failing.promise);
    const second = renderHook(() => useAdminSessions());
    second.unmount();
    failing.reject(new Error('x'));
    await Promise.resolve();
    expect(second.result.current.error).toBeNull();
  });

  // Red when the command id is renewed after a failure without an answer.
  it('T21c create sends commandId and world, reloads the list; after a network error the next click sends the same id', async () => {
    ids('id-1', 'id-2');
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
    const { result } = renderHook(() => useAdminSessions());
    await waitFor(() => { expect(result.current.loading).toBe(false); });

    vi.mocked(createSession).mockRejectedValueOnce(new Error('Network Error'));
    await expect(act(() => result.current.create('robotics', '1.0.0'))).rejects.toThrow('Network Error');
    vi.mocked(createSession).mockResolvedValueOnce(CREATED);
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(aSessionOf(1, { status: 'LOBBY' }))] });
    let answer: unknown;
    await act(async () => { answer = await result.current.create('robotics', '1.0.0'); });

    expect(answer).toEqual(CREATED);
    expect(vi.mocked(createSession).mock.calls.map(([body]) => body)).toEqual([
      { commandId: 'id-1', worldKey: 'robotics', worldVersion: '1.0.0' },
      { commandId: 'id-1', worldKey: 'robotics', worldVersion: '1.0.0' },
    ]);
    expect(result.current.live).not.toBeNull();
    expect(result.current.pending).toBe(false);
  });

  it('T21d ACTIVE_SESSION_EXISTS rejects and drops the id, so the next intent is new; a second create while busy is refused', async () => {
    ids('id-1', 'id-2');
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
    const { result } = renderHook(() => useAdminSessions());
    await waitFor(() => { expect(result.current.loading).toBe(false); });

    vi.mocked(createSession).mockRejectedValueOnce(aProblem('ACTIVE_SESSION_EXISTS', 409));
    await expect(act(() => result.current.create('robotics', '1.0.0'))).rejects.toMatchObject({ code: 'ACTIVE_SESSION_EXISTS' });

    const slow = deferred<typeof CREATED>();
    vi.mocked(createSession).mockReturnValueOnce(slow.promise);
    let first!: Promise<unknown>;
    act(() => { first = result.current.create('robotics', '1.0.0'); });
    await expect(result.current.create('robotics', '1.0.0')).rejects.toThrow('already being created');
    slow.resolve(CREATED);
    await act(async () => { await first; });
    expect(vi.mocked(createSession).mock.calls.map(([body]) => body.commandId)).toEqual(['id-1', 'id-2']);
  });

  it('T21e a reload after create that fails stores the error and still returns', async () => {
    vi.mocked(listAdminSessions).mockResolvedValueOnce({ items: [] });
    const { result } = renderHook(() => useAdminSessions());
    await waitFor(() => { expect(result.current.loading).toBe(false); });
    vi.mocked(createSession).mockResolvedValueOnce(CREATED);
    vi.mocked(listAdminSessions).mockRejectedValueOnce(aProblem('INTERNAL_ERROR', 500));
    await act(async () => { await result.current.create('robotics', '1.0.0'); });
    expect(result.current.error?.status).toBe(500);
  });
});
