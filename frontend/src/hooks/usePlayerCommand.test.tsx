import { act, render, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { COMMAND_TEXTS, PROBLEM_TEXTS } from '@/constants/playerTexts';
import { ConnectionProvider } from '@/context/ConnectionContext';
import { PlayerContext } from '@/context/PlayerContext';
import { aPlayerSnapshot, aProblem, renderWithPlayer } from '@/test/playerBuilders';
import type { ProblemCode } from '@/types';

import { type CommandEnvelope, usePlayerCommand, type UsePlayerCommandResult } from './usePlayerCommand';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

interface Reply {
  stateVersion: number;
}

const send = vi.fn<(input: string, envelope: CommandEnvelope) => Promise<Reply>>();
const onSuccess = vi.fn<(reply: Reply) => void>();

/** Renders a probe that exposes the hook result; the spies come from `renderWithPlayer`. */
function mount() {
  const out: { current: UsePlayerCommandResult<string, Reply> | null } = { current: null };
  function Probe() {
    out.current = usePlayerCommand<string, Reply>({ send, stateVersionOf: (r) => r.stateVersion, onSuccess });
    return null;
  }
  const view = renderWithPlayer(<Probe />);
  const hook = (): UsePlayerCommandResult<string, Reply> => {
    if (out.current === null) throw new Error('not rendered');
    return out.current;
  };
  return { ...view, hook };
}

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
});

afterEach(() => {
  vi.useRealTimers();
});

