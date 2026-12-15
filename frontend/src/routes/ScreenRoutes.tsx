import type { ReactElement } from 'react';
import { Route, Routes, useParams } from 'react-router';

import { ScreenProvider } from '@/context/ScreenContext';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { ScreenPage } from '@/pages/screen/ScreenPage';

/** The projector of one session; remounted when the id changes. */
function ScreenSession(): ReactElement {
  const { sessionId = '' } = useParams();
  return (
    <ScreenProvider key={sessionId} sessionId={sessionId}>
      <ScreenPage />
    </ScreenProvider>
  );
}

/**
 * The `/screen/*` tree: its provider and its route (docs/architecture.md f.4). Paths are
 * relative to `/screen`.
 */
export function ScreenRoutes(): ReactElement {
  return (
    <Routes>
      <Route path=":sessionId" element={<ScreenSession />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
