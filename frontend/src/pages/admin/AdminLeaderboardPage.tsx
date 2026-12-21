import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { AdminBoard } from '@/components/admin/AdminBoard';
import { LeaderboardChart } from '@/components/admin/LeaderboardChart';
import { LeaderboardCongrats } from '@/components/admin/LeaderboardCongrats';
import { useAdminLeaderboard } from '@/hooks/useAdminLeaderboard';

import styles from './AdminPage.module.scss';

/** `/admin/leaderboard`: congratulations once final, the chart of overall scores, the three tables of the session. */
export function AdminLeaderboardPage(): ReactElement {
  const view = useAdminLeaderboard();
  return (
    <div className={styles.page}>
      <h1 className={styles.title}>{view.title}</h1>
      {view.kind === 'ready' ? (
        <>
          <LeaderboardCongrats board={view.board} />
          <LeaderboardChart board={view.board} />
          <AdminBoard board={view.board} />
        </>
      ) : (
        <p role="status">{view.text}</p>
      )}
      {view.kind === 'none' ? (
        <Link className={styles.link} to={view.homePath}>
          {view.homeLabel}
        </Link>
      ) : null}
    </div>
  );
}
