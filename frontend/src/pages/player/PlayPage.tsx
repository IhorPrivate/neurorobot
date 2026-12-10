import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/player/play`: the one shell of lobby, Architect, Trainer, waiting and final views. Placeholder until feature/13-player-app. */
export function PlayPage(): ReactElement {
  return <PagePlaceholder title="Play" owner={FEATURE.PLAYER_APP} />;
}
