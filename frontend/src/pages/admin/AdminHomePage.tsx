import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { AnalyticsPanel } from '@/components/admin/AnalyticsPanel';
import { ParticipantTable } from '@/components/admin/ParticipantTable';
import { SessionPanel } from '@/components/admin/SessionPanel';
import { useAdminHome } from '@/hooks/useAdminHome';

import styles from '@/components/admin/AdminBoard.module.scss';

/** `/admin`: the session panel, and for a lobby, running or finished session the participant table, analytics and the leaderboard link. */
export function AdminHomePage(): ReactElement {
  const view = useAdminHome();
  return (
    <div className={styles.page}>
      <SessionPanel />
      {view.showBoard ? (
        <>
          <ParticipantTable />
          <AnalyticsPanel />
          <Link className={styles.link} to={view.leaderboardPath}>
            {view.leaderboardLabel}
          </Link>
        </>
      ) : null}
    </div>
  );
}
