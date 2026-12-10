import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it } from 'vitest';

import { AdminRoutes } from './AdminRoutes';

/** Mounts the tree where `AppRoutes` mounts it. */
function renderAt(path: string): void {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/admin/*" element={<AdminRoutes />} />
      </Routes>
    </MemoryRouter>,
  );
}

// Skeleton state: every page is a placeholder. feature/14-admin-app replaces these cases with its own.
describe('AdminRoutes', () => {
  it.each([
    ['/admin', 'Session'],
    ['/admin/login', 'Teacher login'],
    ['/admin/participants/7f3c2a10-5b1e-4c7d-9a43-1e2f3a4b5c6d', 'Participant'],
    ['/admin/leaderboard', 'Leaderboard'],
  ])('renders the page of %s', (path, heading) => {
    renderAt(path);

    expect(screen.getByRole('heading', { level: 1, name: heading })).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveTextContent('feature/14-admin-app');
  });

  it.each(['/admin/unknown'])('shows the not-found page for %s', (path) => {
    renderAt(path);

    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
  });
});
