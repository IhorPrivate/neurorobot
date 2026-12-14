import { act, renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { getPlayerSnapshot, recoverParticipant } from '@/services/participantService';
import { aPlayerSnapshot, aProblem } from '@/test/playerBuilders';

import { useRecover } from './useRecover';

vi.mock('@/services/participantService');

describe('useRecover', () => {
  // Red when the `busy` guard is dropped: a double tap would send two recoveries (and rotate the token twice).
  it('T90 a second call while recovering sends nothing and returns the running promise; a network error rejects with error null, a refusal sets error', async () => {
    let finish: (value: { participantId: string; sessionId: string; stateVersion: number }) => void = () => undefined;
    vi.mocked(recoverParticipant).mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
    const { result } = renderHook(() => useRecover());

    let first: Promise<void> = Promise.resolve();
    act(() => {
      first = result.current.recover('ABCD23', 'ABCD-2345');
    });
    let second: Promise<void> = Promise.resolve();
    act(() => {
      second = result.current.recover('ABCD23', 'ABCD-2345');
    });
    expect(second).toBe(first);
    expect(recoverParticipant).toHaveBeenCalledTimes(1);
    expect(result.current.recovering).toBe(true);
    await act(async () => {
      finish({ participantId: 'p', sessionId: 's', stateVersion: 1 });
      await first;
    });
    expect(result.current.recovering).toBe(false);

    vi.mocked(recoverParticipant).mockRejectedValueOnce(new Error('Network Error'));
    await act(async () => {
      await expect(result.current.recover('ABCD23', 'ABCD-2345')).rejects.toThrow('Network Error');
    });
    expect(result.current.error).toBeNull();

    const refusal = aProblem(403, 'RECOVERY_FAILED');
    vi.mocked(recoverParticipant).mockRejectedValueOnce(refusal);
    await act(async () => {
      await expect(result.current.recover('ABCD23', 'ABCD-2345')).rejects.toBe(refusal);
    });
    expect(result.current.error).toBe(refusal);
  });

  // Red when the 401 is not followed by a snapshot read: a pupil whose other tab recovered first would see a failure.
  it('T142 a 401 followed by a snapshot 200 resolves; a 401 followed by a snapshot 401 rejects and sets error', async () => {
    const refusal = aProblem(401, 'RECOVERY_FAILED');
    vi.mocked(recoverParticipant).mockRejectedValue(refusal);
    vi.mocked(getPlayerSnapshot).mockResolvedValueOnce(aPlayerSnapshot());
    const { result } = renderHook(() => useRecover());

    await act(async () => {
      await result.current.recover('ABCD23', 'ABCD-2345');
    });
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);
    expect(result.current.error).toBeNull();

    vi.mocked(getPlayerSnapshot).mockRejectedValueOnce(aProblem(401, 'UNAUTHENTICATED'));
    await act(async () => {
      await expect(result.current.recover('ABCD23', 'ABCD-2345')).rejects.toBe(refusal);
    });
    expect(result.current.error).toBe(refusal);
  });
});
