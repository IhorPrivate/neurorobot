import type { ReactElement } from 'react';

import { PagePlaceholder } from '@/components/PagePlaceholder/PagePlaceholder';
import { FEATURE } from '@/constants/features';

/** `/player/join` (`?code=`): join form, robot customizer, recovery code after joining. Placeholder until feature/13-player-app. */
export function JoinPage(): ReactElement {
  return <PagePlaceholder title="Join a session" owner={FEATURE.PLAYER_APP} />;
}
