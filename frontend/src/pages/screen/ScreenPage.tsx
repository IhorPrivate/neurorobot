import type { ReactElement } from 'react';

import { ConnectionBanner } from '@/components/connection/ConnectionBanner';
import { AppShell } from '@/components/layout/AppShell';
import { ScreenBoard } from '@/components/screen/ScreenBoard';
import { ScreenFinal } from '@/components/screen/ScreenFinal';
import { ScreenHeader } from '@/components/screen/ScreenHeader';
import { ScreenLobby } from '@/components/screen/ScreenLobby';
import { ScreenNotice } from '@/components/screen/ScreenNotice';
import { ScreenPauseBanner } from '@/components/screen/ScreenPauseBanner';
import { useScreenView } from '@/hooks/useScreenView';

import styles from './ScreenPage.module.scss';

/** `/screen/:sessionId` (`#token=`): projector lobby, live board, pause and final table. Read-only, no buttons. */
export function ScreenPage(): ReactElement {
  const vm = useScreenView();
  const lobby = vm.phase === 'lobby';
  return (
    <div className={styles.page}>
      <AppShell
        variant="projector"
        header={<ScreenHeader worldTitle={vm.worldTitle} stageLabel={vm.stageLabel} joinCode={lobby ? null : vm.joinCode} />}
        banner={
          <>
            <ConnectionBanner status={vm.connection.status} syncing={vm.connection.syncing} />
            {vm.paused ? <ScreenPauseBanner message={vm.pauseMessage} /> : null}
          </>
        }
      >
        {vm.notice === null ? null : <ScreenNotice text={vm.notice} />}
        {vm.phase === 'lobby' && vm.joinUrl !== null && vm.joinCode !== null ? (
          <ScreenLobby joinUrl={vm.joinUrl} joinCode={vm.joinCode} headCount={vm.headCount} />
        ) : null}
        {vm.phase === 'live' ? <ScreenBoard board={vm.board} pageLabel={vm.pageLabel} /> : null}
        {vm.phase === 'cancelled' ? <ScreenBoard board={vm.board} pageLabel={vm.pageLabel} /> : null}
        {vm.phase === 'finished' ? (
          <ScreenFinal winners={vm.winners} board={vm.board} pageLabel={vm.pageLabel} pending={vm.finalPending} />
        ) : null}
      </AppShell>
    </div>
  );
}
