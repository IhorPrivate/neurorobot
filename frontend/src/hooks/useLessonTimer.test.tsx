import { act, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { aDashboard, aSessionOf } from '@/test/adminBuilders';
import { adminWrapper, anAdminContext } from '@/test/renderAdmin';

import { useLessonTimer } from './useLessonTimer';

afterEach(() => {
  vi.useRealTimers();
});

const withSession = (session: ReturnType<typeof aSessionOf> | null) => adminWrapper({ context: anAdminContext({ dashboard: session === null ? null : aDashboard({ session }) }) });

describe('useLessonTimer', () => {
  // Red when the anchor is taken once on mount only: a new session object would not re-anchor.
  it('T30 grows by 1 s per tick while ACTIVE', () => {
    vi.useFakeTimers();
    const { result } = renderHook(() => useLessonTimer(), { wrapper: withSession(aSessionOf(5, { elapsedMs: 60_000 })) });
    expect(result.current.elapsedMs).toBe(60_000);
    act(() => { vi.advanceTimersByTime(3000); });
    expect(result.current.elapsedMs).toBe(63_000);
    expect(result.current.remainingMs).toBe(1_800_000 - 63_000);
  });

  // Red when the anchor is taken once on mount only.
  it('T30b re-anchors when a new session object arrives', () => {
    vi.useFakeTimers();
    let session = aSessionOf(5, { elapsedMs: 60_000 });
    const { result, rerender } = renderHook(() => useLessonTimer(), { wrapper: ({ children }) => withSession(session)({ children }) });
    act(() => { vi.advanceTimersByTime(2500); });
    expect(result.current.elapsedMs).toBe(62_000);

    session = aSessionOf(6, { elapsedMs: 100_000 });
    rerender();
    expect(result.current.elapsedMs).toBe(100_000);
    act(() => { vi.advanceTimersByTime(1000); });
    expect(result.current.elapsedMs).toBe(101_000);
  });

  // Red when FINISHED keeps ticking.
  it('T30c does not tick in the lobby, after the end or without a dashboard; a pause still counts and is reported', () => {
    vi.useFakeTimers();
    const lobby = renderHook(() => useLessonTimer(), { wrapper: withSession(aSessionOf(1, { status: 'LOBBY', startedAt: null, elapsedMs: 0 })) });
    const ended = renderHook(() => useLessonTimer(), { wrapper: withSession(aSessionOf(9, { status: 'FINISHED', endedAt: '2026-12-10T09:30:00Z', elapsedMs: 900_000 })) });
    const none = renderHook(() => useLessonTimer(), { wrapper: withSession(null) });
    const paused = renderHook(() => useLessonTimer(), { wrapper: withSession(aSessionOf(5, { paused: true, elapsedMs: 10_000 })) });
    act(() => { vi.advanceTimersByTime(5000); });

    expect(lobby.result.current).toMatchObject({ elapsedMs: 0, paused: false });
    expect(ended.result.current.elapsedMs).toBe(900_000);
    expect(none.result.current).toEqual({ elapsedMs: 0, remainingMs: 0, paused: false });
    expect(paused.result.current).toMatchObject({ elapsedMs: 15_000, paused: true });
  });
});
