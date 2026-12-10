import type { ReactElement } from 'react';
import { Route, Routes } from 'react-router';

import { ConnectionProvider } from '@/context/ConnectionContext';
import { PlayerProvider } from '@/context/PlayerContext';
import { WorldProvider } from '@/context/WorldContext';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { HistoryPage } from '@/pages/player/HistoryPage';
import { JoinPage } from '@/pages/player/JoinPage';
import { PlayPage } from '@/pages/player/PlayPage';
import { RecoverPage } from '@/pages/player/RecoverPage';
import { ReplayPage } from '@/pages/player/ReplayPage';

/**
 * The `/player/*` tree: its providers and its routes (docs/architecture.md f.4). Paths are
 * relative to `/player`. Owned by feature/13-player-app, which adds the redirect to
 * `/player/join` when the snapshot request answers 401.
 */
export function PlayerRoutes(): ReactElement {
  return (
    <ConnectionProvider>
      <PlayerProvider>
        <WorldProvider>
          <Routes>
            <Route path="join" element={<JoinPage />} />
            <Route path="recover" element={<RecoverPage />} />
            <Route path="play" element={<PlayPage />} />
            <Route path="history" element={<HistoryPage />} />
            <Route path="history/:attemptId" element={<ReplayPage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Routes>
        </WorldProvider>
      </PlayerProvider>
    </ConnectionProvider>
  );
}
