import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { DECK_IMPORT_RETRY_MS } from '@/constants/screenTexts';
import { UI_TEXTS } from '@/constants/uiTexts';

import { ScreenDeck } from './ScreenDeck';

const ONLINE = { status: 'online', syncing: false } as const;
const COUNT = LESSON_GUIDE_SLIDES.length;
const FALLBACK = <p data-testid="ordinary-view">ordinary</p>;

/** What the mocked `LessonDeck` module does on its next import: a failure while `failures` is above zero. */
const deckModule = vi.hoisted(() => ({ failures: 0 }));

afterEach(() => {
  vi.useRealTimers();
  deckModule.failures = 0;
  vi.doUnmock('@/components/guide/LessonDeck');
});

describe('ScreenDeck', () => {
  // Red when `LessonDeck` is rendered with `controls` on (buttons, language switch), the lazy load is dropped or the banner shows while online.
  it('F24 loads the deck lazily, shows 3 / N and N / N, has no buttons, no language switch, ignores ArrowRight, shows the banner only while offline', async () => {
    const user = userEvent.setup();
    const view = render(<ScreenDeck index={2} connection={ONLINE} fallback={FALLBACK} />);

    expect(screen.getByTestId('screen-deck')).toHaveAttribute('data-slide-index', '2');
    expect(screen.getByRole('status')).toHaveTextContent(UI_TEXTS.COMMON.LOADING);
    expect(screen.queryByTestId('guide-deck')).not.toBeInTheDocument();

    expect(await screen.findByTestId('guide-deck')).toBeInTheDocument();
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`3 / ${String(COUNT)}`);
    expect(screen.getByTestId('guide-slide')).toBeInTheDocument();
    expect(screen.queryAllByRole('button')).toHaveLength(0);
    expect(screen.queryByTestId('language-switch')).not.toBeInTheDocument();
    expect(screen.queryByText(NETWORK_TEXTS.RECONNECTING)).not.toBeInTheDocument();

    await user.keyboard('{ArrowRight}');
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`3 / ${String(COUNT)}`);

    view.rerender(<ScreenDeck index={99} connection={ONLINE} fallback={FALLBACK} />);
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`${String(COUNT)} / ${String(COUNT)}`);
    expect(screen.getByTestId('screen-deck')).toHaveAttribute('data-slide-index', '99');

    view.rerender(<ScreenDeck index={99} connection={{ status: 'reconnecting', syncing: false }} fallback={FALLBACK} />);
    expect(screen.getByText(NETWORK_TEXTS.RECONNECTING)).toBeInTheDocument();
  });

  // Red when no boundary surrounds the Suspense (the page unmounts) or a new index does not import again.
  it('F38 a deck that cannot be imported leaves the fallback; a new index imports again and shows the deck', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    // a fresh module graph: the lazy deck of the file's other rows is already loaded
    vi.resetModules();
    vi.doMock('@/components/guide/LessonDeck', async (original: () => Promise<unknown>) => {
      if (deckModule.failures > 0) {
        deckModule.failures -= 1;
        throw new Error('Failed to fetch dynamically imported module');
      }
      return original();
    });
    const { ScreenDeck: Fresh } = await import('./ScreenDeck');
    deckModule.failures = 3;
    const view = render(<Fresh index={1} connection={ONLINE} fallback={FALLBACK} />);
    expect(screen.getByRole('status')).toHaveTextContent(UI_TEXTS.COMMON.LOADING);

    await act(async () => { await vi.advanceTimersByTimeAsync(DECK_IMPORT_RETRY_MS.reduce((sum, ms) => sum + ms, 0)); });
    expect(await screen.findByTestId('ordinary-view')).toBeInTheDocument();
    expect(screen.queryByTestId('screen-deck')).not.toBeInTheDocument();
    expect(deckModule.failures).toBe(0);

    view.rerender(<Fresh index={2} connection={ONLINE} fallback={FALLBACK} />);
    expect(await screen.findByTestId('guide-deck')).toBeInTheDocument();
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`3 / ${String(COUNT)}`);
    expect(screen.queryByTestId('ordinary-view')).not.toBeInTheDocument();
  });
});
