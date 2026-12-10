import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/player/recover`: session code and recovery code form. Placeholder until feature/13-player-app. */
export function RecoverPage(): ReactElement {
  return <PagePlaceholder title="Return to a session" owner={FEATURE.PLAYER_APP} />;
}
