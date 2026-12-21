import { describe, expect, it } from 'vitest';

import { aPlayerSnapshot, aPlayerWorld, aStageProgress, anAttempt, aTrainingJob } from '@/test/playerBuilders';
import { aSession, aState, aStep, anEvent } from '@/test/uiKitBuilders';
import type { AttemptFinishedData, PlayerSnapshot, TrainingProgressData } from '@/types';

import { eventToAction, INITIAL_PLAYER_STATE, type PlayerAction, type PlayerState, playerReducer } from './playerReducer';

const ATTEMPT_ID = 'a1';

/** Folds actions over the reducer, from the empty state or from `from`. */
function run(actions: PlayerAction[], from: PlayerState = INITIAL_PLAYER_STATE): PlayerState {
  return actions.reduce(playerReducer, from);
}

const loaded = (snapshot: PlayerSnapshot): PlayerAction => ({ type: 'snapshot/loaded', snapshot });

/** A snapshot of stage 1 with a running attempt at `stepNo`. */
function running(stepNo = 0, overrides: Partial<PlayerSnapshot> = {}): PlayerSnapshot {
  return aPlayerSnapshot({
    activeAttempt: { id: ATTEMPT_ID, stageNo: 1, attemptNo: 1, modelId: 'm1', stepNo, state: aState({}, stepNo) },
    ...overrides,
  });
}

const step = (stepNo: number, attemptId = ATTEMPT_ID, stageNo = 1): PlayerAction => ({
  type: 'attempt/step',
  data: { participantId: 'p1', attemptId, stageNo, attemptNo: 1, step: aStep({ stepNo, state: aState({ x: stepNo }, stepNo) }) },
});

function finishedData(overrides: Partial<AttemptFinishedData> = {}): AttemptFinishedData {
  return {
    participantId: 'p1',
    stateVersion: 9,
    attempt: anAttempt({ id: ATTEMPT_ID }),
    newBest: true,
    coinsEarned: 40,
    walletBalance: 140,
    stages: [aStageProgress(1, { attemptsUsed: 1 }), aStageProgress(2)],
    scores: { stages: [], overallScore: 35, finalStanding: null },
    ...overrides,
  };
}

function progressData(overrides: Partial<TrainingProgressData> = {}): TrainingProgressData {
  return {
    participantId: 'p1',
    jobId: 'j1',
    status: 'RUNNING',
    requestedEpisodes: 100,
    completedEpisodes: 20,
    epsilon: 0.5,
    window: { fromEpisode: 1, toEpisode: 20, meanReward: 0.4, successRate: 0.25, meanSteps: 12 },
    summary: aTrainingJob().summary,
    ...overrides,
  };
}

