import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { GUIDE_LESSON_TEXTS } from '@/constants/guideLessonTexts';
import { GUIDE_TEXTS } from '@/constants/guideTexts';

import { LessonDeck, type LessonDeckProps } from './LessonDeck';

const COUNT = LESSON_GUIDE_SLIDES.length;
const titleOf = (index: number): string => {
  const id = LESSON_GUIDE_SLIDES[index]?.id as keyof typeof GUIDE_LESSON_TEXTS.SLIDES;
  return GUIDE_LESSON_TEXTS.SLIDES[id].TITLE;
};

/** Renders the deck at `index`; `rerender` changes the props the way an owner (the page, or `/screen`) does. */
function renderDeck(props: Partial<LessonDeckProps> = {}) {
  const onIndexChange = vi.fn();
  const view = (extra: Partial<LessonDeckProps>) => (
    <MemoryRouter>
      <LessonDeck index={0} onIndexChange={onIndexChange} {...props} {...extra} />
    </MemoryRouter>
  );
  const { rerender, unmount } = render(view({}));
  return {
    onIndexChange,
    unmount,
    rerender: (extra: Partial<LessonDeckProps>) => {
      rerender(view(extra));
    },
  };
}

describe('LessonDeck', () => {
  // Red when `LessonDeck` keeps an index of its own («Далі» would show the next slide without the owner, a new `index` would be ignored), when `controls` is not
  // passed on (buttons and the language switch would stay on `/screen`) or when the index is not clamped (99 would show a slide that does not exist).
  it('L10 shows its index prop and asks the owner for the next one; controls={false} keeps slide and progress only; index 99 is the last slide', async () => {
    const user = userEvent.setup();
    const controlled = renderDeck({ index: 2 });
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(titleOf(2));
    expect(screen.getByRole('region', { name: GUIDE_LESSON_TEXTS.DECK_LABEL })).toHaveAttribute('data-variant', 'class');

    await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));

    expect(controlled.onIndexChange).toHaveBeenCalledExactlyOnceWith(3);
    expect(screen.getByRole('heading', { level: 1 }).textContent, 'the slide stays until the owner changes the index').toBe(titleOf(2));
    controlled.rerender({ index: 5 });
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(titleOf(5));
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`6 / ${String(COUNT)}`);
    controlled.unmount();

    const viewOnly = renderDeck({ index: 0, controls: false });
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    expect(screen.queryByTestId('language-switch')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(titleOf(0));
    expect(screen.getByRole('progressbar', { name: GUIDE_TEXTS.DECK.PROGRESS })).toHaveAttribute('aria-valuenow', '1');
    viewOnly.unmount();

    renderDeck({ index: 99 });
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(titleOf(COUNT - 1));
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`${String(COUNT)} / ${String(COUNT)}`);
  });
});
