import { useCallback, useState } from 'react';

import { SHELL_TEXTS, STAGE_TITLES } from '@/constants/playerTexts';
import { PLAYER_TABS, type PlayerTabId } from '@/constants/uiTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { type PlayerScreen, usePlayerScreen } from '@/hooks/usePlayerScreen';
import type { ConnectionStatus } from '@/types/network';
import { canCompleteStage } from '@/utils/playerScreen';
import { robotStateFor } from '@/utils/robotState';
import type { AvatarDto } from '@/types';
import type { RobotState } from '@/types/scene';

/** What the header of the play page shows. */
export interface PlayerHeaderView {
  alias: string;
  robotName: string;
  avatar: AvatarDto;
  robotState: RobotState;
  /** Name of the level; null in the lobby and at the end. */
  stageTitle: string | null;
  /** `n из m` of the scored runs of the stage; null outside the levels. */
  attempts: string | null;
  balance: number;
}

/** View model of the play page. */
export interface UsePlayPageResult {
  /** `loading` or `error` while there is no snapshot; `ready` otherwise. */
  load: 'loading' | 'error' | 'ready';
  retry: () => void;
  header: PlayerHeaderView | null;
  screen: PlayerScreen;
  paused: boolean;
  pauseMessage: string;
  connection: { status: ConnectionStatus; syncing: boolean; resync: () => void };
  /** The stage of the Architect / Trainer views; null elsewhere. */
  stage: 1 | 2 | null;
  tabs: typeof PLAYER_TABS;
  activeTab: PlayerTabId;
  selectTab: (id: string) => void;
  showStageComplete: boolean;
}

function isTab(id: string): id is PlayerTabId {
  return PLAYER_TABS.some((tab) => tab.id === id);
}

/**
 * The play page: which view, the header, the banners and the tabs.
 *
 * @returns what `PlayPage` draws
 */
export function usePlayPage(): UsePlayPageResult {
  const { snapshot, loading, refresh, liveAttempt, liveTraining } = usePlayerContext();
  const { screen, paused } = usePlayerScreen();
  const { status, syncing, resync } = useConnectionStatus();
  const [activeTab, setActiveTab] = useState<PlayerTabId>('map');

  const selectTab = useCallback((id: string) => {
    if (isTab(id)) setActiveTab(id);
  }, []);
  const retry = useCallback(() => {
    void refresh();
  }, [refresh]);
  const resyncNow = useCallback(() => {
    void resync();
  }, [resync]);

  const stage = snapshot?.stage === 1 || snapshot?.stage === 2 ? snapshot.stage : null;
  const inLevel = screen === 'architect' || screen === 'trainer';
  const progress = stage === null ? undefined : snapshot?.stages[stage - 1];
  const lastStep = liveAttempt?.result == null ? (liveAttempt?.steps.at(-1) ?? null) : null;
  const running = snapshot?.activeAttempt != null;

  const pauseText = snapshot?.session.pauseMessage ?? null;
  let header: PlayerHeaderView | null = null;
  if (snapshot !== null) {
    header = {
      alias: snapshot.participant.alias,
      robotName: snapshot.participant.robotName,
      avatar: snapshot.participant.avatar,
      robotState: robotStateFor({
        paused,
        training: liveTraining !== null && (liveTraining.status === 'RUNNING' || liveTraining.status === 'QUEUED'),
        thinking: running && lastStep === null,
        step: lastStep,
      }),
      stageTitle: inLevel && stage !== null ? SHELL_TEXTS.HEADER.LEVEL(STAGE_TITLES[stage]) : null,
      attempts: inLevel && progress !== undefined ? SHELL_TEXTS.HEADER.ATTEMPTS(progress.attemptsUsed, progress.maxAttempts) : null,
      balance: snapshot.walletBalance,
    };
  }

  return {
    load: snapshot !== null ? 'ready' : loading ? 'loading' : 'error',
    retry,
    header,
    screen,
    paused,
    pauseMessage: pauseText === null || pauseText === '' ? SHELL_TEXTS.PAUSE.DEFAULT_MESSAGE : pauseText,
    connection: { status, syncing, resync: resyncNow },
    stage: inLevel ? stage : null,
    tabs: PLAYER_TABS,
    activeTab,
    selectTab,
    showStageComplete: inLevel && canCompleteStage(snapshot),
  };
}
