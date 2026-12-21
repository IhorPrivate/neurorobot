import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { UI_TEXTS } from '@/constants/uiTexts';

import { ScreenDeck } from './ScreenDeck';

const ONLINE = { status: 'online', syncing: false } as const;

describe('ScreenDeck', () => {
  // Red when `LessonDeck` is rendered with `controls` on (buttons, language switch), the lazy load is dropped or the banner shows while online.
  it('F24 loads the deck lazily, shows 3 / 13 and 13 / 13, has no buttons, no language switch, ignores ArrowRight, shows the banner only while offline', async () => {
    const user = userEvent.setup();
    const view = render(<ScreenDeck index={2} connection={ONLINE} />);

    expect(screen.getByTestId('screen-deck')).toHaveAttribute('data-slide-index', '2');
    expect(screen.getByRole('status')).toHaveTextContent(UI_TEXTS.COMMON.LOADING);
    expect(screen.queryByTestId('guide-deck')).not.toBeInTheDocument();

    expect(await screen.findByTestId('guide-deck')).toBeInTheDocument();
    expect(screen.getByTestId('guide-position')).toHaveTextContent('3 / 13');
    expect(screen.getByTestId('guide-slide')).toBeInTheDocument();
    expect(screen.queryAllByRole('button')).toHaveLength(0);
    expect(screen.queryByTestId('language-switch')).not.toBeInTheDocument();
    expect(screen.queryByText(NETWORK_TEXTS.RECONNECTING)).not.toBeInTheDocument();

    await user.keyboard('{ArrowRight}');
    expect(screen.getByTestId('guide-position')).toHaveTextContent('3 / 13');

    view.rerender(<ScreenDeck index={99} connection={ONLINE} />);
    expect(screen.getByTestId('guide-position')).toHaveTextContent('13 / 13');
    expect(screen.getByTestId('screen-deck')).toHaveAttribute('data-slide-index', '99');

    view.rerender(<ScreenDeck index={99} connection={{ status: 'reconnecting', syncing: false }} />);
    expect(screen.getByText(NETWORK_TEXTS.RECONNECTING)).toBeInTheDocument();
  });
});
