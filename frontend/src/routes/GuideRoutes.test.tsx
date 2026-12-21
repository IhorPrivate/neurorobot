import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { GuideRoutes } from './GuideRoutes';

// The pages are tested by their features; here each is a marker, so the row holds after features 22 and 23.
vi.mock('@/pages/guide/PupilGuidePage', () => ({ PupilGuidePage: () => <p>page: pupil</p> }));
vi.mock('@/pages/guide/LessonGuidePage', () => ({ LessonGuidePage: () => <p>page: lesson</p> }));

function renderAt(path: string): void {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/guide/*" element={<GuideRoutes />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('GuideRoutes', () => {
  // Red when the `*` route is removed: an unknown address under /guide would render nothing.
  it('D25 /guide/zzz shows the not-found page; /guide and /guide/lesson render their page', () => {
    renderAt('/guide/zzz');
    expect(screen.getByRole('heading', { name: UI_TEXTS.NOT_FOUND.TITLE })).toBeInTheDocument();
  });

  it.each([
    ['/guide', 'page: pupil'],
    ['/guide/lesson', 'page: lesson'],
  ])('D25 %s renders its page', (path, marker) => {
    renderAt(path);

    expect(screen.getByText(marker)).toBeInTheDocument();
  });
});
