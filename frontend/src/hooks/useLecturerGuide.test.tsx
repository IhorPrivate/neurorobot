import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';

import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { formatClock } from '@/utils/lessonClock';

import { useLecturerGuide } from './useLecturerGuide';

const wrapper = ({ children }: { children: ReactNode }) => <MemoryRouter initialEntries={['/admin/guide#3']}>{children}</MemoryRouter>;
const budgetOf = (id: string): string => formatClock((LESSON_GUIDE_SLIDES.find((slide) => slide.id === id)?.seconds ?? 0) * 1000);

describe('useLecturerGuide', () => {
  // Red when the note is taken by `index + 1` (the note of `sensors` at #3), or `index` and `onIndexChange` leave the result (the seam of feature 24).
  it('L07 at #3 the index is 2 with the note of loop and its budget; onIndexChange(3) gives sensors; the tabs switch; index and onIndexChange are in the result', () => {
    const { result } = renderHook(() => useLecturerGuide(), { wrapper });

    expect(result.current.index).toBe(2);
    expect(result.current.deck.slide.id).toBe('loop');
    expect(result.current.note).toBe(GUIDE_NOTES_TEXTS.NOTES.loop);
    expect(result.current.timer.slideBudget).toBe(budgetOf('loop'));
    expect(result.current.tab).toBe('notes');
    expect(result.current.tabs.map((tab) => [tab.id, tab.label, tab.selected])).toEqual([
      ['notes', GUIDE_NOTES_TEXTS.VIEW.TAB_NOTES, true],
      ['slide', GUIDE_NOTES_TEXTS.VIEW.TAB_SLIDE, false],
    ]);
    expect(typeof result.current.onIndexChange).toBe('function');
    expect(typeof result.current.onTabsKeyDown, 'the tablist key handler is in the view model').toBe('function');
    expect(result.current.layerRef, 'the layer ref is in the view model').toHaveProperty('current');
    expect(result.current.panelRef, 'the panel ref is in the view model').toHaveProperty('current');

    act(() => { result.current.onIndexChange(3); });

    expect(result.current.index).toBe(3);
    expect(result.current.note).toBe(GUIDE_NOTES_TEXTS.NOTES.sensors);
    expect(result.current.timer.slideBudget).toBe(budgetOf('sensors'));
    expect(result.current.deck.positionText).toBe(`4 / ${String(LESSON_GUIDE_SLIDES.length)}`);

    act(() => { result.current.tabs[1]?.onSelect(); });
    expect(result.current.tab).toBe('slide');
    expect(result.current.tabs.map((tab) => tab.selected)).toEqual([false, true]);
    expect(result.current.index, 'the tab does not move the slide').toBe(3);

    act(() => { result.current.tabs[0]?.onSelect(); });
    expect(result.current.tab).toBe('notes');
    expect(result.current.tabs.map((tab) => tab.selected)).toEqual([true, false]);
  });

  // Red when two entries of the notes swap (a slide shows the note of another), when the note is taken by the place and not by the slide's id, or when the budget
  // is not the slide's own `seconds`; every one of the 13 slides is checked, so a swap anywhere in the list turns this red.
  it('L07 on every one of the 13 slides the note is the note of its id and the budget is its own seconds', () => {
    const { result } = renderHook(() => useLecturerGuide(), { wrapper });

    for (const [index, slide] of LESSON_GUIDE_SLIDES.entries()) {
      act(() => { result.current.onIndexChange(index); });
      expect(result.current.deck.slide.id, `slide ${String(index + 1)}`).toBe(slide.id);
      expect(result.current.note, `the note of ${slide.id}`).toBe((GUIDE_NOTES_TEXTS.NOTES as Record<string, unknown>)[slide.id]);
      expect(result.current.timer.slideBudget, `the budget of ${slide.id}`).toBe(budgetOf(slide.id));
    }
  });
});
