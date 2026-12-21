import { lazy, type ReactElement, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router';

import { ROUTES } from '@/constants/routes';
import { UI_TEXTS } from '@/constants/uiTexts';
import { NotFoundPage } from '@/pages/NotFoundPage';

// One chunk per role, so that a pupil's phone does not download the teacher's code.
const PlayerRoutes = lazy(async () => ({ default: (await import('./PlayerRoutes')).PlayerRoutes }));
const AdminRoutes = lazy(async () => ({ default: (await import('./AdminRoutes')).AdminRoutes }));
const ScreenRoutes = lazy(async () => ({ default: (await import('./ScreenRoutes')).ScreenRoutes }));
const GuideRoutes = lazy(async () => ({ default: (await import('./GuideRoutes')).GuideRoutes }));

/**
 * The top of the route table: the redirect of `/`, the three role trees, the guide tree and the not-found page.
 * Each tree keeps its own routes and providers in its own file.
 */
export function AppRoutes(): ReactElement {
  return (
    <Suspense fallback={<p role="status">{UI_TEXTS.COMMON.LOADING}</p>}>
      <Routes>
        <Route path={ROUTES.ROOT} element={<Navigate to={ROUTES.PLAYER_JOIN} replace />} />
        <Route path={`${ROUTES.PLAYER}/*`} element={<PlayerRoutes />} />
        <Route path={`${ROUTES.ADMIN}/*`} element={<AdminRoutes />} />
        <Route path={`${ROUTES.SCREEN_ROOT}/*`} element={<ScreenRoutes />} />
        <Route path={`${ROUTES.GUIDE}/*`} element={<GuideRoutes />} />
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </Suspense>
  );
}
