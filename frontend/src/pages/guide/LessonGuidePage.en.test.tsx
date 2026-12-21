import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { ROUTES } from '@/constants/routes';
import { GUIDE_LESSON_TEXTS as EN } from '@/constants/texts/en/guideLessonTexts';
import { GUIDE_TEXTS as EN_DECK } from '@/constants/texts/en/guideTexts';
import { GuideRoutes } from '@/routes/GuideRoutes';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

describe('LessonGuidePage in English', () => {
  // Red when `const D = uk` stays in `constants/guideLessonTexts.ts`: the deck label, the titles and the exit would be Ukrainian.
  it('L09 the deck label, the 13 titles in order and the exit are English', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={[ROUTES.GUIDE_LESSON]}>
        <Routes>
          <Route path="/guide/*" element={<GuideRoutes />} />
        </Routes>
      </MemoryRouter>,
    );
    const titles = Object.values(EN.SLIDES).map((slide) => slide.TITLE);

    expect(screen.getByRole('region', { name: EN.DECK_LABEL })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: EN.EXIT })).toHaveAttribute('href', ROUTES.ADMIN);
    const shown: string[] = [];
    for (let slide = 1; slide <= titles.length; slide += 1) {
      shown.push(screen.getByRole('heading', { level: 1 }).textContent);
      if (slide < titles.length) await user.click(screen.getByRole('button', { name: EN_DECK.DECK.NEXT }));
    }

    expect(shown).toEqual(titles);
    expect(titles).toHaveLength(13);
  });
});
