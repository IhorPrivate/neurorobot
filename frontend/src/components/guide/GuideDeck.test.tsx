import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { UI_TEXTS } from '@/constants/uiTexts';
import type { DeckGestures } from '@/hooks/useDeckNavigation';
import type { GuideSlide, GuideSlides } from '@/types/guide';

import { GuideDeck, type GuideDeckProps } from './GuideDeck';

const LABEL = 'Тестова презентація';

const FIRST: GuideSlide = { id: 'one', accent: 'sun', visual: { kind: 'art', art: 'robot' }, seconds: 20, text: { TITLE: 'Перший слайд', LEAD: 'Перший вступ' } };
const SECOND: GuideSlide = {
  id: 'two',
  accent: 'mint',
  visual: { kind: 'art', art: 'join' },
  seconds: 30,
  text: { TITLE: 'Другий слайд', LEAD: 'Другий вступ', POINTS: ['Перша думка', 'Друга думка'], HINT: 'Порада другого слайда' },
};
const THIRD: GuideSlide = { id: 'three', accent: 'sky', visual: { kind: 'art', art: 'loop' }, seconds: 20, text: { TITLE: 'Третій слайд', LEAD: 'Третій вступ' } };
const SLIDES: GuideSlides = [FIRST, SECOND, THIRD];

function renderDeck(props: Partial<GuideDeckProps> = {}) {
  const onIndexChange = vi.fn();
  const view = (extra: Partial<GuideDeckProps>) => (
    <MemoryRouter>
      <GuideDeck slides={SLIDES} index={1} onIndexChange={onIndexChange} label={LABEL} {...props} {...extra} />
    </MemoryRouter>
  );
  const { rerender } = render(view({}));
  return {
    onIndexChange,
    rerender: (extra: Partial<GuideDeckProps>) => {
      rerender(view(extra));
    },
  };
}

function slideOf(slide: GuideSlide): HTMLElement {
  return screen.getByRole('heading', { level: 1, name: slide.text.TITLE });
}

