import { useState } from 'react';
import { useParams } from 'react-router';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { ROUTES } from '@/constants/routes';
import { useAdminContext } from '@/context/AdminContext';
import { useInspectorDiff } from '@/hooks/useInspectorDiff';
import { useParticipantInspector } from '@/hooks/useParticipantInspector';
import { useReplayPlayer } from '@/hooks/useReplayPlayer';
import { useWorld } from '@/hooks/useWorld';
import type {
  AvatarDto,
  EnvironmentStateDto,
  ModelArchitecture,
  ModelDiffResponse,
  ModelParameters,
} from '@/types';
import {
  type AttemptRowView,
  attemptRowView,
  stageLabel,
  type VersionRowView,
  versionRowView,
} from '@/utils/participantView';
import { stateAt } from '@/utils/replay';
import { isSessionOver } from '@/utils/sessionLevels';

const T = ADMIN_BOARD_TEXTS.INSPECTOR;

/** A version of the list with its compare handler. */
export interface InspectorVersionItem extends VersionRowView {
  comparing: boolean;
  onCompare: () => void;
}

/** An attempt of the list with its replay handler. */
export interface InspectorAttemptItem extends AttemptRowView {
  onReplay: () => void;
}

/** Everything `InspectorReplay` draws for one map. */
export interface InspectorMapView {
  title: string;
  mapTitle: string;
  scene: unknown;
  state: EnvironmentStateDto | null;
  avatar: AvatarDto;
  /** Extra line under the heading, such as the number of live steps. */
  note: string | null;
}

/** Replay controls bound to the player. */
export interface InspectorControlsView {
  index: number;
  total: number;
  playing: boolean;
  onPlay: () => void;
  onPause: () => void;
  onSeek: (index: number) => void;
}

/** View model of `InspectorPage`. */
export type UseInspectorPageResult =
  | { kind: 'loading'; text: string }
  | { kind: 'noSession'; text: string; homePath: string; homeLabel: string }
  | { kind: 'notFound'; text: string; backPath: string; backLabel: string }
  | { kind: 'error'; text: string; backPath: string; backLabel: string }
  | {
      kind: 'ready';
      title: string;
      readOnlyText: string;
      backPath: string;
      backLabel: string;
      alias: string;
      robotName: string;
      avatar: AvatarDto;
      status: string;
      stage: string;
      model: {
        title: string;
        graphTitle: string;
        architecture: ModelArchitecture;
        parameters: ModelParameters;
        diff: ModelDiffResponse | null;
        /** The note under a diff whose weights are highlighted; null without a diff or for a diff across architectures. */
        diffNote: string | null;
        versionsTitle: string;
        currentLabel: string;
        compareLabel: string;
        comparedLabel: string;
        resetLabel: string;
        resetVisible: boolean;
        onResetCompare: () => void;
        versions: InspectorVersionItem[];
      };
      attempts: {
        title: string;
        emptyText: string;
        replayLabel: string;
        bestLabel: string;
        columns: { number: string; stage: string; status: string; steps: string; mistakes: string; score: string; model: string; replay: string };
        items: InspectorAttemptItem[];
      };
      replay: (InspectorMapView & { controls: InspectorControlsView }) | null;
      live: InspectorMapView | null;
    };

const NO_STEPS: never[] = [];

/**
 * Use case of the inspector page: one participant's model, versions, attempts, replay and live attempt.
 *
 * @returns the state of the page and its parts, with handlers bound
 */
