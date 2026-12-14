import { useCallback, useMemo, useState } from 'react';
import { useParams } from 'react-router';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { MODEL_ORIGIN_TEXTS } from '@/constants/playerTexts';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useAttemptReplay } from '@/hooks/useAttemptReplay';
import { useDecisionTrace } from '@/hooks/useDecisionTrace';
import { useReplayPlayer } from '@/hooks/useReplayPlayer';
import { useWorld } from '@/hooks/useWorld';
import type { TraceQuery } from '@/services/modelService';
import type {
  ActionScoreDto,
  AttemptStepDto,
  AvatarDto,
  DecisionTraceResponse,
  EnvironmentStateDto,
  ModelArchitecture,
  ModelParameters,
} from '@/types';
import type { RobotState } from '@/types/scene';
import { type AttemptResultView, buildStepView, resultView, type StepView } from '@/utils/attemptView';
import { stateAt } from '@/utils/replay';
import { robotStateFor } from '@/utils/robotState';
import { formatPlain } from '@/utils/numberFormat';

/** The "show the math" block. */
export interface ReplayMathView {
  open: boolean;
  toggleLabel: string;
  onToggle: () => void;
  /** Text instead of the drawing: no step chosen, loading or failure; null when the drawing is shown. */
  notice: string | null;
  graph: { architecture: ModelArchitecture; parameters: ModelParameters; trace: DecisionTraceResponse; title: string } | null;
  scores: Array<{ key: string; title: string; value: string; chosen: boolean }>;
}

/** The ready replay. */
export interface ReplayViewerView {
  heading: string;
  modelLine: string;
  result: AttemptResultView;
  map: { scene: unknown; state: EnvironmentStateDto; avatar: AvatarDto; robotState: RobotState; title: string };
  controls: {
    index: number;
    total: number;
    playing: boolean;
    onPlay: () => void;
    onPause: () => void;
    onSeek: (index: number) => void;
  };
  /** Null at index 0, the initial state. */
  step: StepView | null;
  math: ReplayMathView;
}

/** What the replay page shows. */
export type ReplayPageView =
  | { kind: 'loading'; text: string }
  | { kind: 'notFound'; text: string }
  | { kind: 'error'; text: string }
  | { kind: 'ready'; viewer: ReplayViewerView };

const NO_STEPS: AttemptStepDto[] = [];
const NO_SCORES: ActionScoreDto[] = [];

/**
 * Use case of `/player/history/:attemptId`: load, play, step details and the math of a step.
 *
 * @returns the page view
 */
export function useReplayPage(): ReplayPageView {
  const { attemptId = '' } = useParams();
  const { snapshot } = usePlayerContext();
  const world = useWorld();
  const { replay, loading, error } = useAttemptReplay(attemptId);
  const player = useReplayPlayer(replay?.steps ?? NO_STEPS, replay?.tickIntervalMs ?? 1000);
  const [mathOpen, setMathOpen] = useState(false);
  const onToggle = useCallback(() => {
    setMathOpen((open) => !open);
  }, []);

  const { index } = player;
  const replayId = replay?.attempt.id ?? null;
  const query = useMemo<TraceQuery | null>(
    () => (mathOpen && replayId !== null && index >= 1 ? { attemptId: replayId, stepNo: index } : null),
    [mathOpen, replayId, index],
  );
  const traced = useDecisionTrace(query);

  if (attemptId === '' || error?.status === 404) return { kind: 'notFound', text: T.REPLAY.NOT_FOUND };
  if (loading || (replay === null && error === null && snapshot === null)) return { kind: 'loading', text: T.REPLAY.LOADING };
  if (replay === null || snapshot === null) return { kind: 'error', text: T.REPLAY.ERROR };

  const { steps } = replay;
  const step = index >= 1 ? (steps[index - 1] ?? null) : null;
  const { actionKeys } = replay.model.architecture;
  const chosen = traced.trace?.chosenAction;

  let notice: string | null = null;
  if (mathOpen) {
    if (step === null) notice = T.REPLAY.MATH_NO_STEP;
    else if (traced.error !== null) notice = T.REPLAY.MATH_ERROR;
    else if (traced.loading || traced.trace === null) notice = T.REPLAY.MATH_LOADING;
  }
  const trace = notice === null && mathOpen ? traced.trace : null;

  return {
    kind: 'ready',
    viewer: {
      heading: T.ATTEMPT.NUMBER(replay.attempt.attemptNo),
      modelLine: T.REPLAY.MODEL(replay.model.revision, MODEL_ORIGIN_TEXTS[replay.model.origin]),
      result: resultView(replay.attempt),
      map: {
        scene: replay.scene,
        state: stateAt(replay.initialState, steps, index),
        avatar: snapshot.participant.avatar,
        robotState: robotStateFor({ paused: false, training: false, thinking: false, step }),
        title: T.REPLAY.MAP_TITLE(replay.attempt.attemptNo),
      },
      controls: { index, total: steps.length, playing: player.playing, onPlay: player.play, onPause: player.pause, onSeek: player.seek },
      step: step === null ? null : buildStepView(step, actionKeys, world.actionTitle),
      math: {
        open: mathOpen,
        toggleLabel: mathOpen ? NETWORK_TEXTS.HIDE_MATH : NETWORK_TEXTS.SHOW_MATH,
        onToggle,
        notice,
        graph:
          trace === null
            ? null
            : {
                architecture: replay.model.architecture,
                parameters: replay.model.parameters,
                trace,
                title: T.REPLAY.MATH_GRAPH_TITLE(index),
              },
        scores: (trace?.actionScores ?? NO_SCORES).map((score) => ({
          key: score.actionKey,
          title: world.actionTitle(score.actionKey),
          value: formatPlain(score.value, 2),
          chosen: score.actionKey === chosen,
        })),
      },
    },
  };
}
