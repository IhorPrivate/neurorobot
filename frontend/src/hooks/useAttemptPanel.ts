import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useAttemptHistory } from '@/hooks/useAttemptHistory';
import { useAttemptRun } from '@/hooks/useAttemptRun';
import { useControlLock } from '@/hooks/useControlLock';
import { usePlayerPermissions } from '@/hooks/usePlayerPermissions';
import { useWorld } from '@/hooks/useWorld';
import type { AvatarDto, EnvironmentStateDto } from '@/types';
import type { RobotState } from '@/types/scene';
import { type AttemptResultView, newestSettled, resultView, scoringRuleLines } from '@/utils/attemptView';
import { disabledReason, isPaused } from '@/utils/playerGuards';
import { robotStateFor } from '@/utils/robotState';

/** The map of the attempt panel. */
export interface AttemptMapView {
  scene: unknown;
  state: EnvironmentStateDto | null;
  avatar: AvatarDto;
  robotState: RobotState;
  title: string;
}

/** The scoring rules block. */
export interface ScoringRulesView {
  lines: string[];
  /** Open before the first attempt, folded afterwards. */
  open: boolean;
}

/** The start button. */
export interface StartButtonView {
  label: string;
  onClick: () => void;
  pending: boolean;
  disabledReason: string | null;
}

/** View model of `AttemptPanel`. */
export interface AttemptPanelView {
  rules: ScoringRulesView | null;
  map: AttemptMapView | null;
  /** `Шаг k`, while a run is going or after it. */
  stepLine: string | null;
  lastAction: string | null;
  running: boolean;
  start: StartButtonView;
  message: string | null;
  result: AttemptResultView | null;
}

/**
 * Use case of the scored attempt panel: rules, live map, start and result.
 *
 * @returns the view model of the panel
 */
export function useAttemptPanel(): AttemptPanelView {
  const { snapshot } = usePlayerContext();
  const world = useWorld();
  const lock = useControlLock();
  const permissions = usePlayerPermissions();
  const run = useAttemptRun();
  const stage = snapshot?.stage ?? 0;
  const history = useAttemptHistory(stage === 2 ? 2 : 1);
  const level = world.level(stage);
  // A finished run of the previous stage stays in the live state; it is not this stage's run (R1-02).
  const live = run.live !== null && run.live.stageNo === stage ? run.live : null;
  const running = live !== null && live.result === null;
  const lastStep = live?.steps.at(-1) ?? null;

  let reason: string | null;
  if (running) reason = T.ATTEMPT.RUNNING;
  else {
    reason = disabledReason(lock, permissions.canStartAttempt);
    if (reason === null && run.attemptsLeft === 0) reason = T.ATTEMPT.NO_ATTEMPTS_LEFT;
  }

  const settled = live?.result ?? newestSettled(history.attempts, stage);
  const paused = isPaused(snapshot);

  return {
    rules:
      world.world === null || level === null
        ? null
        : { lines: scoringRuleLines(world.world.scoring, level), open: (snapshot?.attemptsUsed ?? 0) === 0 },
    map:
      snapshot === null
        ? null
        : {
            scene: level?.scene ?? null,
            state: live?.state ?? null,
            avatar: snapshot.participant.avatar,
            robotState: robotStateFor({ paused, training: false, thinking: run.pending, step: lastStep }),
            title: T.ATTEMPT.MAP_TITLE(level?.name ?? ''),
          },
    stepLine: live === null ? null : T.ATTEMPT.STEP(live.steps.length),
    lastAction: lastStep === null ? null : T.ATTEMPT.LAST_ACTION(world.actionTitle(lastStep.action)),
    running,
    start: {
      label: T.ATTEMPT.START_LEFT(run.attemptsLeft),
      onClick: () => {
        void run.start();
      },
      pending: run.pending,
      disabledReason: reason,
    },
    message: run.message,
    result: running || settled === null ? null : resultView(settled),
  };
}