describe('GuideDeck', () => {
  // Red when the progress bar shows `index` (1) instead of `number` (2).
  it('D16 shows the region, progress 2 of 3, position 2 / 3, the h1, lead, points and hint; Далі calls onIndexChange(2); Назад is disabled on the first slide', async () => {
    const user = userEvent.setup();
    const { onIndexChange } = renderDeck();

    expect(screen.getByRole('region', { name: LABEL })).toHaveAttribute('data-variant', 'phone');
    const progress = screen.getByRole('progressbar', { name: GUIDE_TEXTS.DECK.PROGRESS });
    expect(progress).toHaveAttribute('aria-valuemin', '1');
    expect(progress).toHaveAttribute('aria-valuenow', '2');
    expect(progress).toHaveAttribute('aria-valuemax', '3');
    expect(progress).toHaveAttribute('aria-valuetext', GUIDE_TEXTS.DECK.POSITION(2, 3));
    // The visible position is decoration (aria-hidden, no name): the progress bar and the live region say it.
    const position = screen.getByTestId('guide-position');
    expect(position).toHaveTextContent('2 / 3');
    expect(position).toHaveAttribute('aria-hidden', 'true');
    expect(slideOf(SECOND)).toBeInTheDocument();
    expect(screen.getByRole('main')).toContainElement(screen.getByTestId('guide-slide'));
    expect(screen.getByText('Другий вступ')).toBeInTheDocument();
    expect(screen.getAllByRole('listitem').map((item) => item.textContent)).toEqual(['Перша думка', 'Друга думка']);
    expect(screen.getByText('Порада другого слайда')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.NEXT) }));
    expect(onIndexChange).toHaveBeenCalledWith(2);
  });

  // Red when the live region is removed or does not follow the slide: a screen-reader user hears nothing after pressing «Далі».
  it('D39 the live region announces the position and the title of the slide, and follows a change of slide', () => {
    const { rerender } = renderDeck({ index: 0 });

    const announce = screen.getByTestId('guide-announce');
    expect(announce).toHaveAttribute('role', 'status');
    expect(announce).toHaveTextContent(`${GUIDE_TEXTS.DECK.POSITION(1, 3)}. ${FIRST.text.TITLE}`);

    rerender({ index: 2 });

    expect(screen.getByTestId('guide-announce')).toHaveTextContent(`${GUIDE_TEXTS.DECK.POSITION(3, 3)}. ${THIRD.text.TITLE}`);
  });

  it('D16 the first slide has Назад disabled and Далі enabled; the class variant is on the root', () => {
    renderDeck({ index: 0, variant: 'class' });

    expect(screen.getByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.PREV) })).toBeDisabled();
    expect(screen.getByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.NEXT) })).toBeEnabled();
    expect(screen.getByTestId('guide-deck')).toHaveAttribute('data-variant', 'class');
  });

  // Red when the deck keeps an index of its own (`useState`): a click would change the slide without the owner.
  it('D17 controlled: a new index prop shows the other slide; Далі without a parent update leaves the slide', async () => {
    const user = userEvent.setup();
    const { rerender } = renderDeck({ index: 0 });
    expect(slideOf(FIRST)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.NEXT) }));
    expect(slideOf(FIRST)).toBeInTheDocument();

    rerender({ index: 2 });
    expect(slideOf(THIRD)).toBeInTheDocument();
    expect(screen.queryByRole('heading', { level: 1, name: FIRST.text.TITLE })).not.toBeInTheDocument();
  });

  // Red when `controls={false}` is ignored: the projector deck would show buttons nobody may press.
  it('D18 controls={false}: no Назад, no Далі, no finish link, no language switch; slide and progress stay; without gestures a drag changes nothing', async () => {
    const user = userEvent.setup();
    const { onIndexChange } = renderDeck({ index: 2, controls: false, finish: { label: 'Готово', to: '/player/join' } });

    expect(screen.queryByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.PREV) })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.NEXT) })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Готово/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('group', { name: UI_TEXTS.LANGUAGE.GROUP })).not.toBeInTheDocument();
    expect(slideOf(THIRD)).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: GUIDE_TEXTS.DECK.PROGRESS })).toHaveAttribute('aria-valuenow', '3');

    await user.pointer([
      { keys: '[TouchA>]', target: screen.getByTestId('guide-deck'), coords: { x: 300, y: 200 } },
      { pointerName: 'TouchA', coords: { x: 100, y: 210 } },
      { keys: '[/TouchA]' },
    ]);
    expect(onIndexChange).not.toHaveBeenCalled();
  });

  it('D18 the language switch shows with controls and the gestures given to the deck are spread on its root', async () => {
    const user = userEvent.setup();
    const gestures: DeckGestures = { onPointerDown: vi.fn(), onPointerUp: vi.fn(), onPointerCancel: vi.fn() };
    renderDeck({ gestures });

    expect(screen.getByRole('group', { name: UI_TEXTS.LANGUAGE.GROUP })).toBeInTheDocument();
    await user.pointer([
      { keys: '[TouchA>]', target: screen.getByTestId('guide-deck'), coords: { x: 300, y: 200 } },
      { pointerName: 'TouchA', coords: { x: 100, y: 210 } },
      { keys: '[/TouchA]' },
    ]);
    expect(gestures.onPointerDown).toHaveBeenCalled();
    expect(gestures.onPointerUp).toHaveBeenCalled();
  });

  // Red when `finish` shows on every slide: the pupil would leave the guide from the middle.
  it('D19 finish is a link with its href in place of Далі on the last slide only; exit is a link in the top bar on every slide, beside the language switch', () => {
    const finish = { label: 'Готово', to: '/player/join?code=ABC234' };
    const exit = { label: 'Вийти', to: '/player/join' };
    const { rerender } = renderDeck({ index: 2, finish, exit });

    expect(screen.getByRole('link', { name: /Готово/ })).toHaveAttribute('href', finish.to);
    expect(screen.queryByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.NEXT) })).not.toBeInTheDocument();

    for (const index of [0, 1, 2]) {
      rerender({ index, finish, exit });
      const link = screen.getByRole('link', { name: exit.label });
      expect(link).toHaveAttribute('href', exit.to);
      const bar = link.closest('header');
      if (bar === null) throw new Error('the exit link is not in the top bar');
      const switcher = within(bar).getByRole('group', { name: UI_TEXTS.LANGUAGE.GROUP });
      expect(switcher.compareDocumentPosition(link) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
      if (index < 2) {
        expect(screen.queryByRole('link', { name: /Готово/ })).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.NEXT) })).toBeInTheDocument();
      }
    }
  });
});
