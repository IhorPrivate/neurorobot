import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import type { AttemptDto, AvatarDto, DashboardParticipantDto, ModelVersionSummaryDto } from '@/types';
import { formatScore } from '@/utils/scoreFormat';

const T = ADMIN_BOARD_TEXTS.TABLE;

/** One row of the participant table, every cell already a text. */
export interface ParticipantRowView {
  /** React key; never rendered. */
  key: string;
  alias: string;
  robotName: string;
  avatar: AvatarDto;
  status: string;
  /** `● на зв’язку` or `○ не на зв’язку` (uk), `● online` or `○ offline` (en). */
  presence: string;
  online: boolean;
  stage: string;
  attempts: string;
  activity: string;
  score: string;
  /** Route of the inspector page of this participant. */
  inspectorPath: string;
  /** Accessible name of the model link: alias and robot name. */
  inspectorLabel: string;
}

/**
 * Text of a stage number: the final stage, lobby, the level name, or `Етап N` without a name.
 *
 * @param stageNo - 0 lobby, from 1 the level
 * @param levelName - name of the level of that stage, or null when the world is not loaded
 * @param over - the session is over (`isSessionOver`): the stage reads "final" whatever its number
 */
export function stageLabel(stageNo: number, levelName: string | null, over = false): string {
  if (over) return T.FINAL_STAGE;
  if (stageNo <= 0) return T.LOBBY;
  return levelName ?? T.STAGE(stageNo);
}

/**
 * Activity of a participant: running attempt and/or training job.
 *
 * @param row - the dashboard row
 * @returns the texts joined by a dot, or the dash
 */
export function activityLabel(row: DashboardParticipantDto): string {
  const parts: string[] = [];
  if (row.activeAttemptId !== null) parts.push(T.ATTEMPT_RUNNING);
  if (row.activeTrainingJobId !== null) parts.push(T.TRAINING);
  return parts.length === 0 ? T.NONE : parts.join(' · ');
}

/**
 * Attempts of the current stage as `used з max`.
 *
 * @param row - the dashboard row
 * @returns the text, or the dash when the stage has no progress entry (lobby)
 */
export function attemptsLabel(row: DashboardParticipantDto): string {
  const progress = row.stages.find((entry) => entry.stageNo === row.stage);
  return progress === undefined ? T.NONE : T.ATTEMPTS(progress.attemptsUsed, progress.maxAttempts);
}

/**
 * All labels of one dashboard row.
 *
 * @param row - the dashboard row
 * @param levelName - name of the level of the row's current stage, or null
 * @param inspectorPath - route of the inspector page of a participant id
 * @param over - the session is over: the stage cell reads "final", the attempts cell the dash (the row's stage is then the one after the last level run)
 */
export function participantRowView(
  row: DashboardParticipantDto,
  levelName: string | null,
  inspectorPath: (participantId: string) => string,
  over = false,
): ParticipantRowView {
  const { participant } = row;
  return {
    key: participant.participantId,
    alias: participant.alias,
    robotName: participant.robotName,
    avatar: participant.avatar,
    status: ADMIN_BOARD_TEXTS.STATUS[participant.status],
    presence: participant.online ? T.ONLINE : T.OFFLINE,
    online: participant.online,
    stage: stageLabel(row.stage, levelName, over),
    attempts: over ? T.NONE : attemptsLabel(row),
    activity: activityLabel(row),
    score: row.stageScores.length === 0 ? formatScore(null) : formatScore(row.overallScore),
    inspectorPath: inspectorPath(participant.participantId),
    inspectorLabel: `${T.MODEL_LINK}: ${participant.alias}, ${participant.robotName}`,
  };
}

/** One version of the inspector's list, texts only. */
export interface VersionRowView {
  /** Id of the version: key and compare target, never rendered. */
  id: string;
  label: string;
  origin: string;
  stage: string;
  hidden: string;
  current: boolean;
}

/**
 * Labels of one model version.
 *
 * @param version - the version summary
 * @param levelName - name of the level of the version's stage, or null
 */
export function versionRowView(version: ModelVersionSummaryDto, levelName: string | null): VersionRowView {
  return {
    id: version.id,
    label: ADMIN_BOARD_TEXTS.INSPECTOR.REVISION(version.revision),
    origin: ADMIN_BOARD_TEXTS.ORIGIN[version.origin],
    stage: stageLabel(version.stageNo, levelName),
    hidden: ADMIN_BOARD_TEXTS.INSPECTOR.HIDDEN(version.hiddenLayerSizes),
    current: version.current,
  };
}

/** One attempt of the inspector's list, texts only. */
export interface AttemptRowView {
  /** Id of the attempt: key and replay target, never rendered. */
  id: string;
  number: string;
  stage: string;
  /** Status, with the end reason when there is one. */
  status: string;
  steps: string;
  mistakes: string;
  score: string;
  model: string;
  best: boolean;
  running: boolean;
}

/**
 * Labels of one attempt.
 *
 * @param attempt - the attempt
 * @param levelName - name of the level of the attempt's stage, or null
 */
export function attemptRowView(attempt: AttemptDto, levelName: string | null): AttemptRowView {
  const status = ADMIN_BOARD_TEXTS.ATTEMPT_STATUS[attempt.status];
  return {
    id: attempt.id,
    number: String(attempt.attemptNo),
    stage: stageLabel(attempt.stageNo, levelName),
    status: attempt.endReason === null ? status : `${status}: ${ADMIN_BOARD_TEXTS.END_REASON[attempt.endReason]}`,
    steps: String(attempt.steps),
    mistakes: String(attempt.mistakes),
    score: formatScore(attempt.combinedScore),
    model: ADMIN_BOARD_TEXTS.INSPECTOR.REVISION(attempt.modelRevision),
    best: attempt.best,
    running: attempt.status === 'RUNNING',
  };
}