export function useInspectorPage(): UseInspectorPageResult {
  const { participantId = '' } = useParams();
  const { dashboard, loading: dashboardLoading } = useAdminContext();
  const { level } = useWorld();
  const sessionId = dashboard?.session.id ?? '';
  const row = dashboard?.participants.find((entry) => entry.participant.participantId === participantId);
  const inspector = useParticipantInspector(sessionId, participantId);
  const [compare, setCompare] = useState<{ participantId: string; from: string } | null>(null);
  const from = compare?.participantId === participantId ? compare.from : null;
  const { diff } = useInspectorDiff(sessionId, participantId, from);
  const { replay } = inspector;
  const player = useReplayPlayer(replay?.steps ?? NO_STEPS, replay?.tickIntervalMs ?? 1);

  if (dashboard === null) {
    return dashboardLoading
      ? { kind: 'loading', text: T.LOADING }
      : { kind: 'noSession', text: T.NO_SESSION, homePath: ROUTES.ADMIN, homeLabel: ADMIN_BOARD_TEXTS.LEADERBOARD.HOME };
  }
  const back = { backPath: ROUTES.ADMIN, backLabel: T.BACK };
  if (row === undefined || inspector.error?.status === 404) return { kind: 'notFound', text: T.NOT_FOUND, ...back };
  if (inspector.error !== null && inspector.model === null) return { kind: 'error', text: T.ERROR, ...back };
  const { model } = inspector;
  if (model === null) return { kind: 'loading', text: T.LOADING };

  const { participant } = row;
  const levelName = (stageNo: number): string | null => level(stageNo)?.name ?? null;
  const liveScene = level(row.stage)?.scene ?? null;
  const live =
    liveScene !== null && (row.activeAttemptId !== null || inspector.liveSteps.length > 0)
      ? {
          title: T.LIVE,
          mapTitle: T.LIVE_MAP,
          scene: liveScene,
          state: inspector.liveSteps.at(-1)?.state ?? null,
          avatar: participant.avatar,
          note: T.LIVE_STEPS(inspector.liveSteps.length),
        }
      : null;

  return {
    kind: 'ready',
    title: T.TITLE,
    readOnlyText: T.READ_ONLY,
    ...back,
    alias: participant.alias,
    robotName: participant.robotName,
    avatar: participant.avatar,
    status: ADMIN_BOARD_TEXTS.STATUS[participant.status],
    stage: stageLabel(row.stage, levelName(row.stage), isSessionOver(dashboard.session.status)),
    model: {
      title: T.TITLE,
      graphTitle: T.GRAPH_TITLE,
      architecture: model.architecture,
      parameters: model.parameters,
      diff,
      diffNote: diff?.comparable ? T.DIFF_NOTE : null,
      versionsTitle: T.VERSIONS,
      currentLabel: T.CURRENT,
      compareLabel: T.COMPARE,
      comparedLabel: T.COMPARED,
      resetLabel: T.COMPARE_RESET,
      resetVisible: from !== null,
      onResetCompare: () => {
        setCompare(null);
      },
      versions: inspector.versions.map((version) => ({
        ...versionRowView(version, levelName(version.stageNo)),
        comparing: version.id === from,
        onCompare: () => {
          setCompare({ participantId, from: version.id });
        },
      })),
    },
    attempts: {
      title: T.ATTEMPTS,
      emptyText: T.NO_ATTEMPTS,
      replayLabel: T.REPLAY,
      bestLabel: T.BEST,
      columns: {
        number: T.ATTEMPT_NO,
        stage: T.COLUMN_STAGE,
        status: T.COLUMN_STATUS,
        steps: T.COLUMN_STEPS,
        mistakes: T.COLUMN_MISTAKES,
        score: T.COLUMN_SCORE,
        model: T.COLUMN_MODEL,
        replay: T.COLUMN_REPLAY,
      },
      items: inspector.attempts.map((attempt) => ({
        ...attemptRowView(attempt, levelName(attempt.stageNo)),
        onReplay: () => {
          player.pause();
          player.seek(0);
          inspector.openReplay(attempt.id);
        },
      })),
    },
    replay:
      replay === null
        ? null
        : {
            title: T.REPLAY_TITLE,
            mapTitle: T.REPLAY_MAP,
            scene: replay.scene,
            state: stateAt(replay.initialState, replay.steps, player.index),
            avatar: participant.avatar,
            note: null,
            controls: {
              index: player.index,
              total: replay.steps.length,
              playing: player.playing,
              onPlay: player.play,
              onPause: player.pause,
              onSeek: player.seek,
            },
          },
    live,
  };
}
