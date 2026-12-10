import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/admin/leaderboard`: the three tables, preliminary or final. Placeholder until feature/14-admin-app. */
export function AdminLeaderboardPage(): ReactElement {
  return <PagePlaceholder title="Leaderboard" owner={FEATURE.ADMIN_APP} />;
}
