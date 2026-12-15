import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { AppShell } from '@/components/layout/AppShell';
import { TabBar } from '@/components/layout/TabBar';
import { ConnectionBanner } from '@/components/connection/ConnectionBanner';
import { AttemptHistoryList } from '@/components/player/attempts/AttemptHistoryList';
import { AttemptPanel } from '@/components/player/attempts/AttemptPanel';
import { AttemptStartAction } from '@/components/player/attempts/AttemptStartAction';
import { ArchitectPanel } from '@/components/player/architect/ArchitectPanel';
import { FinalView } from '@/components/player/final/FinalView';
import { LobbyView } from '@/components/player/lobby/LobbyView';
import { PausedOverlay } from '@/components/player/shell/PausedOverlay';
import { PlayerHeader } from '@/components/player/shell/PlayerHeader';
import { PlayerLoadState } from '@/components/player/shell/PlayerLoadState';
import { StageCompleteControl } from '@/components/player/shell/StageCompleteControl';
import { TrainerPanel } from '@/components/player/trainer/TrainerPanel';
import { TrainingPanel } from '@/components/player/trainer/TrainingPanel';
import { WaitingView } from '@/components/player/waiting/WaitingView';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import { usePlayPage, type UsePlayPageResult } from '@/hooks/usePlayPage';

import styles from './PlayPage.module.scss';

/** The content of the active tab of a level. */
function LevelTab({ vm }: { vm: UsePlayPageResult }): ReactElement | null {
  const { stage } = vm;
  if (stage === null) return null;
  switch (vm.activeTab) {
    case 'map':
      return <AttemptPanel />;
    case 'brain':
      return (
        <div className={styles.stack}>
          {stage === 1 ? <ArchitectPanel /> : <TrainerPanel />}
          <TrainingPanel />
        </div>
      );
    case 'history':
      return (
        <div className={styles.stack}>
          <AttemptHistoryList stage={stage} />
          <Link className={styles.link} to={ROUTES.PLAYER_HISTORY}>
            {SHELL_TEXTS.HISTORY.LINK}
          </Link>
        </div>
      );
  }
}

/** `/player/play`: the one shell of lobby, Architect, Trainer, waiting and final views. */
export function PlayPage(): ReactElement {
  const vm = usePlayPage();
  if (vm.load !== 'ready' || vm.header === null) {
    return (
      <AppShell>
        <PlayerLoadState kind={vm.load === 'ready' ? 'loading' : vm.load} onRetry={vm.retry} />
      </AppShell>
    );
  }
  const inLevel = vm.stage !== null;
  return (
    <AppShell
      header={<PlayerHeader {...vm.header} />}
      banner={
        <>
          <ConnectionBanner status={vm.connection.status} syncing={vm.connection.syncing} onRetry={vm.connection.resync} />
          <PausedOverlay paused={vm.paused} message={vm.pauseMessage} />
        </>
      }
      {...(inLevel ? { tabs: <TabBar tabs={vm.tabs} activeId={vm.activeTab} onSelect={vm.selectTab} label={SHELL_TEXTS.TABS.LABEL} /> } : {})}
      {...(inLevel && vm.activeTab === 'map' ? { action: <AttemptStartAction /> } : {})}
    >
      {vm.screen === 'lobby' ? <LobbyView /> : null}
      {inLevel ? <LevelTab vm={vm} /> : null}
      {vm.showStageComplete ? <StageCompleteControl /> : null}
      {vm.screen === 'waiting' ? <WaitingView /> : null}
      {vm.screen === 'final' ? <FinalView /> : null}
    </AppShell>
  );
}
