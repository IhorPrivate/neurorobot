import { describe, expect, it } from 'vitest';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { aBoard, anEvent } from '@/test/uiKitBuilders';

import { bannerState, initialSyncState, judgeEvent, notedBeyond, noteVersions, SEEN_IDS_LIMIT, skipToStep } from './syncRules';

const fresh = (sessionVersion = 5, stateVersion: number | null = null, leaderboardVersion: number | null = null) =>
  initialSyncState({ sessionVersion, stateVersion, leaderboardVersion });

describe('syncRules', () => {
  // Red when a version more than one ahead is applied instead of reported as a gap.
  it('T11 session.* with v < known is ignored, other events with v < known apply, v = known and known+1 apply, v > known+1 is a gap', () => {
    const state = fresh(5);

    expect(judgeEvent(state, anEvent('session.paused', 4)).verdict).toBe('ignore');
    expect(judgeEvent(state, anEvent('participant.status', 3)).verdict).toBe('apply');
    expect(judgeEvent(state, anEvent('session.paused', 5)).verdict).toBe('apply');
    const next = judgeEvent(state, anEvent('session.resumed', 6));
    expect(next.verdict).toBe('apply');
    expect(next.state.sessionVersion).toBe(6);
    const gap = judgeEvent(state, anEvent('session.paused', 7));
    expect(gap).toMatchObject({ verdict: 'gap', stepGapAttemptId: null });
    expect(gap.state).toBe(state);
  });

  // Red when one counter is shared by all participants, so p2's first event is judged against p1's version.
  it('T12 state counter per participantId: unknown apply, v < known ignore, known+1 apply, known+2 gap; participants are independent', () => {
    const first = judgeEvent(fresh(5), anEvent('model.updated', 5, { participantId: 'p1', stateVersion: 7 }));
    expect(first.verdict).toBe('apply');

    const at = (participantId: string, stateVersion: number) =>
      judgeEvent(first.state, anEvent('model.updated', 5, { participantId, stateVersion })).verdict;
    expect(at('p1', 6)).toBe('ignore');
    expect(at('p1', 8)).toBe('apply');
    expect(at('p1', 9)).toBe('gap');
    expect(at('p2', 2)).toBe('apply');
  });

  // Red when the state version of the fetched snapshot is not used for the first event of a participant.
  it('T12b the fetched state version judges the first state event; a gap against it is reported', () => {
    const state = fresh(5, 4);

    expect(judgeEvent(state, anEvent('attempt.finished', 5, { participantId: 'p1', stateVersion: 5 })).verdict).toBe('apply');
    expect(judgeEvent(state, anEvent('training.finished', 5, { participantId: 'p1', stateVersion: 6 })).verdict).toBe('gap');
    expect(judgeEvent(state, anEvent('model.updated', 5, { participantId: 'p1', stateVersion: 3 })).verdict).toBe('ignore');
  });

  // Red when `<` replaces `<=`, so that a repeated step number is applied again.
  it('T13 attempt.step per attemptId: first apply, <= last ignore, last+2 gap with stepGapAttemptId', () => {
    const step = (attemptId: string, stepNo: number) =>
      anEvent('attempt.step', 5, { attemptId, step: { ...anEvent('attempt.step', 5).data.step, stepNo } });
    const first = judgeEvent(fresh(5), step('a1', 1));
    expect(first.verdict).toBe('apply');

    expect(judgeEvent(first.state, step('a1', 1)).verdict).toBe('ignore');
    expect(judgeEvent(first.state, step('a1', 2)).verdict).toBe('apply');
    expect(judgeEvent(first.state, step('a1', 3))).toMatchObject({ verdict: 'gap', stepGapAttemptId: 'a1' });
    expect(judgeEvent(first.state, step('a2', 4)).verdict).toBe('apply');
  });

  // Red when a board version jump is reported as a gap, or an old episode count is applied.
  it('T14 training.progress with fewer episodes is ignored; leaderboard.updated v <= known ignored, v > known+1 applies', () => {
    const progress = (completedEpisodes: number) => anEvent('training.progress', 5, { jobId: 'j1', completedEpisodes });
    const afterTen = judgeEvent(fresh(5), progress(10));
    expect(afterTen.verdict).toBe('apply');
    expect(judgeEvent(afterTen.state, progress(5)).verdict).toBe('ignore');
    expect(judgeEvent(afterTen.state, progress(15)).verdict).toBe('apply');

    const board = (version: number) => anEvent('leaderboard.updated', 5, aBoard({ version }));
    const state = fresh(5, null, 4);
    expect(judgeEvent(state, board(4)).verdict).toBe('ignore');
    expect(judgeEvent(state, board(9))).toMatchObject({ verdict: 'apply', stepGapAttemptId: null });
    expect(judgeEvent(fresh(5), board(1)).verdict).toBe('apply');
  });

  // Red when the id check is removed, so a replayed event with a valid version is applied twice.
  it('T15 a duplicate event id is ignored, even with a valid version', () => {
    const event = anEvent('session.paused', 5);
    const once = judgeEvent(fresh(5), event);
    expect(once.verdict).toBe('apply');

    expect(judgeEvent(once.state, event).verdict).toBe('ignore');
  });

  // Red when the list of remembered ids grows without a limit.
  it('T15b only the last SEEN_IDS_LIMIT event ids are remembered', () => {
    let state = fresh(5);
    const first = anEvent('participant.status', 5);
    state = judgeEvent(state, first).state;
    for (let i = 0; i < SEEN_IDS_LIMIT; i += 1) state = judgeEvent(state, anEvent('participant.status', 5)).state;

    expect(state.seenIds).toHaveLength(SEEN_IDS_LIMIT);
    expect(state.seenIds).not.toContain(first.id);
  });

  // Red when a status shows the wrong text or the retry offer is wrong.
  it('T15c bannerState: texts and retry per status, null for idle and for online in sync', () => {
    expect(bannerState('idle', false)).toBeNull();
    expect(bannerState('idle', true)).toBeNull();
    expect(bannerState('online', false)).toBeNull();
    expect(bannerState('online', true)).toEqual({ text: NETWORK_TEXTS.SYNCING, retry: false });
    expect(bannerState('connecting', false)).toEqual({ text: NETWORK_TEXTS.CONNECTING, retry: false });
    expect(bannerState('reconnecting', false)).toEqual({ text: NETWORK_TEXTS.RECONNECTING, retry: true });
    expect(bannerState('offline', false)).toEqual({ text: NETWORK_TEXTS.OFFLINE, retry: true });
  });

  // Red when a noted state version raises only the pending counter although participant counters exist.
  it('T15d noteVersions only raises: session version, the pending state version, or every participant counter; skipToStep moves the step counter of an attempt', () => {
    const base = fresh(5);
    expect(noteVersions(base, { sessionVersion: 3 })).toBe(base);
    expect(noteVersions(base, { sessionVersion: 8 }).sessionVersion).toBe(8);

    expect(noteVersions(fresh(5, null), { stateVersion: 4 }).pendingStateVersion).toBe(4);
    expect(noteVersions(fresh(5, 6), { stateVersion: 4 }).pendingStateVersion).toBe(6);

    const withParticipants = { ...fresh(5, 3), stateVersions: { p1: 7, p2: 2 } };
    const noted = noteVersions(withParticipants, { stateVersion: 5 });
    expect(noted.stateVersions).toEqual({ p1: 7, p2: 5 });
    expect(noted.pendingStateVersion).toBe(3);

    const step = anEvent('attempt.step', 5, { attemptId: 'a1', step: { ...anEvent('attempt.step', 5).data.step, stepNo: 4 } });
    expect(skipToStep(base, step).steps).toEqual({ a1: 4 });
    expect(skipToStep(base, anEvent('session.paused', 5))).toBe(base);
  });

  // Red when a noted version is compared without its margin, or a participant counter is skipped for the pending one.
  it('T15e notedBeyond: session and state versions more than the margin above the counter; every participant counter; nothing known is never beyond', () => {
    const base = fresh(5, 5);
    expect(notedBeyond(base, { sessionVersion: 6 }, 1)).toBe(false);
    expect(notedBeyond(base, { sessionVersion: 7 }, 1)).toBe(true);
    expect(notedBeyond(base, { stateVersion: 6 }, 1)).toBe(false);
    expect(notedBeyond(base, { stateVersion: 7 }, 1)).toBe(true);
    expect(notedBeyond(base, { stateVersion: 6 }, 0)).toBe(true);
    expect(notedBeyond(base, { stateVersion: 5 }, 0)).toBe(false);
    expect(notedBeyond(base, {}, 0)).toBe(false);
    expect(notedBeyond(fresh(5, null), { stateVersion: 99 }, 1)).toBe(false);
    const keyed = judgeEvent(base, anEvent('attempt.finished', 5, { participantId: 'p1', stateVersion: 6 })).state;
    expect(notedBeyond(keyed, { stateVersion: 7 }, 1)).toBe(false);
    expect(notedBeyond(keyed, { stateVersion: 8 }, 1)).toBe(true);
    expect(notedBeyond(keyed, { stateVersion: 7 }, 0)).toBe(true);
  });

  // Red when the `presentation.updated` case of `judgeKind` answers `ignore`.
  it('F06 presentation.updated applies at the known session version and is a gap beyond known + 1', () => {
    const state = fresh(5);
    const at = (version: number) => judgeEvent(state, anEvent('presentation.updated', version, { slideIndex: 2, version: 1 }));

    expect(at(5).verdict).toBe('apply');
    expect(at(6).verdict).toBe('apply');
    expect(at(7)).toMatchObject({ verdict: 'gap', stepGapAttemptId: null });
  });
});
