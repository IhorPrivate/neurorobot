import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import type {
  AttemptDto,
  AttemptStepDto,
  ScoringPolicyDto,
  StageProgressDto,
  WorldLevelViewDto,
} from '@/types';
import { formatPlain } from '@/utils/numberFormat';
import { formatScore } from '@/utils/scoreFormat';

/** How an attempt ended, as the pupil sees it. */
export type AttemptOutcome = 'success' | 'failure' | 'running' | 'aborted';

/** One kind of mistake with its count. */
export interface MistakeRow {
  key: 'collisions' | 'dangerousDecisions' | 'otherMistakes';
  label: string;
  count: number;
}

/** Everything the result card shows, computed. */
export interface AttemptResultView {
  id: string;
  outcome: AttemptOutcome;
  title: string;
  headline: string;
  /** Explanation of how the run ended, without blame; null when the headline says it all. */
  reason: string | null;
  /** Quality and speed are shown only for a successful run. */
  showParts: boolean;
  quality: number | null;
  speed: number | null;
  combined: number | null;
  mistakes: MistakeRow[];
  coins: number;
  bonuses: number;
  isBest: boolean;
}

/** One step of the replay with the numbers of its decision. */
export interface StepView {
  title: string;
  action: string;
  events: string[];
  mistakes: string | null;
  scores: Array<{ key: string; title: string; value: string; chosen: boolean }>;
}

/** One row of the attempt list. */
export interface AttemptRowView {
  id: string;
  title: string;
  stageTitle: string | null;
  score: string;
  statusText: string;
  best: boolean;
  /** Where the replay is; null while the run is still going. */
  replayPath: string | null;
}

/**
 * How an attempt ended.
 *
 * @param attempt - the attempt
 * @returns success, failure, running or aborted
 */
export function attemptOutcome(attempt: Pick<AttemptDto, 'status'>): AttemptOutcome {
  switch (attempt.status) {
    case 'SUCCESS':
      return 'success';
    case 'FAILURE':
      return 'failure';
    case 'RUNNING':
      return 'running';
    case 'ABORTED':
      return 'aborted';
  }
}

/**
 * The result card of an attempt.
 *
 * @param attempt - a settled or running attempt
 * @returns texts and numbers ready to render
 */
export function resultView(attempt: AttemptDto): AttemptResultView {
  const outcome = attemptOutcome(attempt);
  return {
    id: attempt.id,
    outcome,
    title: T.ATTEMPT.NUMBER(attempt.attemptNo),
    headline: T.RESULT.HEADLINE[outcome],
    reason: outcome === 'success' || attempt.endReason === null ? null : T.END_REASONS[attempt.endReason],
    showParts: outcome === 'success',
    quality: outcome === 'success' ? attempt.qualityScore : null,
    speed: outcome === 'success' ? attempt.speedScore : null,
    combined: attempt.combinedScore,
    mistakes: [
      { key: 'collisions', label: T.RESULT.COLLISIONS, count: attempt.collisions },
      { key: 'dangerousDecisions', label: T.RESULT.DANGEROUS, count: attempt.dangerousDecisions },
      { key: 'otherMistakes', label: T.RESULT.OTHER, count: attempt.otherMistakes },
    ],
    coins: attempt.coinsEarned,
    bonuses: attempt.bonusesCollected,
    isBest: attempt.best,
  };
}

/**
 * The newest attempt of a stage that is no longer running.
 *
 * @param attempts - own attempts
 * @param stageNo - the stage
 * @returns the settled attempt with the highest attempt number, or null
 */
export function newestSettled(attempts: readonly AttemptDto[], stageNo: number): AttemptDto | null {
  let newest: AttemptDto | null = null;
  for (const attempt of attempts) {
    if (attempt.stageNo !== stageNo || attempt.status === 'RUNNING') continue;
    if (newest === null || attempt.attemptNo > newest.attemptNo) newest = attempt;
  }
  return newest;
}

