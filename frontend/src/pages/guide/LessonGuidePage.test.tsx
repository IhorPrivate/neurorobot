import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { LessonGuidePage } from './LessonGuidePage';

describe('LessonGuidePage', () => {
  // Red when the page renders nothing: in feature 21 `/guide/lesson` must show the not-found page until feature 23 replaces the body.
  it('D35 renders the not-found page in feature 21', () => {
    render(
      <MemoryRouter>
        <LessonGuidePage />
      </MemoryRouter>,
    );

    expect(screen.getByRole('heading', { name: UI_TEXTS.NOT_FOUND.TITLE })).toBeInTheDocument();
  });
});
