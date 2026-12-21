import { describe, expect, it } from 'vitest';

import { aDashboard, aMe, aRow, aSessionOf, aStageProgress, aSummary, participantIdOf } from '@/test/adminBuilders';
import { aBoard, aStep, anEvent } from '@/test/uiKitBuilders';
import type { AdminDashboard, ParticipantStatusData } from '@/types';

import { type AdminState, currentSessionId, eventToAction, initialAdminState, reduceAdmin, withLiveSession } from './adminDashboard';

type State = AdminState<Error>;

const loaded = (dashboard: AdminDashboard = aDashboard({ participants: [aRow('Anna')] })): State =>
  reduceAdmin(initialAdminState<Error>(aMe()), { type: 'dashboard/loaded', dashboard });

const rowOf = (state: State, alias: string) => state.dashboard?.participants.find((r) => r.participant.alias === alias);

const statusData = (alias: string, overrides: Partial<ParticipantStatusData> = {}): ParticipantStatusData => ({
  participant: { ...aRow(alias).participant },
  stage: 1,
  stages: [aStageProgress(1)],
  change: 'ONLINE',
  ...overrides,
});

describe('reduceAdmin', () => {
  // Red when the version check of `session/changed` is dropped.
  it('T07 dashboard/loaded replaces; a lower session version, a stale leaderboard are ignored; reset keeps admin', () => {
    const state = loaded();
    const replaced = reduceAdmin(state, { type: 'dashboard/loaded', dashboard: aDashboard({ session: aSessionOf(9) }) });
    expect(replaced.dashboard?.session.version).toBe(9);
    expect(replaced.loading).toBe(false);

    expect(reduceAdmin(state, { type: 'session/changed', session: aSessionOf(4) })).toBe(state);
    const newer = reduceAdmin(state, { type: 'session/changed', session: aSessionOf(6, { paused: true }) });
    expect(newer.dashboard?.session).toMatchObject({ version: 6, paused: true });

    expect(reduceAdmin(state, { type: 'leaderboard/changed', leaderboard: aBoard({ version: 3 }) })).toBe(state);
    expect(reduceAdmin(state, { type: 'leaderboard/changed', leaderboard: aBoard({ version: 4 }) }).dashboard?.leaderboard.version).toBe(4);

    const reset = reduceAdmin(state, { type: 'reset' });
    expect(reset.dashboard).toBeNull();
    expect(reset.admin).toEqual(aMe());
  });

  it('T07b keeps the old dashboard while loading or after a failure, and replaces analytics only', () => {
    const state = loaded();
    const started = reduceAdmin(state, { type: 'load/started' });
    expect(started).toMatchObject({ loading: true });
    const failed = reduceAdmin(started, { type: 'load/failed', error: new Error('x') });
    expect(failed.loading).toBe(false);
    expect(failed.error).toBeInstanceOf(Error);
    expect(failed.dashboard).toBe(state.dashboard);

    const analytics = { ...aDashboard().analytics, attemptsTotal: 7 };
    const next = reduceAdmin(state, { type: 'analytics/loaded', analytics });
    expect(next.dashboard?.analytics.attemptsTotal).toBe(7);
    expect(next.dashboard?.participants).toBe(state.dashboard?.participants);
    expect(reduceAdmin(initialAdminState<Error>(null), { type: 'analytics/loaded', analytics }).dashboard).toBeNull();
    expect(reduceAdmin(state, { type: 'me/loaded', admin: null }).admin).toBeNull();
  });

  // Red when an unknown participant id is ignored.
  it('T08 participant/changed replaces a known row\'s status fields; an unknown id appends a default row', () => {
    const state = loaded();
    const data = statusData('Anna', { stage: 2, stages: [aStageProgress(2, { attemptsUsed: 1 })] });
    data.participant = { ...data.participant, status: 'WAITING', online: false };

    const changed = reduceAdmin(state, { type: 'participant/changed', data });
    expect(rowOf(changed, 'Anna')).toMatchObject({ stage: 2, walletBalance: 10 });
    expect(rowOf(changed, 'Anna')?.participant).toMatchObject({ status: 'WAITING', online: false });
    expect(rowOf(changed, 'Anna')?.stages).toEqual(data.stages);

    const added = reduceAdmin(state, { type: 'participant/changed', data: statusData('Boris', { stage: 0, stages: [] }) });
    expect(added.dashboard?.participants.map((r) => r.participant.alias)).toEqual(['Anna', 'Boris']);
    expect(rowOf(added, 'Boris')).toMatchObject({ walletBalance: 0, currentModelId: '', currentModelRevision: 1, hiddenLayerSizes: [], activeAttemptId: null, activeTrainingJobId: null, lastStrategy: null, stageScores: [], overallScore: 0 });
    expect(reduceAdmin(initialAdminState<Error>(null), { type: 'participant/changed', data })).toEqual(initialAdminState(null));
  });

  const finished = (id: string, stateVersion = 1) =>
    anEvent('attempt.finished', 6, {
      participantId: participantIdOf('Anna'),
      stateVersion,
      walletBalance: 25,
      stages: [aStageProgress(1, { attemptsUsed: 2 })],
      scores: { stages: [{ stageNo: 1, attemptId: 'a1', attemptNo: 1, quality: 80, speed: 60, combined: 70, simulatedTicks: 10 }], overallScore: 35, finalStanding: null },
    }, id);

  // Red when `attemptsUsed` is incremented instead of replacing `stages`.
  it('T09 attempt.step sets activeAttemptId; attempt.finished replaces stages, scores, wallet and clears it, idempotently', () => {
    const anna = participantIdOf('Anna');
    const state = loaded();
    const stepped = reduceAdmin(state, { type: 'event/applied', event: anEvent('attempt.step', 6, { participantId: anna, attemptId: 'a1', step: aStep() }) });
    expect(rowOf(stepped, 'Anna')?.activeAttemptId).toBe('a1');
    expect(reduceAdmin(stepped, { type: 'event/applied', event: anEvent('attempt.step', 7, { participantId: anna, attemptId: 'a1', step: aStep({ stepNo: 2 }) }) })).toBe(stepped);

    const once = reduceAdmin(stepped, { type: 'event/applied', event: finished('e1') });
    const row = rowOf(once, 'Anna');
    expect(row).toMatchObject({ activeAttemptId: null, walletBalance: 25, overallScore: 35 });
    expect(row?.stages[0]?.attemptsUsed).toBe(2);
    expect(row?.stageScores).toHaveLength(1);
    const twice = reduceAdmin(once, { type: 'event/applied', event: finished('e2') });
    expect(twice.dashboard?.participants).toEqual(once.dashboard?.participants);
  });

  // Red when `activeTrainingJobId` stays set on `training.finished`.
  it('T10 model.updated sets model id, revision, layers; training.progress and finished set and clear the job id', () => {
    const anna = participantIdOf('Anna');
    let state = loaded();
    state = reduceAdmin(state, { type: 'event/applied', event: anEvent('model.updated', 6, { participantId: anna, modelId: 'm2', revision: 2, hiddenLayerSizes: [4, 2] }) });
    expect(rowOf(state, 'Anna')).toMatchObject({ currentModelId: 'm2', currentModelRevision: 2, hiddenLayerSizes: [4, 2] });

    const progress = anEvent('training.progress', 7, { participantId: anna, jobId: 'j9' });
    state = reduceAdmin(state, { type: 'event/applied', event: progress });
    expect(rowOf(state, 'Anna')?.activeTrainingJobId).toBe('j9');
    expect(reduceAdmin(state, { type: 'event/applied', event: progress })).toBe(state);

    const job = { ...anEvent('training.finished', 8).data.job, strategy: 'CAUTIOUS' as const };
    state = reduceAdmin(state, { type: 'event/applied', event: anEvent('training.finished', 8, { participantId: anna, walletBalance: 3, job }) });
    expect(rowOf(state, 'Anna')).toMatchObject({ activeTrainingJobId: null, walletBalance: 3, lastStrategy: 'CAUTIOUS' });
  });

  // Red when `currentSessionId` returns `items[0]` regardless of status.
  it('T11 an event touches only its participant\'s row; events before the first load change nothing', () => {
    const state = loaded(aDashboard({ participants: [aRow('Anna'), aRow('Boris')] }));
    const next = reduceAdmin(state, { type: 'event/applied', event: anEvent('model.updated', 6, { participantId: participantIdOf('Boris'), modelId: 'mB', revision: 4, hiddenLayerSizes: [] }) });
    expect(rowOf(next, 'Anna')).toBe(rowOf(state, 'Anna'));
    expect(rowOf(next, 'Boris')?.currentModelRevision).toBe(4);

    const empty = initialAdminState<Error>(aMe());
    const ignored = reduceAdmin(empty, { type: 'event/applied', event: anEvent('model.updated', 6, { participantId: participantIdOf('Boris') }) });
    expect(ignored).toBe(empty);
    expect(reduceAdmin(state, { type: 'event/applied', event: anEvent('model.updated', 6, { participantId: 'unknown' }) })).toBe(state);
    expect(reduceAdmin(state, { type: 'event/applied', event: anEvent('session.updated', 6) })).toBe(state);
  });
});

