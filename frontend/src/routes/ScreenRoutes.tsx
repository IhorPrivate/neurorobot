import type { ReactElement } from 'react';
import { Route, Routes } from 'react-router';

import { ConnectionProvider } from '@/context/ConnectionContext';
import { ScreenProvider } from '@/context/ScreenContext';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { ScreenPage } from '@/pages/screen/ScreenPage';

/**
 * The `/screen/*` tree: its providers and its route (docs/architecture.md f.4). Paths are
 * relative to `/screen`. Owned by feature/15-screen-app.
 */
export function ScreenRoutes(): ReactElement {
  return (
    <ConnectionProvider>
      <ScreenProvider>
        <Routes>
          <Route path=":sessionId" element={<ScreenPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </ScreenProvider>
    </ConnectionProvider>
  );
}
