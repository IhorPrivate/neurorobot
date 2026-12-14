import { act, renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { getPlayerSnapshot, recoverParticipant } from '@/services/participantService';
import { aPlayerSnapshot, aProblem } from '@/test/playerBuilders';

import { useRecover } from './useRecover';

vi.mock('@/services/participantService');

const A = '11111111-1111-4111-8111-111111111111';
const B = '22222222-2222-4222-8222-222222222222';

/** Lets the opening snapshot read settle before `recover` is called. */
async function flushMount(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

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
  it('T142 a 401 followed by a snapshot naming another participant resolves; a 401 followed by a snapshot 401 rejects and sets error', async () => {
    const refusal = aProblem(401, 'RECOVERY_FAILED');
    vi.mocked(recoverParticipant).mockRejectedValue(refusal);
    vi.mocked(getPlayerSnapshot).mockReset();
    vi.mocked(getPlayerSnapshot).mockRejectedValueOnce(aProblem(401, 'UNAUTHENTICATED')).mockResolvedValueOnce(aPlayerSnapshot());
    const { result } = renderHook(() => useRecover());
    await flushMount();

    await act(async () => {
      await result.current.recover('ABCD23', 'ABCD-2345');
    });
    expect(result.current.error).toBeNull();

    vi.mocked(getPlayerSnapshot).mockRejectedValueOnce(aProblem(401, 'UNAUTHENTICATED'));
    await act(async () => {
      await expect(result.current.recover('ABCD23', 'ABCD-2345')).rejects.toBe(refusal);
    });
    expect(result.current.error).toBe(refusal);
  });

  // Red when a 401 is accepted because a snapshot answers (the old rule): the cookie's own game would open on a wrong code.
  it('FT-1 a wrong code with a live cookie rejects with the problem and sets error', async () => {
    const refusal = aProblem(401, 'RECOVERY_FAILED');
    vi.mocked(getPlayerSnapshot).mockReset().mockResolvedValue(aPlayerSnapshot({ participantId: A }));
    vi.mocked(recoverParticipant).mockRejectedValueOnce(refusal);
    const { result } = renderHook(() => useRecover());
    await flushMount();

    await act(async () => {
      await expect(result.current.recover('ABCD23', 'ABCD-2345')).rejects.toBe(refusal);
    });
    expect(result.current.error).toBe(refusal);
  });

  // Red when the "before" is required to be a participant: the concurrent recovery without a cookie would show a failure.
  it('FT-2 no cookie at opening, a 401, then a snapshot naming a participant resolves', async () => {
    vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValueOnce(aProblem(401, 'UNAUTHENTICATED')).mockResolvedValueOnce(aPlayerSnapshot({ participantId: B }));
    vi.mocked(recoverParticipant).mockRejectedValueOnce(aProblem(401, 'RECOVERY_FAILED'));
    const { result } = renderHook(() => useRecover());
    await flushMount();

    await act(async () => {
      await result.current.recover('ABCD23', 'ABCD-2345');
    });
    expect(result.current.error).toBeNull();
  });

  // Red when only a missing cookie at opening counts: a recovery of another participant in a second tab would show a failure.
  it('FT-3 a cookie naming A at opening, a 401, then a snapshot naming B resolves', async () => {
    vi.mocked(getPlayerSnapshot).mockReset().mockResolvedValueOnce(aPlayerSnapshot({ participantId: A })).mockResolvedValueOnce(aPlayerSnapshot({ participantId: B }));
    vi.mocked(recoverParticipant).mockRejectedValueOnce(aProblem(401, 'RECOVERY_FAILED'));
    const { result } = renderHook(() => useRecover());
    await flushMount();

    await act(async () => {
      await result.current.recover('ABCD23', 'ABCD-2345');
    });
    expect(result.current.error).toBeNull();
  });

  // Red when the "before" is read inside `recover` or the mount read is dropped, or a success also reads the snapshot.
  it('FT-4 the snapshot is read once on mount, not on a 200, once more on a 401', async () => {
    vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
    vi.mocked(recoverParticipant).mockResolvedValueOnce({ participantId: A, sessionId: 's', stateVersion: 1 }).mockRejectedValueOnce(aProblem(401, 'RECOVERY_FAILED'));
    const { result } = renderHook(() => useRecover());
    await flushMount();
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);

    await act(async () => {
      await result.current.recover('ABCD23', 'ABCD-2345');
    });
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);

    await act(async () => {
      await expect(result.current.recover('ABCD23', 'ABCD-2345')).rejects.toBeDefined();
    });
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
  });
});
