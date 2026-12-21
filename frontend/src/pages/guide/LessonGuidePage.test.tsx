import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it } from 'vitest';

import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { GUIDE_LESSON_TEXTS } from '@/constants/guideLessonTexts';
import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { ROUTES } from '@/constants/routes';
import { GuideRoutes } from '@/routes/GuideRoutes';

const COUNT = LESSON_GUIDE_SLIDES.length;
const TITLES = LESSON_GUIDE_SLIDES.map((slide) => GUIDE_LESSON_TEXTS.SLIDES[slide.id as keyof typeof GUIDE_LESSON_TEXTS.SLIDES].TITLE);
/** Every item of every note of every slide: none of them may be in the class deck. */
const NOTE_TEXTS = Object.values(GUIDE_NOTES_TEXTS.NOTES).flatMap((note) => [...note.SAY, ...note.ASK, ...note.SHOW]);

/** The class deck as `AppRoutes` mounts it, with a probe where the exit link leads. */
function renderLesson(): void {
  render(
    <MemoryRouter initialEntries={[ROUTES.GUIDE_LESSON]}>
      <Routes>
        <Route path="/guide/*" element={<GuideRoutes />} />
        <Route path={ROUTES.ADMIN} element={<p data-testid="admin-probe">admin</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

/** The document holds no lecturer's view, no timer, no notes block and no text of any note. */
function expectNoNotes(): void {
  expect(screen.queryByTestId('guide-notes')).not.toBeInTheDocument();
  expect(screen.queryByTestId('guide-lecturer')).not.toBeInTheDocument();
  expect(screen.queryByRole('timer')).not.toBeInTheDocument();
  const text = document.body.textContent;
  for (const note of NOTE_TEXTS) expect(text, note).not.toContain(note);
}

describe('LessonGuidePage', () => {
  // Red when the note of the slide is rendered under it (any SAY, ASK or SHOW text, or the notes block, is in the document), when a slide is missing from the
  // walk or the exit link stops leading to /admin.
  it('L08 /guide/lesson shows slide 1 of 13 in the class variant, the 13 titles in order, the exit to /admin and no note on any slide', async () => {
    const user = userEvent.setup();
    renderLesson();

    expect(screen.getByRole('region', { name: GUIDE_LESSON_TEXTS.DECK_LABEL })).toHaveAttribute('data-variant', 'class');
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`1 / ${String(COUNT)}`);
    const shown: string[] = [];
    for (let slide = 1; slide <= COUNT; slide += 1) {
      shown.push(screen.getByRole('heading', { level: 1 }).textContent);
      expectNoNotes();
      if (slide < COUNT) await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));
    }

    expect(COUNT).toBe(13);
    expect(shown).toEqual(TITLES);
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`${String(COUNT)} / ${String(COUNT)}`);
    expect(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT })).toBeDisabled();

    const exit = screen.getByRole('link', { name: GUIDE_LESSON_TEXTS.EXIT });
    expect(exit).toHaveAttribute('href', ROUTES.ADMIN);
    await user.click(exit);
    expect(screen.getByTestId('admin-probe')).toBeInTheDocument();
  });
});
