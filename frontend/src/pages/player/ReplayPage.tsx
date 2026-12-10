import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/player/history/:attemptId`: replay of one own attempt. Placeholder until feature/13-player-app. */
export function ReplayPage(): ReactElement {
  return <PagePlaceholder title="Attempt replay" owner={FEATURE.PLAYER_APP} />;
}
