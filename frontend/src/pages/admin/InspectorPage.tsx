import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/admin/participants/:participantId`: read-only model, attempts and replay of one participant. Placeholder until feature/14-admin-app. */
export function InspectorPage(): ReactElement {
  return <PagePlaceholder title="Participant" owner={FEATURE.ADMIN_APP} />;
}
