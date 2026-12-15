import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { AppShell } from '@/components/layout/AppShell';
import { AttemptHistoryList } from '@/components/player/attempts/AttemptHistoryList';
import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { ROUTES } from '@/constants/routes';

import styles from './HistoryPage.module.scss';

/** `/player/history`: own attempts of both stages. */
export function HistoryPage(): ReactElement {
  return (
    <AppShell
      header={
        <Link className={styles.back} to={ROUTES.PLAYER_PLAY}>
          {T.HISTORY.BACK_TO_GAME}
        </Link>
      }
    >
      <AttemptHistoryList />
    </AppShell>
  );
}
