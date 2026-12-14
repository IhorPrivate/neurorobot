import { act, renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { recoverParticipant } from '@/services/participantService';
import { aProblem } from '@/test/playerBuilders';

import { useRecover } from './useRecover';

vi.mock('@/services/participantService');

describe('useRecover', () => {
  // Red when the `busy` guard is dropped: a double tap would send two recoveries (and rotate the token twice).
  it('T90 a second call while recovering sends nothing; a network error rejects with error null, a refusal sets error', async () => {
    let finish: (value: { participantId: string; sessionId: string; stateVersion: number }) => void = () => undefined;
    vi.mocked(recoverParticipant).mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
    const { result } = renderHook(() => useRecover());

    let first: Promise<void> = Promise.resolve();
    act(() => {
      first = result.current.recover('ABCD23', 'ABCD-2345');
    });
    await act(async () => {
      await result.current.recover('ABCD23', 'ABCD-2345');
    });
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

    const refusal = aProblem(401, 'RECOVERY_FAILED');
    vi.mocked(recoverParticipant).mockRejectedValueOnce(refusal);
    await act(async () => {
      await expect(result.current.recover('ABCD23', 'ABCD-2345')).rejects.toBe(refusal);
    });
    expect(result.current.error).toBe(refusal);
  });
});