describe('currentSessionId and withLiveSession', () => {
  const at = (id: string, status: 'LOBBY' | 'ACTIVE' | 'FINISHED' | 'CANCELLED', version = 1) => aSummary(aSessionOf(version, { id, status }));

  it('T11b picks the live session, else the newest FINISHED, else null', () => {
    expect(currentSessionId([at('old', 'FINISHED'), at('live', 'ACTIVE')])).toBe('live');
    expect(currentSessionId([at('new', 'FINISHED'), at('old', 'FINISHED')])).toBe('new');
    expect(currentSessionId([at('x', 'CANCELLED'), at('old', 'FINISHED')])).toBeNull();
    expect(currentSessionId([])).toBeNull();
  });

  it('T11c withLiveSession lays a newer dashboard session over the list and leaves older or unknown ones', () => {
    const items = [at('s1', 'LOBBY', 3)];
    expect(withLiveSession(items, null)).toBe(items);
    const newer = aSessionOf(5, { id: 's1', status: 'ACTIVE' });
    expect(withLiveSession(items, newer)[0]?.session).toBe(newer);
    expect(withLiveSession(items, aSessionOf(2, { id: 's1' }))).toBe(items);
    expect(withLiveSession(items, aSessionOf(9, { id: 'other' }))).toBe(items);
  });
});

