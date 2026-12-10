import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it } from 'vitest';

import { PlayerRoutes } from './PlayerRoutes';

/** Mounts the tree where `AppRoutes` mounts it. */
function renderAt(path: string): void {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/player/*" element={<PlayerRoutes />} />
      </Routes>
    </MemoryRouter>,
  );
}

// Skeleton state: every page is a placeholder. feature/13-player-app replaces these cases with its own.
describe('PlayerRoutes', () => {
  it.each([
    ['/player/join', 'Join a session'],
    ['/player/recover', 'Return to a session'],
    ['/player/play', 'Play'],
    ['/player/history', 'My attempts'],
    ['/player/history/7f3c2a10-5b1e-4c7d-9a43-1e2f3a4b5c6d', 'Attempt replay'],
  ])('renders the page of %s', (path, heading) => {
    renderAt(path);

    expect(screen.getByRole('heading', { level: 1, name: heading })).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveTextContent('feature/13-player-app');
  });

  it.each(['/player', '/player/unknown'])('shows the not-found page for %s', (path) => {
    renderAt(path);

    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
  });
});
