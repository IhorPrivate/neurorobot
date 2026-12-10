import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it } from 'vitest';

import { ScreenRoutes } from './ScreenRoutes';

/** Mounts the tree where `AppRoutes` mounts it. */
function renderAt(path: string): void {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/screen/*" element={<ScreenRoutes />} />
      </Routes>
    </MemoryRouter>,
  );
}

// Skeleton state: every page is a placeholder. feature/15-screen-app replaces these cases with its own.
describe('ScreenRoutes', () => {
  it.each([
    ['/screen/0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90', 'NeuroRobot'],
  ])('renders the page of %s', (path, heading) => {
    renderAt(path);

    expect(screen.getByRole('heading', { level: 1, name: heading })).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveTextContent('feature/15-screen-app');
  });

  it.each(['/screen', '/screen/a/b'])('shows the not-found page for %s', (path) => {
    renderAt(path);

    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
  });
});
