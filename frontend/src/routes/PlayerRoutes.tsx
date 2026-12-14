import type { ReactElement } from 'react';
import { Navigate, Outlet, Route, Routes } from 'react-router';

import { PlayerProvider } from '@/context/PlayerContext';
import { ROUTES } from '@/constants/routes';
import { usePlayerSessionGate } from '@/hooks/usePlayerSessionGate';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { HistoryPage } from '@/pages/player/HistoryPage';
import { JoinPage } from '@/pages/player/JoinPage';
import { PlayPage } from '@/pages/player/PlayPage';
import { RecoverPage } from '@/pages/player/RecoverPage';
import { ReplayPage } from '@/pages/player/ReplayPage';

/** Heartbeat and the redirect to the join page when the pupil has no session. */
function PlayerSessionGate(): ReactElement {
  const { unauthorised } = usePlayerSessionGate();
  return unauthorised ? <Navigate to={ROUTES.PLAYER_JOIN} replace /> : <Outlet />;
}

/** Layout of the pages that need a participant: state, realtime connection and world around them. */
function PlayerLayout(): ReactElement {
  return (
    <PlayerProvider>
      <PlayerSessionGate />
    </PlayerProvider>
  );
}

/**
 * The `/player/*` tree (docs/architecture.md f.4). Paths are relative to `/player`. Join and
 * recovery stand outside the provider: they have no session yet, so no socket and no 401 redirect.
 */
export function PlayerRoutes(): ReactElement {
  return (
    <Routes>
      <Route path="join" element={<JoinPage />} />
      <Route path="recover" element={<RecoverPage />} />
      <Route element={<PlayerLayout />}>
        <Route path="play" element={<PlayPage />} />
        <Route path="history" element={<HistoryPage />} />
        <Route path="history/:attemptId" element={<ReplayPage />} />
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
