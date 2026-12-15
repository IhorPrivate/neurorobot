import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { BrowserRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { getScreenSession, openScreenAccess } from '@/services/screenService';
import { aProblem, aScreenSession, SESSION_ID, TOKEN } from '@/test/screenBuilders';

import { useScreenAccess } from './useScreenAccess';

vi.mock('@/services/screenService');

const wrapper = ({ children }: { children: ReactNode }): ReactElement => <BrowserRouter>{children}</BrowserRouter>;

function openAt(hash: string): void {
  window.history.replaceState(null, '', `/screen/${SESSION_ID}${hash}`);
}

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
});
afterEach(() => {
  vi.useRealTimers();
  window.history.replaceState(null, '', '/');
});

describe('useScreenAccess', () => {
  // Red when navigate pushes (length grows) or the hash is removed only after the exchange.
  it('T15 removes the token from the address bar by replace while the POST is pending, then authorises', async () => {
    openAt(`#token=${TOKEN}`);
    const lengthBefore = window.history.length;
    let finish: () => void = () => undefined;
    vi.mocked(openScreenAccess).mockReturnValue(new Promise((resolve) => { finish = () => { resolve({} as never); }; }));

    const { result } = renderHook(() => useScreenAccess(SESSION_ID), { wrapper });

    await waitFor(() => { expect(window.location.hash).toBe(''); });
    expect(window.history.length).toBe(lengthBefore);
    expect(openScreenAccess).toHaveBeenCalledWith(SESSION_ID, { token: TOKEN });
    expect(result.current.authorised).toBe(false);
    await act(async () => { finish(); await Promise.resolve(); });
    await waitFor(() => { expect(result.current.authorised).toBe(true); });
  });

  // Red when 401 is treated as transient (retry storm).
  it('T16 a 401 SCREEN_TOKEN_INVALID is final: one request in 10 minutes', async () => {
    openAt(`#token=${TOKEN}`);
    vi.mocked(openScreenAccess).mockRejectedValue(aProblem(401, 'SCREEN_TOKEN_INVALID'));

    const { result } = renderHook(() => useScreenAccess(SESSION_ID), { wrapper });
    await waitFor(() => { expect(result.current.error?.code).toBe('SCREEN_TOKEN_INVALID'); });
    await act(() => vi.advanceTimersByTimeAsync(600_000));

    expect(result.current.authorised).toBe(false);
    expect(openScreenAccess).toHaveBeenCalledTimes(1);
  });

  // Red when an empty token is POSTed.
  it('T17 without a fragment it probes the session; 200 authorises, 401 UNAUTHENTICATED is final', async () => {
    openAt('');
    vi.mocked(getScreenSession).mockResolvedValue(aScreenSession('LOBBY'));
    const ok = renderHook(() => useScreenAccess(SESSION_ID), { wrapper });
    await waitFor(() => { expect(ok.result.current.authorised).toBe(true); });
    expect(openScreenAccess).not.toHaveBeenCalled();
    ok.unmount();

    vi.mocked(getScreenSession).mockReset().mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
    const bad = renderHook(() => useScreenAccess(SESSION_ID), { wrapper });
    await waitFor(() => { expect(bad.result.current.error?.code).toBe('UNAUTHENTICATED'); });
    await act(() => vi.advanceTimersByTimeAsync(600_000));
    expect(getScreenSession).toHaveBeenCalledTimes(1);
    expect(openScreenAccess).not.toHaveBeenCalled();
  });

  // Red when there is no delay between tries, Retry-After is ignored, or the timer survives unmount.
  it('T18 retries an outage at 0, 2 s, 7 s; honours Retry-After; unmount ends the retries', async () => {
    openAt(`#token=${TOKEN}`);
    vi.mocked(openScreenAccess)
      .mockRejectedValueOnce(new Error('Network Error'))
      .mockRejectedValueOnce(aProblem(503, 'INTERNAL_ERROR'))
      .mockResolvedValueOnce({} as never);
    const { result } = renderHook(() => useScreenAccess(SESSION_ID), { wrapper });
    await act(() => vi.advanceTimersByTimeAsync(100));
    expect(openScreenAccess).toHaveBeenCalledTimes(1);
    await act(() => vi.advanceTimersByTimeAsync(1_000));
    expect(openScreenAccess).toHaveBeenCalledTimes(1);
    await act(() => vi.advanceTimersByTimeAsync(1_500));
    expect(openScreenAccess).toHaveBeenCalledTimes(2);
    await act(() => vi.advanceTimersByTimeAsync(4_000));
    expect(openScreenAccess).toHaveBeenCalledTimes(2);
    await act(() => vi.advanceTimersByTimeAsync(1_500));
    expect(openScreenAccess).toHaveBeenCalledTimes(3);
    await waitFor(() => { expect(result.current.authorised).toBe(true); });

    vi.mocked(openScreenAccess).mockReset().mockRejectedValue(aProblem(429, 'RATE_LIMITED', 20));
    openAt(`#token=${TOKEN}`);
    const limited = renderHook(() => useScreenAccess(SESSION_ID), { wrapper });
    await act(() => vi.advanceTimersByTimeAsync(100));
    expect(openScreenAccess).toHaveBeenCalledTimes(1);
    await act(() => vi.advanceTimersByTimeAsync(19_000));
    expect(openScreenAccess).toHaveBeenCalledTimes(1);
    await act(() => vi.advanceTimersByTimeAsync(1_500));
    expect(openScreenAccess).toHaveBeenCalledTimes(2);
    limited.unmount();
    await act(() => vi.advanceTimersByTimeAsync(120_000));
    expect(openScreenAccess).toHaveBeenCalledTimes(2);
  });

  // Red when the cancelled checks are dropped: a late answer schedules a retry or sets state after unmount.
  it('T46 an answer arriving after unmount sets nothing and schedules no retry', async () => {
    openAt(`#token=${TOKEN}`);
    let fail: (reason: unknown) => void = () => undefined;
    let succeed: () => void = () => undefined;
    vi.mocked(openScreenAccess)
      .mockReturnValueOnce(new Promise((_resolve, reject) => { fail = reject; }))
      .mockReturnValueOnce(new Promise((resolve) => { succeed = () => { resolve({} as never); }; }));

    const first = renderHook(() => useScreenAccess(SESSION_ID), { wrapper });
    first.unmount();
    openAt(`#token=${TOKEN}`);
    const second = renderHook(() => useScreenAccess(SESSION_ID), { wrapper });
    second.unmount();
    await act(async () => {
      fail(new Error('Network Error'));
      succeed();
      await vi.advanceTimersByTimeAsync(120_000);
    });

    expect(openScreenAccess).toHaveBeenCalledTimes(2);
    expect(second.result.current.authorised).toBe(false);
  });
});
