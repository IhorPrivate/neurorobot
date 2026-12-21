import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { GUIDE_JOIN_CODE_DEMO } from '@/constants/guide';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import type { GuideArtId, GuideSlide, GuideVisual } from '@/types/guide';

import { GuideSlideView } from './GuideSlideView';

const ARTS: readonly GuideArtId[] = ['robot', 'join', 'loop', 'layers', 'architectures', 'map', 'strategies', 'podium', 'attempts'];

function slideWith(visual: GuideVisual, text: Partial<GuideSlide['text']> = {}): GuideSlide {
  return { id: 'x', accent: 'violet', visual, seconds: 30, text: { TITLE: 'Заголовок', LEAD: 'Вступ', ...text } };
}

describe('GuideSlideView', () => {
  // Red when the `score` visual is mapped to the training widget: the score slide would show the training chart.
  it.each([
    ['sensors', { kind: 'sensors', showWeights: false }, 'guide-sensors'],
    ['training', { kind: 'training' }, 'guide-training'],
    ['score', { kind: 'score' }, 'guide-score'],
  ] as const)('D20 the %s visual renders its widget', (kind, visual, testId) => {
    render(<GuideSlideView slide={slideWith(visual)} />);

    expect(screen.getByTestId('guide-visual')).toHaveAttribute('data-kind', kind);
    expect(screen.getByTestId(testId)).toBeInTheDocument();
    for (const other of ['guide-sensors', 'guide-training', 'guide-score'].filter((id) => id !== testId)) {
      expect(screen.queryByTestId(other)).not.toBeInTheDocument();
    }
  });

  it.each(ARTS)('D20 the art %s is an image named by GUIDE_TEXTS.ART', (art) => {
    render(<GuideSlideView slide={slideWith({ kind: 'art', art })} />);

    expect(screen.getByTestId('guide-visual')).toHaveAttribute('data-kind', 'art');
    expect(screen.getByRole('img', { name: GUIDE_TEXTS.ART[art] })).toBeInTheDocument();
  });

  // Red when the code box shows another text (a literal «4827»): the picture would not match the codes of the game.
  it('D41 the join drawing shows the sample lesson code of the constants', () => {
    render(<GuideSlideView slide={slideWith({ kind: 'art', art: 'join' })} />);

    expect(screen.getByRole('img', { name: GUIDE_TEXTS.ART.join })).toHaveTextContent(GUIDE_JOIN_CODE_DEMO);
  });

  // Red when a drawing keeps three sensor neurons: every level of the game starts with four.
  it.each([
    ['layers', 4],
    ['architectures', 12],
  ] as const)('D42 the %s drawing has the four sensor inputs of the game (%i sensor neurons in all)', (art, count) => {
    render(<GuideSlideView slide={slideWith({ kind: 'art', art })} />);

    expect(screen.getByRole('img', { name: GUIDE_TEXTS.ART[art] }).querySelectorAll('circle[data-tone="sky"]')).toHaveLength(count);
  });

  // Red when a table name is one `text` line: «Загальний рейтинг» runs out of the 240-unit viewBox on a phone (L18 [uk]).
  it('D38 the podium writes each table name one word a line, centred on its sheet', () => {
    render(<GuideSlideView slide={slideWith({ kind: 'art', art: 'podium' })} />);

    const names = [...screen.getByRole('img').querySelectorAll('text')].filter((text) => text.querySelector('tspan') !== null);
    expect(names.map((text) => [...text.querySelectorAll('tspan')].map((line) => [line.textContent, line.getAttribute('y')]))).toEqual([
      [
        ['Загальний', '28'],
        ['рейтинг', '40'],
      ],
      [['Якість', '90']],
      [['Швидкість', '146']],
    ]);
  });

  it('D20 a slide without points or hint renders neither; alone, outside a deck, it shows title, visual and data-accent', () => {
    render(<GuideSlideView slide={slideWith({ kind: 'art', art: 'robot' })} variant="class" />);

    expect(screen.getByRole('heading', { level: 1, name: 'Заголовок' })).toBeInTheDocument();
    expect(screen.queryByRole('list')).not.toBeInTheDocument();
    expect(screen.getAllByText(/./, { selector: 'p' })).toHaveLength(1);
    expect(screen.getByTestId('guide-visual')).toBeInTheDocument();
    expect(screen.getByTestId('guide-slide')).toHaveAttribute('data-accent', 'violet');
    expect(screen.getByTestId('guide-slide')).toHaveAttribute('data-variant', 'class');
  });

  it('D20 a slide with points and a hint renders both', () => {
    render(<GuideSlideView slide={slideWith({ kind: 'art', art: 'robot' }, { POINTS: ['Раз', 'Два'], HINT: 'Порада' })} />);

    expect(screen.getAllByRole('listitem').map((item) => item.textContent)).toEqual(['Раз', 'Два']);
    expect(screen.getByText('Порада')).toBeInTheDocument();
  });
});
