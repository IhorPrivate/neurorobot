import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { AppRoutes } from './AppRoutes';

// The role trees are tested in their own files; here each is a marker.
vi.mock('./PlayerRoutes', () => ({ PlayerRoutes: () => <p>tree: player</p> }));
vi.mock('./AdminRoutes', () => ({ AdminRoutes: () => <p>tree: admin</p> }));
vi.mock('./ScreenRoutes', () => ({ ScreenRoutes: () => <p>tree: screen</p> }));

function renderAt(path: string): void {
  render(
    <MemoryRouter initialEntries={[path]}>
      <AppRoutes />
    </MemoryRouter>,
  );
}

describe('AppRoutes', () => {
  it.each([
    ['/player/join', 'tree: player'],
    ['/player/play', 'tree: player'],
    ['/player', 'tree: player'],
    ['/admin', 'tree: admin'],
    ['/admin/login', 'tree: admin'],
    ['/screen/0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90', 'tree: screen'],
  ])('hands %s to its role tree', async (path, marker) => {
    renderAt(path);

    expect(await screen.findByText(marker)).toBeInTheDocument();
  });

  it('redirects / to the player tree (join page)', async () => {
    renderAt('/');

    expect(await screen.findByText('tree: player')).toBeInTheDocument();
  });

  it('shows the not-found page for an address outside the trees', () => {
    renderAt('/nowhere');

    expect(screen.getByRole('heading', { name: 'Сторінку не знайдено' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Приєднатися до заняття' })).toHaveAttribute('href', '/player/join');
  });
});
