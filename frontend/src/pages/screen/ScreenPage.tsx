import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/screen/:sessionId` (`#token=`): projector lobby, live board and final table. Placeholder until feature/15-screen-app. */
export function ScreenPage(): ReactElement {
  return <PagePlaceholder title="NeuroRobot" owner={FEATURE.SCREEN_APP} />;
}