/**
 * Scored attempts the pupil still has at a stage.
 *
 * @param stage - progress of the stage, if known
 * @returns `max(0, maxAttempts - attemptsUsed)`; 0 without a stage
 */
export function attemptsLeft(stage: StageProgressDto | undefined): number {
  return stage === undefined ? 0 : Math.max(0, stage.maxAttempts - stage.attemptsUsed);
}

/**
 * Title of a world event key.
 *
 * @param key - event key of the world
 * @returns the Russian title, or the key when unknown
 */
export function eventTitle(key: string): string {
  return T.EVENTS[key] ?? key;
}

/** Penalties are whole numbers in the shipped world; keep a decimal only when there is one. */
function formatPoints(value: number): string {
  return formatPlain(value, Number.isInteger(value) ? 0 : 1);
}

/**
 * The scoring rules in words, from the numbers of the world.
 *
 * @param scoring - `WorldViewDto.scoring`
 * @param level - the level, for the minimum steps and the attempt limit
 * @returns one sentence per rule
 */
export function scoringRuleLines(scoring: ScoringPolicyDto, level: WorldLevelViewDto): string[] {
  return [
    T.RULES.SUCCESS,
    T.RULES.QUALITY(
      formatPoints(scoring.collisionPenalty),
      formatPoints(scoring.dangerPenalty),
      formatPoints(scoring.otherPenalty),
    ),
    T.RULES.SPEED(level.theoreticalMinTicks),
    T.RULES.COMBINED(formatPoints(scoring.qualityWeight * 100), formatPoints(scoring.speedWeight * 100)),
    T.RULES.FAILURE,
    T.RULES.BEST(level.maxAttempts),
  ];
}

/**
 * One recorded step with its action, events and Q per action.
 *
 * @param step - the step
 * @param actionKeys - action keys of the model, in the order of `step.qValues`
 * @param actionTitle - title of an action key
 * @returns the step ready to render
 */
export function buildStepView(
  step: AttemptStepDto,
  actionKeys: readonly string[],
  actionTitle: (key: string) => string,
): StepView {
  return {
    title: T.ATTEMPT.STEP(step.stepNo),
    action: actionTitle(step.action),
    events: step.events.map(eventTitle),
    mistakes: step.mistakesDelta > 0 ? T.REPLAY.MISTAKES(step.mistakesDelta) : null,
    scores: step.qValues.map((value, i) => {
      const key = actionKeys[i] ?? String(i);
      return { key, title: actionTitle(key), value: formatPlain(value, 2), chosen: key === step.action };
    }),
  };
}

/** Status text of a row. */
function statusText(outcome: AttemptOutcome): string {
  switch (outcome) {
    case 'success':
      return T.HISTORY.STATUS_SUCCESS;
    case 'failure':
      return T.HISTORY.STATUS_FAILURE;
    case 'running':
      return T.HISTORY.STATUS_RUNNING;
    case 'aborted':
      return T.HISTORY.STATUS_ABORTED;
  }
}

/**
 * Rows of the attempt list.
 *
 * @param attempts - own attempts, by stage and attempt number
 * @param stageTitles - titles of the stages
 * @param showStage - name the stage in each row (every stage listed)
 * @param replayPath - path of the replay page of an attempt id
 * @returns one row per attempt
 */
export function attemptRowViews(
  attempts: readonly AttemptDto[],
  stageTitles: Readonly<Record<number, string>>,
  showStage: boolean,
  replayPath: (attemptId: string) => string,
): AttemptRowView[] {
  return attempts.map((attempt) => {
    const outcome = attemptOutcome(attempt);
    return {
      id: attempt.id,
      title: T.ATTEMPT.NUMBER(attempt.attemptNo),
      stageTitle: showStage ? (stageTitles[attempt.stageNo] ?? null) : null,
      score: outcome === 'success' || outcome === 'failure' ? formatScore(attempt.combinedScore) : formatScore(null),
      statusText: statusText(outcome),
      best: attempt.best,
      replayPath: outcome === 'running' ? null : replayPath(attempt.id),
    };
  });
}