describe('playerReducer', () => {
  // Red when the reducer always resets `steps` to [] on a loaded snapshot of the same attempt.
  it('T06 snapshot/loaded builds the live attempt from activeAttempt; the same id keeps its steps; a null attempt keeps a finished live attempt and drops a running one; the live training keeps its curve for the same job', () => {
    const first = run([loaded(running(0))]);
    expect(first.liveAttempt).toMatchObject({ attemptId: ATTEMPT_ID, stageNo: 1, attemptNo: 1, tickIntervalMs: 400, steps: [], result: null });

    const withSteps = run([step(1), step(2)], first);
    const again = run([loaded(running(2))], withSteps);
    expect(again.liveAttempt?.steps.map((s) => s.stepNo)).toEqual([1, 2]);

    const other = run([loaded(running(0, { activeAttempt: { id: 'a2', stageNo: 1, attemptNo: 2, modelId: 'm1', stepNo: 0, state: aState() } }))], withSteps);
    expect(other.liveAttempt).toMatchObject({ attemptId: 'a2', steps: [] });

    const dropped = run([loaded(aPlayerSnapshot())], withSteps);
    expect(dropped.liveAttempt).toBeNull();
    const done = run([{ type: 'attempt/finished', data: finishedData() }], withSteps);
    expect(run([loaded(aPlayerSnapshot())], done).liveAttempt?.result?.id).toBe(ATTEMPT_ID);

    const job = aTrainingJob({ id: 'j1' });
    const training = run([loaded(aPlayerSnapshot({ activeTraining: job })), { type: 'training/progress', data: progressData() }]);
    expect(training.liveTraining?.curve).toHaveLength(1);
    const reloaded = run([loaded(aPlayerSnapshot({ activeTraining: { ...job, completedEpisodes: 25 } }))], training);
    expect(reloaded.liveTraining).toMatchObject({ jobId: 'j1', completedEpisodes: 25 });
    expect(reloaded.liveTraining?.curve).toHaveLength(1);
    const another = run([loaded(aPlayerSnapshot({ activeTraining: aTrainingJob({ id: 'j2' }) }))], training);
    expect(another.liveTraining?.curve).toEqual([]);
  });

  // Red when a step is appended without the `last + 1` check (a duplicate or a gap would be accepted).
  it('T07 attempt/step appends only stepNo == last + 1, ignores duplicates and older steps, and starts a new live attempt for another id with the tickIntervalMs of the level', () => {
    const world = aPlayerWorld();
    const level2 = world.levels.map((l) => (l.stageNo === 2 ? { ...l, tickIntervalMs: 300 } : l));
    const base = run([loaded(aPlayerSnapshot({ world: { ...world, levels: level2 } }))]);

    const s1 = run([step(1)], base);
    expect(s1.liveAttempt?.steps.map((s) => s.stepNo)).toEqual([1]);
    expect(s1.liveAttempt?.tickIntervalMs).toBe(400);
    expect(run([step(2)], s1).liveAttempt?.steps.map((s) => s.stepNo)).toEqual([1, 2]);
    expect(run([step(1)], s1).liveAttempt?.steps).toHaveLength(1); // duplicate
    const s3 = run([step(2), step(3)], s1);
    expect(run([step(2)], s3).liveAttempt?.steps).toHaveLength(3); // older
    expect(run([step(5)], s1).liveAttempt?.steps).toHaveLength(1); // a gap is not appended
    expect(s3.liveAttempt?.state).toEqual(aState({ x: 3 }, 3));

    const switched = run([step(1, 'a9', 2)], s3);
    expect(switched.liveAttempt).toMatchObject({ attemptId: 'a9', stageNo: 2, tickIntervalMs: 300 });
    expect(switched.liveAttempt?.steps.map((s) => s.stepNo)).toEqual([1]);
  });

  // Red when `activeAttempt` stays set after the settle, so the page keeps showing a run that is over.
  it('T08 attempt/finished sets the result, updates balance, stages, scores, attemptsUsed and version, and clears activeAttempt', () => {
    const state = run([loaded(running(2)), step(1), step(2)]);
    const data = finishedData();

    const after = run([{ type: 'attempt/finished', data }], state);

    expect(after.liveAttempt?.result).toEqual(data.attempt);
    expect(after.snapshot).toMatchObject({
      walletBalance: 140,
      attemptsUsed: 1,
      stages: data.stages,
      scores: data.scores,
      version: 9,
      activeAttempt: null,
    });
    // an older version does not move the snapshot back
    const old = run([{ type: 'attempt/finished', data: finishedData({ stateVersion: 3 }) }], state);
    expect(old.snapshot?.version).toBe(7);
  });

  // Red when `onFinished` lays the payload over a snapshot of the same version (the A46-1 interleaving of the finish).
  it('T08b attempt/finished of the abort by the finish, applied after the refetch of session.finished at the same stateVersion, keeps the finalStanding of the snapshot', () => {
    const standing = { participantCount: 4, overallPosition: 4, qualityPosition: 4, speedPosition: 4 };
    const beforeFinish = run([loaded(running(2, { version: 8 })), step(1), step(2)]);
    const refetched = run(
      [loaded(aPlayerSnapshot({ version: 9, scores: { stages: [], overallScore: 0, finalStanding: standing } }))],
      beforeFinish,
    );
    const aborted = finishedData({
      stateVersion: 9,
      attempt: anAttempt({ id: ATTEMPT_ID, status: 'ABORTED' }),
      newBest: false,
      coinsEarned: 0,
      scores: { stages: [], overallScore: 0, finalStanding: null },
    });

    const after = run([{ type: 'attempt/finished', data: aborted }], refetched);

    expect(after.snapshot).toBe(refetched.snapshot);
    expect(after.snapshot?.scores.finalStanding).toEqual(standing);
    expect(after.snapshot?.activeAttempt).toBeNull();
  });

  // Red when the guard also swallows the next version (`<= snapshot.version + 1`): the normal settle would stop updating scores and balance.
  it('T08c attempt/finished at stateVersion N+1 over a snapshot at N still applies scores, balance and version', () => {
    const state = run([loaded(running(2, { version: 8 })), step(1), step(2)]);
    const scores = { stages: [], overallScore: 35, finalStanding: null };

    const after = run([{ type: 'attempt/finished', data: finishedData({ stateVersion: 9, walletBalance: 140, scores }) }], state);

    expect(after.snapshot).toMatchObject({ walletBalance: 140, version: 9, scores, activeAttempt: null });
  });

  // Red when the version comparison is dropped: a late answer of an old command would overwrite newer state.
  it('T09 state/patched is ignored when stateVersion is below the snapshot version; a patch with activeAttempt rebuilds the live attempt', () => {
    const state = run([loaded(aPlayerSnapshot())]);

    const stale = run([{ type: 'state/patched', stateVersion: 6, patch: { walletBalance: 1 } }], state);
    expect(stale).toBe(state);
    const current = run([{ type: 'state/patched', stateVersion: 7, patch: { walletBalance: 55 } }], state);
    expect(current.snapshot).toMatchObject({ walletBalance: 55, version: 7 });

    const patch: Partial<PlayerSnapshot> = { activeAttempt: { id: 'a5', stageNo: 1, attemptNo: 1, modelId: 'm1', stepNo: 0, state: aState() } };
    const started = run([{ type: 'state/patched', stateVersion: 8, patch }], state);
    expect(started.snapshot?.version).toBe(8);
    expect(started.liveAttempt).toMatchObject({ attemptId: 'a5', steps: [] });
    expect(run([{ type: 'state/patched', stateVersion: 8, patch: { walletBalance: 1 } }], started).liveAttempt).toBe(started.liveAttempt);
  });

  // Red when the window is appended on every progress event, so one window is drawn twice.
  it('T10 training/progress appends a window once per toEpisode, window null changes status only; training/finished sets lastTraining, clears activeTraining, sets balance', () => {
    const base = run([loaded(aPlayerSnapshot({ activeTraining: aTrainingJob({ id: 'j1' }) }))]);

    const one = run([{ type: 'training/progress', data: progressData() }], base);
    expect(one.liveTraining?.curve).toEqual([{ toEpisode: 20, meanReward: 0.4, successRate: 0.25 }]);
    const repeated = run([{ type: 'training/progress', data: progressData() }], one);
    expect(repeated.liveTraining?.curve).toHaveLength(1);
    const next = run([{ type: 'training/progress', data: progressData({ completedEpisodes: 40, window: { fromEpisode: 21, toEpisode: 40, meanReward: 0.6, successRate: 0.5, meanSteps: 10 } }) }], one);
    expect(next.liveTraining?.curve.map((p) => p.toEpisode)).toEqual([20, 40]);
    const paused = run([{ type: 'training/progress', data: progressData({ status: 'PAUSED', completedEpisodes: 40, window: null }) }], next);
    expect(paused.liveTraining).toMatchObject({ status: 'PAUSED', completedEpisodes: 40 });
    expect(paused.liveTraining?.curve).toHaveLength(2);
    const behind = run([{ type: 'training/progress', data: progressData({ completedEpisodes: 10, window: null }) }], next);
    expect(behind).toBe(next);

    const job = aTrainingJob({ id: 'j1', status: 'COMPLETED', completedEpisodes: 100, outputModelId: 'm2' });
    const done = run([{ type: 'training/finished', data: { participantId: 'p1', stateVersion: 9, job, refundedAmount: 0, walletBalance: 70 } }], next);
    expect(done.snapshot).toMatchObject({ lastTraining: job, activeTraining: null, walletBalance: 70, version: 9 });
    expect(done.liveTraining).toMatchObject({ jobId: 'j1', status: 'COMPLETED' });
    expect(done.liveTraining?.curve).toHaveLength(2);
  });

  // Red when the `lastTraining.id` check of `onProgress` is gone: a late progress event would show "Триває навчання" again.
  it('T131 a training/progress after training/finished keeps COMPLETED and the curve; after snapshot/loaded with lastTraining = the job a late progress creates no live job', () => {
    const base = run([loaded(aPlayerSnapshot({ activeTraining: aTrainingJob({ id: 'j1' }) })), { type: 'training/progress', data: progressData() }]);
    const job = aTrainingJob({ id: 'j1', status: 'COMPLETED', outputModelId: 'm2' });
    const done = run([{ type: 'training/finished', data: { participantId: 'p1', stateVersion: 9, job, refundedAmount: 0, walletBalance: 70 } }], base);

    const late = run([{ type: 'training/progress', data: progressData({ completedEpisodes: job.completedEpisodes }) }], done);
    expect(late.liveTraining).toMatchObject({ jobId: 'j1', status: 'COMPLETED' });
    expect(late.liveTraining?.curve).toHaveLength(1);

    const reloaded = run([loaded(aPlayerSnapshot({ lastTraining: job }))]);
    expect(reloaded.liveTraining).toBeNull();
    const afterLate = run([{ type: 'training/progress', data: progressData({ completedEpisodes: 100 }) }], reloaded);
    expect(afterLate.liveTraining).toBeNull();
  });

  // Red when `session.paused` maps to null, so a pause never reaches the screen.
  it('T11 eventToAction maps the eight player events (the session four, training two, attempt two); model.updated, participant.status and leaderboard.updated give null', () => {
    const session = aSession(8);
    expect(eventToAction(anEvent('session.updated', 8, { session }))).toEqual({ type: 'session/changed', session });
    expect(eventToAction(anEvent('session.paused', 8, { session }))).toEqual({ type: 'session/changed', session });
    expect(eventToAction(anEvent('session.resumed', 8, { session }))).toEqual({ type: 'session/changed', session });
    expect(eventToAction(anEvent('session.finished', 8, { session }))?.type).toBe('session/changed');
    const progress = progressData();
    const progressAction = eventToAction(anEvent('training.progress', 8, progress));
    expect(progressAction).toMatchObject({ type: 'training/progress', data: { jobId: 'j1', completedEpisodes: 20 } });
    expect(eventToAction(anEvent('training.finished', 8, { job: aTrainingJob() }))?.type).toBe('training/finished');
    expect(eventToAction(anEvent('attempt.step', 8))?.type).toBe('attempt/step');
    expect(eventToAction(anEvent('attempt.finished', 8, finishedData()))?.type).toBe('attempt/finished');

    // the action reaches the reducer: only the session of a loaded snapshot changes; reset empties the state
    const paused = { ...session, paused: true };
    const action = eventToAction(anEvent('session.paused', 8, { session: paused }));
    const state = run([loaded(aPlayerSnapshot())]);
    if (action === null) throw new Error('session.paused has no action');
    expect(playerReducer(state, action).snapshot?.session).toEqual(paused);
    expect(playerReducer(INITIAL_PLAYER_STATE, action).snapshot).toBeNull();
    expect(run([{ type: 'reset' }], state)).toEqual(INITIAL_PLAYER_STATE);

    expect(eventToAction(anEvent('model.updated', 8))).toBeNull();
    expect(eventToAction(anEvent('participant.status', 8))).toBeNull();
    expect(eventToAction(anEvent('leaderboard.updated', 8))).toBeNull();
  });

  // Red when `session/changed` replaces more than the session (balance and model would be lost).
  it('T78 session/changed replaces only the session of a loaded snapshot and does nothing without one; reset empties the state', () => {
    const state = run([loaded(aPlayerSnapshot())]);
    const session = { ...aSession(9), paused: true };

    const after = run([{ type: 'session/changed', session }], state);

    expect(after.snapshot?.session).toEqual(session);
    expect(after.snapshot?.walletBalance).toBe(100);
    expect(run([{ type: 'session/changed', session }])).toBe(INITIAL_PLAYER_STATE);
    expect(run([{ type: 'reset' }], state)).toEqual(INITIAL_PLAYER_STATE);
  });

  // Red when the `snapshot === null` guard of `onFinished` is dropped (it would throw on the first event).
  it('T79 attempt/step, attempt/finished and training/finished before any snapshot change nothing harmful; a finished training is still kept live', () => {
    expect(run([step(1)])).toBe(INITIAL_PLAYER_STATE);
    expect(run([{ type: 'attempt/finished', data: finishedData() }])).toBe(INITIAL_PLAYER_STATE);
    const job = aTrainingJob({ status: 'COMPLETED' });

    const after = run([{ type: 'training/finished', data: { participantId: 'p1', stateVersion: 9, job, refundedAmount: 0, walletBalance: 70 } }]);

    expect(after.snapshot).toBeNull();
    expect(after.liveTraining).toMatchObject({ jobId: job.id, status: 'COMPLETED' });
  });

  // Red when any finished event sets the result of the live attempt, whatever its id.
  it('T80 a finished event of another attempt puts no result on the live attempt; a stage missing from stages keeps attemptsUsed; a stage without a level uses 500 ms; another job starts an empty curve; a gap step without a live attempt opens an empty one; a reload keeps a finished live training and drops a running one', () => {
    const live = run([loaded(running(1, { attemptsUsed: 2 })), step(1)]);
    const other = run([{ type: 'attempt/finished', data: finishedData({ attempt: anAttempt({ id: 'other' }), stages: [aStageProgress(2)] }) }], live);
    expect(other.liveAttempt?.result ?? null).toBeNull();
    expect(other.snapshot?.attemptsUsed).toBe(2);

    expect(run([step(1, 'a9', 3)], run([loaded(aPlayerSnapshot())])).liveAttempt?.tickIntervalMs).toBe(500);
    expect(run([step(5, 'a8')], run([loaded(aPlayerSnapshot())])).liveAttempt).toMatchObject({ attemptId: 'a8', steps: [] });

    const training = run([loaded(aPlayerSnapshot({ activeTraining: aTrainingJob({ id: 'j1' }) })), { type: 'training/progress', data: progressData() }]);
    const done = run([{ type: 'training/finished', data: { participantId: 'p1', stateVersion: 9, job: aTrainingJob({ id: 'j2', status: 'FAILED' }), refundedAmount: 30, walletBalance: 130 } }], training);
    expect(done.liveTraining).toMatchObject({ jobId: 'j2', curve: [] });

    expect(run([loaded(aPlayerSnapshot())], done).liveTraining?.jobId).toBe('j2');
    expect(run([loaded(aPlayerSnapshot())], training).liveTraining).toBeNull();
  });

  // Red when `presentation.updated` is mapped to `session/changed` (the pupil's session would be rewritten).
  it('F07 eventToAction maps presentation.updated to no action', () => {
    expect(eventToAction(anEvent('presentation.updated', 8, { slideIndex: 3, version: 2 }))).toBeNull();
  });
});
