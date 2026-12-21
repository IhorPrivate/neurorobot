import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { GUIDE_TEXTS as EN } from '@/constants/texts/en/guideTexts';
import type { GuideSlides } from '@/types/guide';

import { GuideDeck } from './GuideDeck';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

const SLIDES: GuideSlides = [
  { id: 'a', accent: 'sun', visual: { kind: 'art', art: 'robot' }, seconds: 20, text: { TITLE: 'First', LEAD: 'First lead' } },
  { id: 'b', accent: 'sky', visual: { kind: 'sensors', showWeights: false }, seconds: 30, text: { TITLE: 'Second', LEAD: 'Second lead' } },
  { id: 'c', accent: 'mint', visual: { kind: 'art', art: 'map' }, seconds: 20, text: { TITLE: 'Third', LEAD: 'Third lead' } },
];

describe('GuideDeck in English', () => {
  // Red when the selector keeps the Ukrainian dictionary (`const D = uk`): the deck would show Назад and Слайд 2 з 3.
  it('D23 shows Back, Next, the position, the sensor and action names and −0.5 with a point', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter>
        <GuideDeck slides={SLIDES} index={1} onIndexChange={vi.fn()} label="Deck" />
      </MemoryRouter>,
    );

    expect(screen.getByRole('button', { name: new RegExp(EN.DECK.PREV) })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: new RegExp(EN.DECK.NEXT) })).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: EN.DECK.PROGRESS })).toHaveAttribute('aria-valuetext', EN.DECK.POSITION(2, 3));
    expect(screen.getByRole('progressbar', { name: EN.DECK.PROGRESS })).toBeInTheDocument();
    expect(screen.getByRole('group', { name: EN.SENSORS.TITLE })).toBeInTheDocument();
    for (const label of Object.values(EN.SENSORS.SENSOR)) expect(screen.getByRole('button', { name: label })).toBeInTheDocument();
    for (const label of Object.values(EN.SENSORS.ACTION)) expect(screen.getByText(label)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: EN.SENSORS.SENSOR.wall_ahead }));

    expect(screen.getByTestId('guide-sensors-result')).toHaveTextContent(EN.SENSORS.CHOSEN(EN.SENSORS.ACTION.left));
    expect(screen.getByText('−1.0')).toBeInTheDocument();
  });
});
