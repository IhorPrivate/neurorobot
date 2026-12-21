import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { PupilGuidePage } from './PupilGuidePage';

describe('PupilGuidePage', () => {
  // Red when the page renders nothing: in feature 21 `/guide` must show the not-found page until feature 22 replaces the body.
  it('D35 renders the not-found page in feature 21', () => {
    render(
      <MemoryRouter>
        <PupilGuidePage />
      </MemoryRouter>,
    );

    expect(screen.getByRole('heading', { name: UI_TEXTS.NOT_FOUND.TITLE })).toBeInTheDocument();
  });
});
