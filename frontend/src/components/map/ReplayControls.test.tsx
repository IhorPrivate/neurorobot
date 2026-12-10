import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';
import { useReplayPlayer } from '@/hooks/useReplayPlayer';
import { AN_AVATAR, aScene, aState, aStep, moveSlider } from '@/test/uiKitBuilders';
import { stateAt } from '@/utils/replay';

import { GameMap } from './GameMap';
import { ReplayControls } from './ReplayControls';

const initial = aState({ x: 0, y: 4 }, 0);
const steps = [
  aStep({ stepNo: 1, state: aState({ x: 0, y: 3 }, 1) }),
  aStep({ stepNo: 2, state: aState({ x: 1, y: 3 }, 2) }),
  aStep({ stepNo: 3, state: aState({ x: 2, y: 3 }, 3) }),
];

/** Replay of the steps: the player hook feeds the controls and the map. */
function Replay() {
  const player = useReplayPlayer(steps, 400);
  return (
    <>
      <GameMap scene={aScene()} state={stateAt(initial, steps, player.index)} avatar={AN_AVATAR} title="Повтор" />
      <ReplayControls index={player.index} total={steps.length} playing={player.playing} onPlay={player.play} onPause={player.pause} onSeek={player.seek} />
    </>
  );
}

const robotTransform = (container: HTMLElement): string => container.querySelector('svg[data-state]')?.parentElement?.style.transform ?? '';

describe('ReplayControls', () => {
  // Red when onSeek ignores its argument: the position text and the robot would not move to step 2.
  it('T55 useReplayPlayer + ReplayControls + GameMap: seeking to step 2 moves the robot to the cell of step 2 and shows «Шаг 2 из N»', async () => {
    const user = userEvent.setup();
    const { container } = render(<Replay />);
    expect(robotTransform(container)).toBe('translate(0px, 192px)');
    expect(screen.getByText(UI_TEXTS.REPLAY.INITIAL, { selector: 'p' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.NEXT }));
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.NEXT }));

    expect(screen.getByText(UI_TEXTS.REPLAY.STEP(2, 3), { selector: 'p' })).toBeInTheDocument();
    expect(robotTransform(container)).toBe('translate(48px, 144px)');
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PREV }));
    expect(robotTransform(container)).toBe('translate(0px, 144px)');
  });

  // Red when the previous button is never disabled, or the next one at the end.
  it('T56 ReplayControls: prev disabled at 0, next disabled at total, play and pause buttons carry their labels', async () => {
    const user = userEvent.setup();
    const onPlay = vi.fn();
    const onPause = vi.fn();
    const onSeek = vi.fn();
    const props = { total: 3, onPlay, onPause, onSeek };
    const { rerender } = render(<ReplayControls index={0} playing={false} {...props} />);
    expect(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PREV })).toBeDisabled();
    expect(screen.getByRole('button', { name: UI_TEXTS.REPLAY.NEXT })).toBeEnabled();
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PLAY }));
    expect(onPlay).toHaveBeenCalledTimes(1);

    rerender(<ReplayControls index={3} playing {...props} />);
    expect(screen.getByRole('button', { name: UI_TEXTS.REPLAY.NEXT })).toBeDisabled();
    expect(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PREV })).toBeEnabled();
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PAUSE }));
    expect(onPause).toHaveBeenCalledTimes(1);
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PREV }));
    expect(onSeek).toHaveBeenCalledWith(2);
  });

  // Red when the slider position is passed on unclamped or as text.
  it('T56c moving the slider calls onSeek with the number, clamped to the steps', () => {
    const onSeek = vi.fn();
    render(<ReplayControls index={1} total={3} playing={false} onPlay={vi.fn()} onPause={vi.fn()} onSeek={onSeek} />);
    const slider = screen.getByRole('slider');

    moveSlider(slider, 2);
    expect(onSeek).toHaveBeenLastCalledWith(2);
  });

  // Red when a disabled bar or a replay without steps can still be driven.
  it('T56b a disabled bar and a replay without steps are inactive; the slider seeks to its value', () => {
    const { rerender } = render(<ReplayControls index={0} total={0} playing={false} onPlay={vi.fn()} onPause={vi.fn()} onSeek={vi.fn()} />);
    expect(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PLAY })).toBeDisabled();
    expect(screen.getByRole('slider')).toBeDisabled();

    rerender(<ReplayControls index={1} total={3} playing={false} disabled onPlay={vi.fn()} onPause={vi.fn()} onSeek={vi.fn()} />);
    expect(screen.getByRole('button', { name: UI_TEXTS.REPLAY.NEXT })).toBeDisabled();
    expect(screen.getByRole('slider', { name: UI_TEXTS.REPLAY.STEP(1, 3) })).toBeDisabled();
  });

  // Red when the group is named by the text of the play button.
  it('T56d the replay group is named «Управление повтором», not by the play button text', () => {
    render(<ReplayControls index={0} total={3} playing={false} onPlay={vi.fn()} onPause={vi.fn()} onSeek={vi.fn()} />);

    expect(UI_TEXTS.REPLAY.CONTROLS).toBe('Управление повтором');
    expect(screen.getByRole('group', { name: UI_TEXTS.REPLAY.CONTROLS })).toBeInTheDocument();
    expect(screen.queryByRole('group', { name: UI_TEXTS.REPLAY.PLAY })).not.toBeInTheDocument();
  });
});
