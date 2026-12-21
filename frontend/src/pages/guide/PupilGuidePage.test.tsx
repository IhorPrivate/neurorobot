import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { describe, expect, it } from 'vitest';

import { GUIDE_TRAINING_DEMO } from '@/constants/guide';
import { GUIDE_PUPIL_TEXTS as T } from '@/constants/guidePupilTexts';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { ROUTES } from '@/constants/routes';
import { GuideRoutes } from '@/routes/GuideRoutes';

const IDS = ['goal', 'sensors', 'architect', 'trainer', 'score', 'start'] as const;
const TITLES = IDS.map((id) => T.SLIDES[id].TITLE);
const COUNT = IDS.length;
const POSITION = (k: number): string => `${String(k)} / ${String(COUNT)}`;

/** Stand-in for a page the guide leads back to: shows where it is and the state it was given. */
function Probe(): ReactElement {
  const location = useLocation();
  return <p data-testid="probe">{`${location.pathname}${location.search} ${JSON.stringify(location.state)}`}</p>;
}

/** `/guide` through its real route tree, with stand-ins for the join page and the lobby. */
function renderGuide(entry: { hash?: string; state?: unknown } = {}) {
  return render(
    <MemoryRouter initialEntries={[{ pathname: ROUTES.GUIDE, hash: entry.hash ?? '', state: entry.state }]}>
      <Routes>
        <Route path={`${ROUTES.GUIDE}/*`} element={<GuideRoutes />} />
        <Route path={ROUTES.PLAYER_JOIN} element={<Probe />} />
        <Route path={ROUTES.PLAYER_PLAY} element={<Probe />} />
      </Routes>
    </MemoryRouter>,
  );
}

const title = (): HTMLElement => screen.getByRole('heading', { level: 1 });
const exitLink = (): HTMLElement => screen.getByRole('link', { name: T.EXIT });
const finishLink = (): HTMLElement => screen.getByRole('link', { name: T.FINISH });
const nextButton = (): HTMLElement => screen.getByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.NEXT) });

