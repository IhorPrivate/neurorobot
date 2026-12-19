import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useAttemptHistory } from '@/hooks/useAttemptHistory';
import { useWorld } from '@/hooks/useWorld';
import type { AvatarDto, EnvironmentStateDto } from '@/types';
import type { RobotState } from '@/types/scene';
import { type AttemptResultView, newestSettled, resultView, scoringRuleLines } from '@/utils/attemptView';
import { isPaused } from '@/utils/playerGuards';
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

/** View model of `AttemptPanel`. */
export interface AttemptPanelView {
  rules: ScoringRulesView | null;
  map: AttemptMapView | null;
  /** `Крок k`, while a run is going or after it. */
  stepLine: string | null;
  lastAction: string | null;
  running: boolean;
  result: AttemptResultView | null;
}

/**
 * Use case of the scored attempt panel: rules, live map and result. The start button is
 * `AttemptStartAction` in the bottom action area (R1-09).
 *
 * @returns the view model of the panel
 */
export function useAttemptPanel(): AttemptPanelView {
  const { snapshot, liveAttempt } = usePlayerContext();
  const world = useWorld();
  const stage = snapshot?.stage ?? 0;
  const history = useAttemptHistory(stage === 2 ? 2 : 1);
  const level = world.level(stage);
  // A finished run of the previous stage stays in the live state; it is not this stage's run (R1-02).
  const live = liveAttempt !== null && liveAttempt.stageNo === stage ? liveAttempt : null;
  const running = live !== null && live.result === null;
  const lastStep = live?.steps.at(-1) ?? null;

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
            robotState: robotStateFor({ paused, training: false, thinking: snapshot.activeAttempt !== null && lastStep === null, step: lastStep }),
            title: T.ATTEMPT.MAP_TITLE(level?.name ?? ''),
          },
    stepLine: live === null ? null : T.ATTEMPT.STEP(live.steps.length),
    lastAction: lastStep === null ? null : T.ATTEMPT.LAST_ACTION(world.actionTitle(lastStep.action)),
    running,
    result: running || settled === null ? null : resultView(settled),
  };
}
