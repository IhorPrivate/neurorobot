import type { ReactElement } from 'react';
import { Route, Routes } from 'react-router';

import { AdminProvider } from '@/context/AdminContext';
import { ConnectionProvider } from '@/context/ConnectionContext';
import { WorldProvider } from '@/context/WorldContext';
import { AdminHomePage } from '@/pages/admin/AdminHomePage';
import { AdminLeaderboardPage } from '@/pages/admin/AdminLeaderboardPage';
import { AdminLoginPage } from '@/pages/admin/AdminLoginPage';
import { InspectorPage } from '@/pages/admin/InspectorPage';
import { NotFoundPage } from '@/pages/NotFoundPage';

/**
 * The `/admin/*` tree: its providers and its routes (docs/architecture.md f.4). Paths are
 * relative to `/admin`. Owned by feature/14-admin-app, which adds the redirect to
 * `/admin/login` on 401.
 */
export function AdminRoutes(): ReactElement {
  return (
    <ConnectionProvider>
      <AdminProvider>
        <WorldProvider>
          <Routes>
            <Route index element={<AdminHomePage />} />
            <Route path="login" element={<AdminLoginPage />} />
            <Route path="participants/:participantId" element={<InspectorPage />} />
            <Route path="leaderboard" element={<AdminLeaderboardPage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Routes>
        </WorldProvider>
      </AdminProvider>
    </ConnectionProvider>
  );
}
