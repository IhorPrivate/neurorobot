import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/player/history`: own attempts of both stages. Placeholder until feature/13-player-app. */
export function HistoryPage(): ReactElement {
  return <PagePlaceholder title="My attempts" owner={FEATURE.PLAYER_APP} />;
}
