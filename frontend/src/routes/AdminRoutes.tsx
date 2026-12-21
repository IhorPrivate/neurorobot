import type { ReactElement } from 'react';
import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router';

import { AdminHeader } from '@/components/admin/AdminHeader';
import { ConnectionBanner } from '@/components/connection/ConnectionBanner';
import { AppShell } from '@/components/layout/AppShell';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { ROUTES } from '@/constants/routes';
import { AdminProvider } from '@/context/AdminContext';
import { useAdminAuth } from '@/hooks/useAdminAuth';
import { useAdminFrame } from '@/hooks/useAdminFrame';
import { AdminGuidePage } from '@/pages/admin/AdminGuidePage';
import { AdminHomePage } from '@/pages/admin/AdminHomePage';
import { AdminLeaderboardPage } from '@/pages/admin/AdminLeaderboardPage';
import { AdminLoginPage } from '@/pages/admin/AdminLoginPage';
import { InspectorPage } from '@/pages/admin/InspectorPage';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { problemText } from '@/utils/adminProblems';

/** Header, connection banner and the page of the guarded tree; sends the teacher to the login after a later 401. */
function AdminFrame({ onLogout, authError }: { onLogout: () => Promise<void>; authError: unknown }): ReactElement {
  const { unauthorised, loginRedirect, username, links, banner, onLogout: logout, logoutError } = useAdminFrame(onLogout, authError);
  if (unauthorised) return <Navigate to={loginRedirect.to} replace state={{ from: loginRedirect.from }} />;
  return (
    <AppShell
      header={<AdminHeader username={username} links={links} onLogout={logout} logoutError={logoutError} />}
      banner={<ConnectionBanner {...banner} />}
    >
      <Outlet />
    </AppShell>
  );
}

/** Checks who is logged in; renders the provider and the frame for a teacher, else sends to the login page. */
function AdminGate(): ReactElement {
  const { admin, checking, error, logout } = useAdminAuth();
  const location = useLocation();
  if (checking) {
    return (
      <p role="status" aria-live="polite">
        {ADMIN_TEXTS.FRAME.CHECKING}
      </p>
    );
  }
  if (admin === null) {
    if (error !== null) {
      return (
        <p role="status" aria-live="polite">
          {problemText(error)} {ADMIN_TEXTS.FRAME.RELOAD}
        </p>
      );
    }
    return <Navigate to={ROUTES.ADMIN_LOGIN} replace state={{ from: location.pathname }} />;
  }
  return (
    <AdminProvider admin={admin}>
      <AdminFrame onLogout={logout} authError={error} />
    </AdminProvider>
  );
}

/**
 * The `/admin/*` tree: the login page, then the gated provider and frame around the home page, the
 * inspector and the leaderboard (docs/architecture.md f.4). Paths are relative to `/admin`.
 */
export function AdminRoutes(): ReactElement {
  return (
    <Routes>
      <Route path="login" element={<AdminLoginPage />} />
      <Route element={<AdminGate />}>
        <Route index element={<AdminHomePage />} />
        <Route path="participants/:participantId" element={<InspectorPage />} />
        <Route path="leaderboard" element={<AdminLeaderboardPage />} />
        <Route path="guide" element={<AdminGuidePage />} />
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
