import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { ROUTES } from '@/constants/routes';
import * as enGuide from '@/constants/texts/en/guideTexts';
import * as enPupil from '@/constants/texts/en/guidePupilTexts';
import { GuideRoutes } from '@/routes/GuideRoutes';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

const E = enPupil.GUIDE_PUPIL_TEXTS;
const IDS = ['goal', 'sensors', 'architect', 'trainer', 'score', 'start'] as const;

describe('PupilGuidePage in English', () => {
  // Red when a selector keeps the Ukrainian dictionary (`const D = uk`): the guide would speak Ukrainian to a pupil who chose English.
  it('P07 the six titles, EXIT, FINISH, the deck label and «Slide 1 of 6» are the English texts', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={[ROUTES.GUIDE]}>
        <Routes>
          <Route path={`${ROUTES.GUIDE}/*`} element={<GuideRoutes />} />
        </Routes>
      </MemoryRouter>,
    );

    expect(screen.getByRole('region', { name: E.DECK_LABEL })).toBeInTheDocument();
    // the visible position is aria-hidden: read it from the progress bar and the live region
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuetext', enGuide.GUIDE_TEXTS.DECK.POSITION(1, IDS.length));
    expect(screen.getByTestId('guide-announce')).toHaveTextContent(enGuide.GUIDE_TEXTS.DECK.POSITION(1, IDS.length));
    expect(screen.getByRole('link', { name: E.EXIT })).toBeInTheDocument();
    for (const [index, id] of IDS.entries()) {
      if (index > 0) await user.click(screen.getByRole('button', { name: new RegExp(enGuide.GUIDE_TEXTS.DECK.NEXT) }));
      expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(E.SLIDES[id].TITLE);
    }
    expect(screen.getByRole('link', { name: E.FINISH })).toBeInTheDocument();
  });
});
