import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/admin/login`: login form. Placeholder until feature/14-admin-app. */
export function AdminLoginPage(): ReactElement {
  return <PagePlaceholder title="Teacher login" owner={FEATURE.ADMIN_APP} />;
}
