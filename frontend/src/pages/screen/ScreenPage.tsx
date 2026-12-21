import type { ReactElement } from 'react';

import { ConnectionBanner } from '@/components/connection/ConnectionBanner';
import { AppShell } from '@/components/layout/AppShell';
import { ScreenBoard } from '@/components/screen/ScreenBoard';
import { ScreenDeck } from '@/components/screen/ScreenDeck';
import { ScreenFinal } from '@/components/screen/ScreenFinal';
import { ScreenHeader } from '@/components/screen/ScreenHeader';
import { ScreenLobby } from '@/components/screen/ScreenLobby';
import { ScreenNotice } from '@/components/screen/ScreenNotice';
import { ScreenPauseBanner } from '@/components/screen/ScreenPauseBanner';
import { useScreenView } from '@/hooks/useScreenView';

import styles from './ScreenPage.module.scss';

/**
 * `/screen/:sessionId` (`#token=`): projector lobby, live board, pause and final table, or the lesson
 * deck in place of the lobby or the board while the lecturer shows it (the lobby or the board stays
 * when the deck's code cannot be loaded). Read-only, no buttons.
 */
export function ScreenPage(): ReactElement {
  const vm = useScreenView();
  const notice = vm.notice === null ? null : <ScreenNotice text={vm.notice} />;
  const ordinary = (
    <div className={styles.page}>
      <AppShell
        variant="projector"
        header={<ScreenHeader worldTitle={vm.worldTitle} stageLabel={vm.stageLabel} joinCode={vm.headerJoinCode} />}
        banner={
          <>
            <ConnectionBanner status={vm.connection.status} syncing={vm.connection.syncing} />
            {vm.paused ? <ScreenPauseBanner message={vm.pauseMessage} /> : null}
          </>
        }
      >
        {vm.phase === 'cancelled' ? null : notice}
        {vm.phase === 'lobby' && vm.joinUrl !== null && vm.joinCode !== null ? (
          <ScreenLobby joinUrl={vm.joinUrl} joinCode={vm.joinCode} headCount={vm.headCount} />
        ) : null}
        {vm.phase === 'live' ? <ScreenBoard board={vm.board} pageLabel={vm.pageLabel} /> : null}
        {/* Cancelled: the notice heads the left column (as the podium of the final), so the taller right column sets the height. */}
        {vm.phase === 'cancelled' ? <ScreenBoard board={vm.board} pageLabel={vm.pageLabel} lead={notice} /> : null}
        {vm.phase === 'finished' ? (
          <ScreenFinal winners={vm.winners} board={vm.board} pageLabel={vm.pageLabel} pending={vm.finalPending} />
        ) : null}
      </AppShell>
    </div>
  );
  // the ordinary view is also the deck's fallback when its code cannot be loaded
  if (vm.deckIndex !== null) return <ScreenDeck index={vm.deckIndex} connection={vm.connection} fallback={ordinary} />;
  return ordinary;
}