describe('usePlayerCommand', () => {
  // Red when `noteVersions` is not called after a success: the next event would look like a gap and refetch for nothing.
  it('T23 sends a UUID commandId and expectedStateVersion = the snapshot version; success calls noteVersions({ stateVersion }), onSuccess and resync', async () => {
    send.mockResolvedValue({ stateVersion: 8 });
    const { hook, noteVersions, resync } = mount();

    let answer: Reply | null = null;
    await act(async () => {
      answer = await hook().run('go');
    });

    expect(answer).toEqual({ stateVersion: 8 });
    expect(send).toHaveBeenCalledTimes(1);
    const [input, envelope] = send.mock.calls[0] ?? [];
    expect(input).toBe('go');
    expect(envelope?.commandId).toMatch(UUID);
    expect(envelope?.expectedStateVersion).toBe(7);
    expect(noteVersions).toHaveBeenCalledWith({ stateVersion: 8 });
    expect(onSuccess).toHaveBeenCalledWith({ stateVersion: 8 });
    expect(resync).toHaveBeenCalledTimes(1);
    expect(hook().pending).toBe(false);
    expect(hook().message).toBeNull();
  });

  // Red when `?? COMMAND_TEXTS.FAILED` is removed: the message is undefined and the pupil sees nothing.
  it('CT-9 a refusal with a code that has no text shows COMMAND_TEXTS.FAILED; a CSRF_INVALID that reached the hook shows its own text; error holds the problem', async () => {
    const { hook } = mount();
    const unknown = aProblem(403, 'SOMETHING_NEW' as ProblemCode);
    send.mockRejectedValueOnce(unknown);
    await act(async () => {
      await hook().run('go');
    });
    expect(hook().message).toBe(COMMAND_TEXTS.FAILED);
    expect(hook().error).toBe(unknown);

    const csrf = aProblem(403, 'CSRF_INVALID');
    send.mockRejectedValueOnce(csrf);
    await act(async () => {
      await hook().run('again');
    });
    expect(hook().message).toBe(PROBLEM_TEXTS.CSRF_INVALID);
    expect(hook().error).toBe(csrf);
  });

  // Red when the pending guard is dropped: a double click would send the command twice.
  it('T24 a second run while pending sends nothing', async () => {
    let finish: (reply: Reply) => void = () => undefined;
    send.mockImplementation(() => new Promise<Reply>((resolve) => { finish = resolve; }));
    const { hook } = mount();

    let first: Promise<Reply | null> = Promise.resolve(null);
    act(() => {
      first = hook().run('go');
    });
    expect(hook().pending).toBe(true);
    let second: Reply | null | undefined;
    await act(async () => {
      second = await hook().run('go');
    });
    expect(second).toBeNull();
    expect(send).toHaveBeenCalledTimes(1);

    await act(async () => {
      finish({ stateVersion: 8 });
      await first;
    });
    expect(hook().pending).toBe(false);
  });

  // Red when every try (or every run) makes a new commandId: a lost answer would then be charged twice.
  it('T25 a network error is retried twice with the same envelope, then COMMAND_TEXTS.NETWORK; the next run with an equal input reuses the commandId, a different input gets a new one', async () => {
    send.mockRejectedValue(new Error('Network Error'));
    const { hook, resync } = mount();

    await act(async () => {
      const run = hook().run('buy');
      await vi.advanceTimersByTimeAsync(1000);
      await vi.advanceTimersByTimeAsync(3000);
      await run;
    });

    expect(send).toHaveBeenCalledTimes(3);
    const ids = send.mock.calls.map(([, envelope]) => envelope.commandId);
    expect(new Set(ids).size).toBe(1);
    expect(hook().message).toBe(COMMAND_TEXTS.NETWORK);
    expect(hook().pending).toBe(false);
    expect(resync).not.toHaveBeenCalled();

    send.mockClear().mockResolvedValue({ stateVersion: 8 });
    await act(async () => {
      await hook().run('buy');
    });
    expect(send.mock.calls[0]?.[1].commandId).toBe(ids[0]);

    send.mockClear().mockRejectedValue(new Error('Network Error'));
    await act(async () => {
      const run = hook().run('buy');
      await vi.advanceTimersByTimeAsync(4000);
      await run;
    });
    send.mockClear().mockResolvedValue({ stateVersion: 9 });
    await act(async () => {
      await hook().run('something else');
    });
    expect(send.mock.calls[0]?.[1].commandId).not.toBe(ids[0]);
  });

  // Red when the command is replayed after the resync: the intent would be applied on top of a state the pupil has not seen.
  it('T26 409 STATE_VERSION_CONFLICT awaits resync, shows COMMAND_TEXTS.CONFLICT and sends once', async () => {
    send.mockRejectedValue(aProblem(409, 'STATE_VERSION_CONFLICT', { currentStateVersion: 9 }));
    const { hook, resync } = mount();

    await act(async () => {
      await hook().run('go');
    });

    expect(send).toHaveBeenCalledTimes(1);
    expect(resync).toHaveBeenCalledTimes(1);
    expect(hook().message).toBe(COMMAND_TEXTS.CONFLICT);
    expect(hook().error?.code).toBe('STATE_VERSION_CONFLICT');
    expect(onSuccess).not.toHaveBeenCalled();
  });

  // Red when the pupil text is the server's `detail` instead of the constant of the code.
  it('T27 422 INSUFFICIENT_BALANCE gives its text without resync; 409 SESSION_PAUSED gives its text with resync; 401 calls refresh; 429 names retryAfterSeconds', async () => {
    const detail = 'SERVER-SIDE TEXT';
    const { hook, resync, refresh } = mount();
    const attempt = async (problem: Error): Promise<void> => {
      send.mockRejectedValueOnce(problem);
      await act(async () => {
        await hook().run('go');
      });
    };

    await attempt(aProblem(422, 'INSUFFICIENT_BALANCE', { detail }));
    expect(hook().message).toBe(PROBLEM_TEXTS.INSUFFICIENT_BALANCE);
    expect(resync).not.toHaveBeenCalled();

    await attempt(aProblem(409, 'SESSION_PAUSED', { detail }));
    expect(hook().message).toBe(PROBLEM_TEXTS.SESSION_PAUSED);
    expect(resync).toHaveBeenCalledTimes(1);

    await attempt(aProblem(401, 'UNAUTHENTICATED', { detail }));
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(hook().message).toBe(PROBLEM_TEXTS.UNAUTHENTICATED);

    await attempt(aProblem(429, 'RATE_LIMITED', { detail, retryAfterSeconds: 12 }));
    expect(hook().message).toBe(COMMAND_TEXTS.RATE_LIMITED(12));
    expect(hook().message).not.toContain(detail);

    act(() => {
      hook().clear();
    });
    await waitFor(() => {
      expect(hook().message).toBeNull();
    });
    expect(hook().error).toBeNull();
  });

  // Red when `finish` sets state after unmount: React would warn and a dead page would be updated.
  it('T84 a command that finishes after unmount sets no state and shows no warning', async () => {
    const errors = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    let finish: (reply: Reply) => void = () => undefined;
    send.mockImplementation(() => new Promise<Reply>((resolve) => { finish = resolve; }));
    const { hook, unmount } = mount();
    let running: Promise<Reply | null> = Promise.resolve(null);
    act(() => {
      running = hook().run('go');
    });

    unmount();
    await act(async () => {
      finish({ stateVersion: 8 });
      await running;
    });

    expect(send).toHaveBeenCalledTimes(1);
    expect(errors).not.toHaveBeenCalled();
  });

  // Red when a cancelled request is retried like a network error.
  it('T85 a cancelled request is not retried and shows no text', async () => {
    send.mockRejectedValue(Object.assign(new Error('canceled'), { name: 'CanceledError' }));
    const { hook } = mount();

    await act(async () => {
      await hook().run('go');
    });

    expect(send).toHaveBeenCalledTimes(1);
    expect(hook().message).toBeNull();
    expect(hook().error).toBeNull();
    expect(hook().pending).toBe(false);
  });

  // Red when the missing delay becomes 0 seconds in the text.
  it('T86 a 429 without retryAfterSeconds names 1 second', async () => {
    send.mockRejectedValue(aProblem(429, 'RATE_LIMITED'));
    const { hook } = mount();

    await act(async () => {
      await hook().run('go');
    });

    expect(hook().message).toBe(COMMAND_TEXTS.RATE_LIMITED(1));
  });

  // Red when the version comparison is dropped: a request that did reach the server would be replayed with its old commandId.
  it('T140 after a network failure the next equal input reuses the commandId at the same snapshot version and gets a new one once the version moved on', async () => {
    send.mockRejectedValue(new Error('Network Error'));
    const resync = vi.fn(() => Promise.resolve());
    const probe: { current: UsePlayerCommandResult<string, Reply> | null } = { current: null };
    function Probe() {
      probe.current = usePlayerCommand<string, Reply>({ send, stateVersionOf: (r) => r.stateVersion });
      return null;
    }
    const tree = (version: number) => (
      <MemoryRouter>
        <ConnectionProvider value={{ status: 'online', syncing: false, lastSyncAt: null, resync, noteVersions: vi.fn() }}>
          <PlayerContext
            value={{ snapshot: aPlayerSnapshot({ version }), liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: vi.fn(), refresh: () => Promise.resolve() }}
          >
            <Probe />
          </PlayerContext>
        </ConnectionProvider>
      </MemoryRouter>
    );
    const view = render(tree(7));
    const run = async (): Promise<void> => {
      await act(async () => {
        const pending = probe.current?.run('buy');
        await vi.advanceTimersByTimeAsync(4000);
        await pending;
      });
    };

    await run();
    const first = send.mock.calls[0]?.[1];
    expect(send).toHaveBeenCalledTimes(3);

    send.mockClear();
    await run();
    expect(send.mock.calls[0]?.[1].commandId).toBe(first?.commandId);
    expect(send.mock.calls[0]?.[1].expectedStateVersion).toBe(7);

    view.rerender(tree(9));
    send.mockClear();
    await run();
    expect(send.mock.calls[0]?.[1].commandId).not.toBe(first?.commandId);
    expect(send.mock.calls[0]?.[1].expectedStateVersion).toBe(9);
  });
});
