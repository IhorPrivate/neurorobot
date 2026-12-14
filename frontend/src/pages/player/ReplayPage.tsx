import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { AppShell } from '@/components/layout/AppShell';
import { AttemptReplayViewer } from '@/components/player/attempts/AttemptReplayViewer';
import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { ROUTES } from '@/constants/routes';
import { useReplayPage } from '@/hooks/useReplayPage';

import styles from './ReplayPage.module.scss';

/** `/player/history/:attemptId`: replay of one own attempt. */
export function ReplayPage(): ReactElement {
  const view = useReplayPage();
  return (
    <AppShell
      header={
        <Link className={styles.back} to={ROUTES.PLAYER_HISTORY}>
          {T.REPLAY.BACK}
        </Link>
      }
    >
      {view.kind === 'ready' ? (
        <AttemptReplayViewer view={view.viewer} />
      ) : (
        <p className={styles.note} role={view.kind === 'loading' ? 'status' : 'alert'}>
          {view.text}
        </p>
      )}
    </AppShell>
  );
}