describe('eventToAction', () => {
  it('T11d maps each event kind to its action, or leaves it to the reducer as an applied event', () => {
    expect(eventToAction(anEvent('session.paused', 2))?.type).toBe('session/changed');
    expect(eventToAction(anEvent('session.finished', 2))?.type).toBe('session/changed');
    expect(eventToAction(anEvent('participant.status', 2))?.type).toBe('participant/changed');
    expect(eventToAction(anEvent('leaderboard.updated', 2))?.type).toBe('leaderboard/changed');
    expect(eventToAction(anEvent('attempt.finished', 2))?.type).toBe('event/applied');
    expect(eventToAction(anEvent('training.progress', 2))?.type).toBe('event/applied');
  });
});

describe('presentation.updated', () => {
  // Red when the admin reducer changes on the applied event.
  it('F07 the admin reducer leaves the state as it was for an applied presentation.updated', () => {
    const state = loaded();
    const event = anEvent('presentation.updated', 8, { slideIndex: 3, version: 2 });

    expect(reduceAdmin(state, { type: 'event/applied', event })).toBe(state);
  });

  // Red when `eventToAction` maps the event to `event/applied` or `session/changed`.
  it('F28 eventToAction maps presentation.updated to no action', () => {
    expect(eventToAction(anEvent('presentation.updated', 8, { slideIndex: 3, version: 2 }))).toBeNull();
  });
});
