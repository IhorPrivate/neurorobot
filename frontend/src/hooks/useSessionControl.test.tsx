import { act, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { cancelSession, finishSession, pauseSession, resumeSession, rotateScreenToken, startSession, unlockStage } from '@/services/sessionService';
import { aDashboard, aProblem, aSessionOf } from '@/test/adminBuilders';
import { adminWrapper, aConnection, anAdminContext, deferred } from '@/test/renderAdmin';

import { useSessionControl } from './useSessionControl';

vi.mock('@/services/sessionService', () => ({
  startSession: vi.fn(),
  pauseSession: vi.fn(),
  resumeSession: vi.fn(),
  unlockStage: vi.fn(),
  finishSession: vi.fn(),
  cancelSession: vi.fn(),
  rotateScreenToken: vi.fn(),
}));

afterEach(() => {
  vi.useRealTimers();
});

const NEXT = aSessionOf(6);

const setup = (dashboard = aDashboard({ session: aSessionOf(5) })) => {
  const context = anAdminContext({ dashboard });
  const connection = aConnection();
  const hook = renderHook(() => useSessionControl('s1'), { wrapper: adminWrapper({ context, connection }) });
  return { ...hook, context, connection };
};

const uuids = (...values: string[]) => {
  const spy = vi.spyOn(crypto, 'randomUUID');
  values.forEach((v) => spy.mockReturnValueOnce(v as `${string}-${string}-${string}-${string}-${string}`));
};

describe('useSessionControl command pattern', () => {
  // Red when `noteVersions` is not called after a success, or the id/version are not sent.
  it('T25 start sends commandId and expectedStateVersion, dispatches session/changed and notes the version', async () => {
    uuids('cmd-1');
    vi.mocked(startSession).mockResolvedValueOnce(NEXT);
    const { result, context, connection } = setup();

    await act(() => result.current.start());

    expect(startSession).toHaveBeenCalledWith('s1', { commandId: 'cmd-1', expectedStateVersion: 5 });
    expect(context.dispatch).toHaveBeenCalledWith({ type: 'session/changed', session: NEXT });
    expect(connection.noteVersions).toHaveBeenCalledWith({ sessionVersion: 6 });
    expect(result.current.pending).toBe(false);
    expect(result.current.error).toBeNull();
  });

  it('T25b every command calls its own service function', async () => {
    const { result } = setup();
    for (const fn of [startSession, resumeSession, finishSession, cancelSession, pauseSession, unlockStage]) vi.mocked(fn).mockResolvedValue(NEXT);

    await act(() => result.current.resume());
    await act(() => result.current.finish());
    await act(() => result.current.cancel());

    expect(resumeSession).toHaveBeenCalledTimes(1);
    expect(finishSession).toHaveBeenCalledTimes(1);
    expect(cancelSession).toHaveBeenCalledTimes(1);
  });

  // Red when `newCommandId()` is called per request (the retry would carry a new id).
  it('T26 a network error retries once after 1 s with the same id; a second failure rejects; the next click reuses the id; after success a new intent gets a new id', async () => {
    vi.useFakeTimers();
    uuids('cmd-1', 'cmd-2');
    vi.mocked(startSession).mockRejectedValueOnce(new Error('Network Error')).mockResolvedValueOnce(NEXT);
    const { result } = setup();

    let outcome!: Promise<unknown>;
    act(() => { outcome = result.current.start().then(() => 'ok', (e: unknown) => e); });
    expect(startSession).toHaveBeenCalledTimes(1);
    await act(async () => { await vi.advanceTimersByTimeAsync(999); });
    expect(startSession).toHaveBeenCalledTimes(1);
    await act(async () => { await vi.advanceTimersByTimeAsync(1); });
    await expect(outcome).resolves.toBe('ok');
    expect(vi.mocked(startSession).mock.calls.map(([, body]) => body.commandId)).toEqual(['cmd-1', 'cmd-1']);

    vi.mocked(startSession).mockClear();
    vi.mocked(startSession).mockRejectedValue(new Error('Network Error'));
    act(() => { outcome = result.current.start().then(() => 'ok', (e: unknown) => e); });
    await act(async () => { await vi.advanceTimersByTimeAsync(1000); });
    await expect(outcome).resolves.toBeInstanceOf(Error);
    expect(result.current.pending).toBe(false);

    vi.mocked(startSession).mockClear();
    vi.mocked(startSession).mockResolvedValue(NEXT);
    await act(() => result.current.start());
    expect(vi.mocked(startSession).mock.calls.map(([, body]) => body.commandId)).toEqual(['cmd-2']);
  });

  // Red when a conflict is resent, or `resync` is skipped.
  it.each(['STATE_VERSION_CONFLICT', 'ILLEGAL_TRANSITION'] as const)('T27 %s resyncs once, rejects and sends no second POST', async (code) => {
    vi.mocked(startSession).mockRejectedValueOnce(aProblem(code, 409));
    const { result, connection } = setup();

    await act(async () => { await expect(result.current.start()).rejects.toMatchObject({ code }); });

    expect(startSession).toHaveBeenCalledTimes(1);
    expect(connection.resync).toHaveBeenCalledTimes(1);
    expect(result.current.error?.code).toBe(code);
  });

  it('T27b another problem does not resync and drops the id, so the next intent is new', async () => {
    uuids('cmd-1', 'cmd-2');
    vi.mocked(finishSession).mockRejectedValueOnce(aProblem('SESSION_FINISHED', 409)).mockResolvedValueOnce(NEXT);
    const { result, connection } = setup();

    await act(async () => { await expect(result.current.finish()).rejects.toMatchObject({ code: 'SESSION_FINISHED' }); });
    await act(() => result.current.finish());

    expect(connection.resync).not.toHaveBeenCalled();
    expect(vi.mocked(finishSession).mock.calls.map(([, body]) => body.commandId)).toEqual(['cmd-1', 'cmd-2']);
  });

  // Red when the pending guard is dropped.
  it('T28 a second call while one runs sends nothing; unlock sends stage 2; pause trims its message and omits it when empty', async () => {
    const slow = deferred<typeof NEXT>();
    vi.mocked(startSession).mockReturnValueOnce(slow.promise);
    const { result } = setup();
    let first!: Promise<void>;
    act(() => { first = result.current.start(); });
    expect(result.current.pending).toBe(true);
    await act(async () => { await result.current.start(); });
    expect(startSession).toHaveBeenCalledTimes(1);
    slow.resolve(NEXT);
    await act(async () => { await first; });

    vi.mocked(unlockStage).mockResolvedValue(NEXT);
    vi.mocked(pauseSession).mockResolvedValue(NEXT);
    await act(() => result.current.unlock());
    expect(vi.mocked(unlockStage).mock.calls[0]?.[1]).toMatchObject({ stage: 2, expectedStateVersion: 5 });

    await act(() => result.current.pause('  Слухаємо  '));
    await act(() => result.current.pause('   '));
    await act(() => result.current.pause());
    await act(() => result.current.pause('я'.repeat(300)));
    const bodies = vi.mocked(pauseSession).mock.calls.map(([, body]) => body);
    expect(bodies[0]).toMatchObject({ message: 'Слухаємо' });
    expect('message' in (bodies[1] ?? {})).toBe(false);
    expect('message' in (bodies[2] ?? {})).toBe(false);
    expect(bodies[3]?.message).toHaveLength(200);
  });

  it('T28b sends nothing without a dashboard or a session id', async () => {
    const context = anAdminContext({ dashboard: null });
    const none = renderHook(() => useSessionControl('s1'), { wrapper: adminWrapper({ context }) });
    await act(() => none.result.current.start());
    const blank = renderHook(() => useSessionControl(''), { wrapper: adminWrapper() });
    await act(() => blank.result.current.start());
    await expect(blank.result.current.rotateScreen()).rejects.toThrow();
    expect(startSession).not.toHaveBeenCalled();
    expect(rotateScreenToken).not.toHaveBeenCalled();
  });

  it('T29 a 401 on a command signs the teacher out', async () => {
    vi.mocked(startSession).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    const { result, context } = setup();

    await act(async () => { await expect(result.current.start()).rejects.toMatchObject({ status: 401 }); });

    expect(context.dispatch).toHaveBeenCalledWith({ type: 'me/loaded', admin: null });
  });

  // Red when `rotateScreen` is retried after a network error.
  it('T29b rotateScreen returns the link, is not retried after a network error, and refuses a second call while running', async () => {
    const link = { sessionId: 's1', screenUrl: 'u', screenToken: 't' };
    vi.mocked(rotateScreenToken).mockResolvedValueOnce(link).mockRejectedValueOnce(new Error('Network Error'));
    const { result } = setup();

    let answer: unknown;
    await act(async () => { answer = await result.current.rotateScreen(); });
    expect(answer).toEqual(link);

    await act(async () => { await expect(result.current.rotateScreen()).rejects.toThrow('Network Error'); });
    expect(rotateScreenToken).toHaveBeenCalledTimes(2);

    const slow = deferred<typeof link>();
    vi.mocked(rotateScreenToken).mockReturnValueOnce(slow.promise);
    let running!: Promise<unknown>;
    act(() => { running = result.current.rotateScreen(); });
    await expect(result.current.rotateScreen()).rejects.toThrow('already running');
    slow.resolve(link);
    await act(async () => { await running; });
  });
});

describe('useSessionControl command ids against the server rules', () => {
  /** Answers as `SessionCommandPipeline`: a known id with another version or body is 409 COMMAND_ID_REUSED; a lost answer still records the id. */
  const serverDouble = () => {
    const known = new Map<string, string>();
    const state = { lose: 0, reused: 0 };
    vi.mocked(pauseSession).mockImplementation((_sessionId, body) => {
      const key = JSON.stringify([body.expectedStateVersion, body.message ?? null]);
      const earlier = known.get(body.commandId);
      if (earlier !== undefined && earlier !== key) {
        state.reused += 1;
        return Promise.reject(aProblem('COMMAND_ID_REUSED', 409));
      }
      known.set(body.commandId, key);
      if (state.lose > 0) {
        state.lose -= 1;
        return Promise.reject(new Error('Network Error'));
      }
      return Promise.resolve(aSessionOf(body.expectedStateVersion + 1, { paused: true }));
    });
    return state;
  };

  const mount = () => {
    let session = aSessionOf(5);
    const hook = renderHook(() => useSessionControl('s1'), {
      wrapper: ({ children }) => adminWrapper({ context: anAdminContext({ dashboard: aDashboard({ session }) }) })({ children }),
    });
    return { ...hook, moveTo: (version: number) => { session = aSessionOf(version); hook.rerender(); } };
  };

  const lostPause = async (hook: ReturnType<typeof mount>, message?: string) => {
    let outcome!: Promise<unknown>;
    act(() => { outcome = hook.result.current.pause(message).then(() => 'ok', (e: unknown) => e); });
    await act(async () => { await vi.advanceTimersByTimeAsync(1000); });
    return outcome;
  };

  // Red when the kept id is reused whatever its version and body.
  it('T64 after two lost pauses the version moves and the next pause sends a new id and succeeds; same version and body reuse the id', async () => {
    vi.useFakeTimers();
    const server = serverDouble();
    const hook = mount();

    server.lose = 2;
    await expect(lostPause(hook)).resolves.toBeInstanceOf(Error);
    const [first, retry] = vi.mocked(pauseSession).mock.calls.map(([, body]) => body);
    expect(first?.commandId).toBe(retry?.commandId);

    hook.moveTo(6);
    await act(() => hook.result.current.pause());
    const last = vi.mocked(pauseSession).mock.calls.at(-1)?.[1];
    expect(last).toMatchObject({ expectedStateVersion: 6 });
    expect(last?.commandId).not.toBe(first?.commandId);
    expect(server.reused).toBe(0);
    expect(hook.result.current.error).toBeNull();

    vi.mocked(pauseSession).mockClear();
    server.lose = 2;
    await expect(lostPause(hook, 'Тихіше')).resolves.toBeInstanceOf(Error);
    await act(() => hook.result.current.pause('Тихіше'));
    const same = vi.mocked(pauseSession).mock.calls.map(([, body]) => body.commandId);
    expect(new Set(same).size).toBe(1);
    expect(server.reused).toBe(0);
  });

  it('T64b a pause whose message changed after a network error gets a new id', async () => {
    vi.useFakeTimers();
    const server = serverDouble();
    const hook = mount();

    server.lose = 2;
    await expect(lostPause(hook, 'Тихіше')).resolves.toBeInstanceOf(Error);
    await act(() => hook.result.current.pause('Увага'));

    const ids = vi.mocked(pauseSession).mock.calls.map(([, body]) => body.commandId);
    expect(ids[2]).not.toBe(ids[0]);
    expect(server.reused).toBe(0);
    expect(hook.result.current.error).toBeNull();
  });
});
