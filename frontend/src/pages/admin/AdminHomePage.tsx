import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/admin`: session creation, or the controls and dashboard of the live session. Placeholder until feature/14-admin-app. */
export function AdminHomePage(): ReactElement {
  return <PagePlaceholder title="Session" owner={FEATURE.ADMIN_APP} />;
}
