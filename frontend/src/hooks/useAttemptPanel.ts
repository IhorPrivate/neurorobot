import { useState } from 'react';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { UI_TEXTS } from '@/constants/uiTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useAttemptHistory } from '@/hooks/useAttemptHistory';
import { useGridScene } from '@/hooks/useGridScene';
import { useWorld } from '@/hooks/useWorld';
import type { AvatarDto, EnvironmentStateDto } from '@/types';
import type { RobotState } from '@/types/scene';
import { type AttemptResultView, newestSettled, resultView, scoringRuleLines } from '@/utils/attemptView';
import { isPaused } from '@/utils/playerGuards';
import { robotStateFor } from '@/utils/robotState';

/** One map of the switcher. */
export interface MapOption {
  /** 0 the scored map, n the practice map n. */
  no: number;
  label: string;
  selected: boolean;
}

/** The switcher between the maps of a level. */
export interface MapSwitcherView {
  options: readonly MapOption[];
  /** True while a scored run is going. */
  disabled: boolean;
  /** Called with the number of the chosen map. */
  onSelect: (no: number) => void;
}

/** The map of the attempt panel. */
export interface AttemptMapView {
  scene: unknown;
  state: EnvironmentStateDto | null;
  avatar: AvatarDto;
  robotState: RobotState;
  title: string;
  /** The map that is shown: 0 the scored one, n the practice map n. */
  mapNo: number;
  /** The switcher between the maps; null on a level without practice maps. */
  maps: MapSwitcherView | null;
  /** What a practice map is; null on the scored map. */
  note: string | null;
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
  /** The one idea of the level; null on a level without one. */
  hint: string | null;
  map: AttemptMapView | null;
  /** `Крок k`, while a run is going or after it; null on a practice map, as `lastAction`. */
  stepLine: string | null;
  lastAction: string | null;
  running: boolean;
  result: AttemptResultView | null;
}

/** The pupil's choice of a map; it holds until another run becomes the live one. */
interface PickedMap {
  no: number;
  /** The live attempt when the map was chosen; null when there was none. */
  attemptId: string | null;
}

/** Hints by stage number; a level without a hint has no key. */
const LEVEL_HINTS: Readonly<Record<number, string>> = SHELL_TEXTS.LEVEL_HINTS;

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
  const history = useAttemptHistory(stage);
  const level = world.level(stage);
  // A finished run of the previous stage stays in the live state; it is not this stage's run (R1-02).
  const live = liveAttempt !== null && liveAttempt.stageNo === stage ? liveAttempt : null;
  const running = live !== null && live.result === null;
  const lastStep = live?.steps.at(-1) ?? null;

  const settled = live?.result ?? newestSettled(history.attempts, stage);
  const paused = isPaused(snapshot);

  const [picked, setPicked] = useState<PickedMap>({ no: 0, attemptId: null });
  const practice = useGridScene(level?.scene)?.practiceScenes;
  const attemptId = live?.attemptId ?? null;
  const pickHolds = !running && picked.attemptId === attemptId && practice?.[picked.no - 1] !== undefined;
  const mapNo = pickHolds ? picked.no : 0;
  const maps: MapSwitcherView | null =
    practice === undefined || practice.length > 0
      ? null
      : {
          options: [UI_TEXTS.MAP.SCORED_MAP, ...practice.map((_, index) => UI_TEXTS.MAP.PRACTICE_MAP(index + 1))].map((label, no) => ({
            no,
            label,
            selected: no === mapNo,
          })),
          disabled: running,
          onSelect: (no) => {
            setPicked({ no, attemptId });
          },
        };

  return {
    rules:
      world.world === null || level === null
        ? null
        : { lines: scoringRuleLines(world.world.scoring, level), open: (snapshot?.attemptsUsed ?? 0) === 0 },
    hint: LEVEL_HINTS[stage] ?? null,
    map:
      snapshot === null
        ? null
        : {
            scene: level?.scene ?? null,
            state: mapNo === 0 ? (live?.state ?? null) : null,
            avatar: snapshot.participant.avatar,
            robotState: robotStateFor({ paused, training: false, thinking: snapshot.activeAttempt !== null && lastStep === null, step: mapNo === 0 ? lastStep : null }),
            title: T.ATTEMPT.MAP_TITLE(level?.name ?? ''),
            mapNo,
            maps,
            note: mapNo === 0 ? null : UI_TEXTS.MAP.PRACTICE_NOTE,
          },
    stepLine: live === null || mapNo !== 0 ? null : T.ATTEMPT.STEP(live.steps.length),
    lastAction: lastStep === null || mapNo !== 0 ? null : T.ATTEMPT.LAST_ACTION(world.actionTitle(lastStep.action)),
    running,
    result: running || settled === null ? null : resultView(settled),
  };
}
