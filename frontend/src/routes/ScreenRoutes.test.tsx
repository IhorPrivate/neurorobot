import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { getScreenSession } from '@/services/screenService';
import { SESSION_ID } from '@/test/screenBuilders';

import { ScreenRoutes } from './ScreenRoutes';

vi.mock('@/services/screenService');

/** Mounts the tree where `AppRoutes` mounts it. */
function renderAt(path: string): void {
  vi.mocked(getScreenSession).mockReturnValue(new Promise(() => undefined));
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/screen/*" element={<ScreenRoutes />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('ScreenRoutes', () => {
  // Red when the route is `:sessionId/*` (then /screen/a/b renders the projector).
  it('T37 /screen/{id} renders the NeuroRobot page and the connecting notice; /screen and /screen/a/b are not found', () => {
    renderAt(`/screen/${SESSION_ID}`);
    expect(screen.getByRole('heading', { level: 1, name: 'NeuroRobot' })).toBeInTheDocument();
    expect(screen.getByRole('status', { name: '' })).toHaveTextContent('Підключаємо екран…');
  });

  it.each(['/screen', '/screen/a/b'])('T37 shows the not-found page for %s', (path) => {
    renderAt(path);

    expect(screen.getByRole('heading', { name: 'Сторінку не знайдено' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'NeuroRobot' })).not.toBeInTheDocument();
  });
});
