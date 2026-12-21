import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { AnalyticsPanel } from '@/components/admin/AnalyticsPanel';
import { ParticipantTable } from '@/components/admin/ParticipantTable';
import { SessionPanel } from '@/components/admin/SessionPanel';
import { GuideEntryLink } from '@/components/guide/GuideEntryLink';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { ROUTES } from '@/constants/routes';
import { useAdminHome } from '@/hooks/useAdminHome';

import styles from './AdminPage.module.scss';

/** `/admin`: the session panel, and for a lobby, running or finished session the participant table, analytics and the leaderboard link. */
export function AdminHomePage(): ReactElement {
  const view = useAdminHome();
  return (
    <div className={styles.page}>
      <SessionPanel />
      <GuideEntryLink to={ROUTES.GUIDE_LESSON} label={ADMIN_TEXTS.GUIDE.CLASS_DECK} />
      <GuideEntryLink to={ROUTES.ADMIN_GUIDE} label={ADMIN_TEXTS.GUIDE.LECTURER} />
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
