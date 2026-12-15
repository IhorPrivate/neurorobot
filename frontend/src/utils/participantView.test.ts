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

    expect(view).toMatchObject({ alias: 'Anna', status: ADMIN_BOARD_TEXTS.STATUS.PLAYING, presence: T.ONLINE, online: true, stage: 'Тренер', attempts: '1 из 4', activity: T.NONE });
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
    expect(stageLabel(3, 'x')).toBe(T.FINAL_STAGE);
    expect(stageLabel(2, null)).toBe(T.STAGE(2));
    expect(stageLabel(1, 'Архитектор')).toBe('Архитектор');
    expect(activityLabel(aRow('A', { activeAttemptId: 'a', activeTrainingJobId: 'j' }))).toBe(`${T.ATTEMPT_RUNNING} · ${T.TRAINING}`);
    expect(activityLabel(aRow('A', { activeTrainingJobId: 'j' }))).toBe(T.TRAINING);
  });

  it('T16c versionRowView and attemptRowView give texts only', () => {
    const version = versionRowView(aVersion('v1', 2, { origin: 'TRAINED', hiddenLayerSizes: [] , current: true}), 'Архитектор');
    expect(version).toMatchObject({ id: 'v1', label: ADMIN_BOARD_TEXTS.INSPECTOR.REVISION(2), origin: ADMIN_BOARD_TEXTS.ORIGIN.TRAINED, stage: 'Архитектор', hidden: ADMIN_BOARD_TEXTS.INSPECTOR.HIDDEN([]), current: true });

    const done = attemptRowView(anAttempt('a1', { status: 'FAILURE', endReason: 'LOOP', best: true }), null);
    expect(done.status).toBe(`${ADMIN_BOARD_TEXTS.ATTEMPT_STATUS.FAILURE}: ${ADMIN_BOARD_TEXTS.END_REASON.LOOP}`);
    expect(done).toMatchObject({ best: true, running: false, stage: T.STAGE(1) });
    const running = attemptRowView(anAttempt('a2', { status: 'RUNNING', endReason: null, combinedScore: null }), 'L');
    expect(running).toMatchObject({ status: ADMIN_BOARD_TEXTS.ATTEMPT_STATUS.RUNNING, running: true });
  });
});
