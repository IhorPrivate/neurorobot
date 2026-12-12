import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { AdminBoard } from '@/components/admin/AdminBoard';
import { useAdminLeaderboard } from '@/hooks/useAdminLeaderboard';

import styles from '@/components/admin/AdminBoard.module.scss';

/** `/admin/leaderboard`: the three tables of the session, preliminary until it is finished. */
export function AdminLeaderboardPage(): ReactElement {
  const view = useAdminLeaderboard();
  return (
    <div className={styles.page}>
      <h1 className={styles.title}>{view.title}</h1>
      {view.kind === 'ready' ? <AdminBoard board={view.board} /> : <p role="status">{view.text}</p>}
      {view.kind === 'none' ? (
        <Link className={styles.link} to={view.homePath}>
          {view.homeLabel}
        </Link>
      ) : null}
    </div>
  );
}