describe('PupilGuidePage', () => {
  // Red when two slides swap places in the list or `finish` is dropped: the walk would show the wrong order or no way into the game on the last slide.
  it('P04 opens on slide 1 of 6; «Далі» shows the six titles in order; the last slide has the FINISH link instead of «Далі»; EXIT and the language switch are on every slide; both links lead to the join page', async () => {
    const user = userEvent.setup();
    renderGuide();

    expect(screen.getByRole('region', { name: T.DECK_LABEL })).toBeInTheDocument();
    expect(title()).toHaveTextContent(TITLES[0] ?? '');
    expect(screen.getByTestId('guide-position')).toHaveTextContent(POSITION(1));
    // the visible `1 / 6` is aria-hidden: the position is read from the progress bar and from the live region
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuetext', GUIDE_TEXTS.DECK.POSITION(1, COUNT));
    expect(screen.getByTestId('guide-announce')).toHaveTextContent(GUIDE_TEXTS.DECK.POSITION(1, COUNT));
    for (const [index, expected] of TITLES.entries()) {
      if (index > 0) await user.click(nextButton());
      expect(title()).toHaveTextContent(expected);
      expect(screen.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', IDS[index]);
      expect(screen.getByTestId('guide-position')).toHaveTextContent(POSITION(index + 1));
      expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuetext', GUIDE_TEXTS.DECK.POSITION(index + 1, COUNT));
      expect(exitLink()).toHaveAttribute('href', ROUTES.PLAYER_JOIN);
      expect(screen.getByTestId('language-switch')).toBeInTheDocument();
    }
    expect(screen.getByTestId('guide-position')).toHaveTextContent(POSITION(COUNT));
    expect(finishLink()).toHaveAttribute('href', ROUTES.PLAYER_JOIN);
    expect(screen.queryByRole('button', { name: new RegExp(GUIDE_TEXTS.DECK.NEXT) })).not.toBeInTheDocument();
    expect(screen.queryAllByRole('link', { name: T.FINISH })).toHaveLength(1);
  });

  // Red when the hash is ignored, the key handler is not mounted, or the exit does not use the page the guide was opened from.
  it('P05 /guide#4 opens «Тренер» with the training widget; ArrowLeft shows slide 3; with state.from = /player/play EXIT and FINISH lead to /player/play', async () => {
    const user = userEvent.setup();
    renderGuide({ hash: '#4', state: { from: ROUTES.PLAYER_PLAY } });

    expect(title()).toHaveTextContent(T.SLIDES.trainer.TITLE);
    expect(screen.getByTestId('guide-training')).toBeInTheDocument();
    expect(exitLink()).toHaveAttribute('href', ROUTES.PLAYER_PLAY);

    await user.keyboard('{ArrowLeft}');
    expect(title()).toHaveTextContent(T.SLIDES.architect.TITLE);
    expect(screen.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', 'architect');
    // the page the guide came from is kept while the slide changes
    expect(exitLink()).toHaveAttribute('href', ROUTES.PLAYER_PLAY);

    await user.keyboard('{End}');
    expect(finishLink()).toHaveAttribute('href', ROUTES.PLAYER_PLAY);
    await user.click(finishLink());
    expect(screen.getByTestId('probe')).toHaveTextContent(ROUTES.PLAYER_PLAY);
  });

  // Red when a widget slide gets another visual: the pupil would find no toggle, no pack button or no stepper on its slide.
  it('P06 the sensor toggle changes the decision, the training button changes the episodes, «+ Зіткнення» lowers the score', async () => {
    const user = userEvent.setup();
    renderGuide({ hash: '#2' });

    const sensors = screen.getByTestId('guide-sensors');
    const result = within(sensors).getByTestId('guide-sensors-result');
    expect(result).toHaveTextContent(GUIDE_TEXTS.SENSORS.CHOSEN(GUIDE_TEXTS.SENSORS.ACTION.forward));
    await user.click(within(sensors).getByRole('button', { name: GUIDE_TEXTS.SENSORS.SENSOR.wall_ahead }));
    expect(result).toHaveTextContent(GUIDE_TEXTS.SENSORS.CHOSEN(GUIDE_TEXTS.SENSORS.ACTION.left));

    await user.click(nextButton());
    await user.click(nextButton());
    expect(title()).toHaveTextContent(T.SLIDES.trainer.TITLE);
    const training = screen.getByTestId('guide-training');
    expect(within(training).getByTestId('guide-training-episodes')).toHaveTextContent(GUIDE_TEXTS.TRAINING.EPISODES(0));
    await user.click(within(training).getByRole('button', { name: GUIDE_TEXTS.TRAINING.TRAIN }));
    expect(within(training).getByTestId('guide-training-episodes')).toHaveTextContent(GUIDE_TEXTS.TRAINING.EPISODES(GUIDE_TRAINING_DEMO.episodesPerPack));

    await user.click(nextButton());
    expect(title()).toHaveTextContent(T.SLIDES.score.TITLE);
    const score = screen.getByTestId('guide-score');
    const total = (): number => Number(within(score).getByTestId('guide-score-total').textContent.replace(',', '.'));
    const before = total();
    await user.click(within(score).getByRole('button', { name: GUIDE_TEXTS.SCORE.STEPPER.collisions.more }));
    expect(total()).toBeLessThan(before);
  });

  // Red when the lecturer's view, the notes or the timer of the teacher's guide reach the pupil's page.
  it('P08 no notes, no lecturer view and no timer on any slide', async () => {
    const user = userEvent.setup();
    renderGuide();

    for (let index = 0; index < COUNT; index += 1) {
      if (index > 0) await user.click(nextButton());
      expect(screen.queryByTestId('guide-notes')).not.toBeInTheDocument();
      expect(screen.queryByTestId('guide-lecturer')).not.toBeInTheDocument();
      expect(screen.queryByRole('timer')).not.toBeInTheDocument();
    }
  });

  // Red when `location.state.from` goes straight to the links: an outside address in the state would take the pupil off the app.
  it('P12 a `from` that is not an in-app path is ignored: EXIT and FINISH lead to /player/join', () => {
    for (const from of ['https://x.example/a', '//x.example']) {
      const first = renderGuide({ hash: '#1', state: { from } });
      expect(exitLink(), from).toHaveAttribute('href', ROUTES.PLAYER_JOIN);
      first.unmount();
      const last = renderGuide({ hash: `#${String(COUNT)}`, state: { from } });
      expect(exitLink(), from).toHaveAttribute('href', ROUTES.PLAYER_JOIN);
      expect(finishLink(), from).toHaveAttribute('href', ROUTES.PLAYER_JOIN);
      last.unmount();
    }
  });
});
