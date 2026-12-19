import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { AppRoutes } from './AppRoutes';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
// The role trees are tested in their own files; here each is a marker.
vi.mock('./PlayerRoutes', () => ({ PlayerRoutes: () => <p>tree: player</p> }));
vi.mock('./AdminRoutes', () => ({ AdminRoutes: () => <p>tree: admin</p> }));
vi.mock('./ScreenRoutes', () => ({ ScreenRoutes: () => <p>tree: screen</p> }));

describe('AppRoutes in English', () => {
  // Red when the English text of the page is hard-coded (or the Ukrainian one is kept): the title would not follow the language.
  it('P05 the not-found page reads «Page not found» with a link to /player/join', () => {
    render(
      <MemoryRouter initialEntries={['/nowhere']}>
        <AppRoutes />
      </MemoryRouter>,
    );

    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Join a lesson' })).toHaveAttribute('href', '/player/join');
  });
});
