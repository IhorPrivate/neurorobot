import { describe, expect, it } from 'vitest';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { adminInspectorPath } from '@/constants/routes';
import { aRow, aStageProgress, anAttempt, aVersion } from '@/test/adminBuilders';

import { activityLabel, attemptRowView, attemptsLabel, participantRowView, stageLabel, versionRowView } from './participantView';

const T = ADMIN_BOARD_TEXTS.TABLE;

describe('participantView', () => {
  // Red when attempts are read from `stages[0]` for every stage.
  it('T16 participantRowView: status label, presence with sign, attempts of the current stage, dash in lobby and final', () => {
    const row = aRow('Anna', { stage: 2, stages: [aStageProgress(1, { attemptsUsed: 3 }), aStageProgress(2, { attemptsUsed: 1, maxAttempts: 4 })] });
    const view = participantRowView(row, 'Тренер', adminInspectorPath);

    expect(view).toMatchObject({ alias: 'Anna', status: ADMIN_BOARD_TEXTS.STATUS.PLAYING, presence: T.ONLINE, online: true, stage: 'Тренер', attempts: '1 з 4', activity: T.NONE });
    expect(view.inspectorPath).toBe('/admin/participants/p-Anna');
    expect(view.inspectorLabel).toContain('Anna');
    expect(participantRowView({ ...row, participant: { ...row.participant, online: false } }, null, adminInspectorPath).presence).toBe(T.OFFLINE);

    expect(attemptsLabel(aRow('B', { stage: 0, stages: [] }))).toBe(T.NONE);
    expect(attemptsLabel(aRow('B', { stage: 3, stages: [aStageProgress(1), aStageProgress(2)] }))).toBe(T.NONE);
  });

  it('T16b score is a dash until a stage score exists; stage and activity labels', () => {
    const scored = aRow('A', { stageScores: [{ stageNo: 1, attemptId: 'a', attemptNo: 1, quality: 1, speed: 1, combined: 70, simulatedTicks: 1 }], overallScore: 35 });
    expect(participantRowView(scored, null, adminInspectorPath).score).not.toBe(participantRowView(aRow('A'), null, adminInspectorPath).score);
    expect(stageLabel(0, 'x')).toBe(T.LOBBY);
    expect(stageLabel(3, 'x', true)).toBe(T.FINAL_STAGE);
    expect(stageLabel(3, 'x')).toBe('x');
    expect(stageLabel(2, null)).toBe(T.STAGE(2));
    expect(stageLabel(1, 'Архітектор')).toBe('Архітектор');
    expect(activityLabel(aRow('A', { activeAttemptId: 'a', activeTrainingJobId: 'j' }))).toBe(`${T.ATTEMPT_RUNNING} · ${T.TRAINING}`);
    expect(activityLabel(aRow('A', { activeTrainingJobId: 'j' }))).toBe(T.TRAINING);
  });

  // Red when a stage number from 3 reads as final again.
  it('U02 stageLabel: over gives the final label at 2, 3 and 6; otherwise the name, the numbered stage or the lobby', () => {
    for (const stage of [2, 3, 6]) expect(stageLabel(stage, 'x', true)).toBe(T.FINAL_STAGE);
    expect(stageLabel(3, 'x')).toBe('x');
    expect(stageLabel(4, null)).toBe(T.STAGE(4));
    expect(stageLabel(0, 'x')).toBe(T.LOBBY);
  });

  // Red when a version or an attempt of a high stage is labelled final.
  it('U03 versionRowView and attemptRowView at stage 5 give the level name, and the numbered stage without one', () => {
    const version = aVersion('v5', 5, { stageNo: 5 });
    const attempt = anAttempt('a5', { stageNo: 5 });
    expect(versionRowView(version, 'Traveller').stage).toBe('Traveller');
    expect(versionRowView(version, null).stage).toBe(T.STAGE(5));
    expect(attemptRowView(attempt, 'Traveller').stage).toBe('Traveller');
    expect(attemptRowView(attempt, null).stage).toBe(T.STAGE(5));
  });

  // Red when a finished session still reads the attempts of the stage the row stands on (`over ?` dropped).
  it('U07 participantRowView over: a never opened stage after the finish gives the dash for attempts', () => {
    const stages = [1, 2, 3, 4, 5].map((n) => aStageProgress(n, n < 3 ? {} : { status: 'LOCKED' }));
    const row = aRow('Anna', { stage: 3, stages });

    expect(participantRowView(row, 'Navigator', adminInspectorPath, true).attempts).toBe(T.NONE);
  });

  it('T16c versionRowView and attemptRowView give texts only', () => {
    const version = versionRowView(aVersion('v1', 2, { origin: 'TRAINED', hiddenLayerSizes: [] , current: true}), 'Архітектор');
    expect(version).toMatchObject({ id: 'v1', label: ADMIN_BOARD_TEXTS.INSPECTOR.REVISION(2), origin: ADMIN_BOARD_TEXTS.ORIGIN.TRAINED, stage: 'Архітектор', hidden: ADMIN_BOARD_TEXTS.INSPECTOR.HIDDEN([]), current: true });

    const done = attemptRowView(anAttempt('a1', { status: 'FAILURE', endReason: 'LOOP', best: true }), null);
    expect(done.status).toBe(`${ADMIN_BOARD_TEXTS.ATTEMPT_STATUS.FAILURE}: ${ADMIN_BOARD_TEXTS.END_REASON.LOOP}`);
    expect(done).toMatchObject({ best: true, running: false, stage: T.STAGE(1) });
    const running = attemptRowView(anAttempt('a2', { status: 'RUNNING', endReason: null, combinedScore: null }), 'L');
    expect(running).toMatchObject({ status: ADMIN_BOARD_TEXTS.ATTEMPT_STATUS.RUNNING, running: true });
  });
});
