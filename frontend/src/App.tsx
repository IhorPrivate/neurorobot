import type { ReactElement } from 'react';
import { BrowserRouter } from 'react-router';

import { AppRoutes } from '@/routes/AppRoutes';

/** The application: the browser router around the route table; each role tree mounts its own providers. */
export function App(): ReactElement {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  );
}
