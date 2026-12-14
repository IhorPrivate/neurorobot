import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { joinSession, lookupSessionByCode } from '@/services/participantService';
import type { JoinForm } from './useJoinSession';
import { useJoinSession } from './useJoinSession';

vi.mock('@/services/participantService');

const FORM: JoinForm = { alias: 'Мышонок', robotName: 'Робик', avatar: { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' } };
const JOINED = { participantId: 'p1', sessionId: 's1', recoveryCode: 'KMNP-2345', stateVersion: 1 };

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  vi.mocked(lookupSessionByCode).mockReturnValue(new Promise(() => undefined));
});

afterEach(() => {
  vi.useRealTimers();
});

describe('useJoinSession', () => {
  // Red when the intent is forgotten after a network failure: the retry would be counted as a second join.
  it('T95 a second join while joining sends nothing and resolves with the first one\'s answer; three network failures reject with error null and the next join with equal input reuses the commandId', async () => {
    let answer: (value: typeof JOINED) => void = () => undefined;
    vi.mocked(joinSession).mockImplementationOnce(() => new Promise((resolve) => { answer = resolve; }));
    const running = renderHook(() => useJoinSession('ABCD23'));
    let first: Promise<unknown> = Promise.resolve();
    let second: Promise<unknown> = Promise.resolve();
    act(() => {
      first = running.result.current.join(FORM);
      second = running.result.current.join(FORM);
    });
    expect(joinSession).toHaveBeenCalledTimes(1);
    await act(async () => {
      answer(JOINED);
      await Promise.all([first, second]);
    });
    await expect(second).resolves.toBe(JOINED);
    running.unmount();

    vi.mocked(joinSession).mockReset().mockRejectedValue(new Error('Network Error'));
    const { result } = renderHook(() => useJoinSession('ABCD23'));

    let failure: Promise<unknown> = Promise.resolve();
    act(() => {
      failure = result.current.join(FORM).catch((error: unknown) => error);
    });
    await act(async () => {
      await vi.advanceTimersByTimeAsync(5000);
      await failure;
    });

    expect(joinSession).toHaveBeenCalledTimes(3);
    expect(result.current.error).toBeNull();
    expect(result.current.joining).toBe(false);
    const ids = vi.mocked(joinSession).mock.calls.map(([body]) => body.commandId);
    expect(new Set(ids).size).toBe(1);

    vi.mocked(joinSession).mockClear().mockResolvedValue(JOINED);
    await act(async () => {
      await result.current.join({ ...FORM, alias: ' Мышонок ' });
    });
    expect(vi.mocked(joinSession).mock.calls[0]?.[0].commandId).toBe(ids[0]);
  });
});
