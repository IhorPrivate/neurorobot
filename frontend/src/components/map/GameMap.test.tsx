import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { ROBOT_STATES, UI_TEXTS } from '@/constants/uiTexts';
import { AN_AVATAR, aScene, aState } from '@/test/uiKitBuilders';

import { GameMap } from './GameMap';

const robotAt = (container: HTMLElement): { transform: string; heading: string | null } => {
  const avatar = container.querySelector('svg[data-state]');
  const holder = avatar?.parentElement;
  const rotated = avatar?.querySelector('g[transform^="rotate("]');
  return { transform: holder?.style.transform ?? '', heading: rotated?.getAttribute('transform') ?? null };
};

describe('GameMap', () => {
  // Red when collectedBonusIds is ignored: the taken bonus would still read «Бонус».
  it('T53 GameMap labels walls, hazard, bonuses, goal, start; the robot is at the state cell with its heading; a collected bonus is «Бонус собран»', () => {
    const state = aState({ x: 3, y: 1, heading: 'E', collectedBonusIds: ['b2'], visited: [20, 15, 10, 6, 7, 8] });
    const { container } = render(<GameMap scene={aScene()} state={state} avatar={AN_AVATAR} title="Карта уровня" />);

    expect(screen.getByRole('group', { name: 'Карта уровня' })).toBeInTheDocument();
    expect(screen.getAllByLabelText(UI_TEXTS.MAP.WALL)).toHaveLength(1);
    expect(screen.getAllByLabelText(UI_TEXTS.MAP.HAZARD)).toHaveLength(1);
    expect(screen.getAllByLabelText(UI_TEXTS.MAP.BONUS)).toHaveLength(1);
    expect(screen.getAllByLabelText(UI_TEXTS.MAP.BONUS_TAKEN)).toHaveLength(1);
    expect(screen.getByLabelText(UI_TEXTS.MAP.GOAL)).toBeInTheDocument();
    expect(screen.getByLabelText(UI_TEXTS.MAP.START)).toBeInTheDocument();
    const robot = robotAt(container);
    expect(robot.transform).toBe('translate(144px, 48px)');
    expect(robot.heading).toContain('rotate(90');
    expect(screen.getByRole('img', { name: ROBOT_STATES.IDLE })).toBeInTheDocument();
  });

  // Red when an invalid scene throws instead of showing the text, or the path is not drawn from `visited`.
  it('T54 GameMap with state=null puts the robot at the start; the path is drawn from visited; an invalid scene shows «Карта недоступна»', () => {
    const idle = render(<GameMap scene={aScene()} avatar={AN_AVATAR} title="Карта" highlightAhead />);
    expect(robotAt(idle.container).transform).toBe('translate(0px, 192px)');
    expect(idle.container.querySelector('[data-path="visited"]')).toBeNull();
    idle.unmount();

    const walked = render(<GameMap scene={aScene()} state={aState({ x: 1, y: 3, visited: [20, 15, 16] })} avatar={AN_AVATAR} title="Карта" />);
    expect(walked.container.querySelector('[data-path="visited"]')).toHaveAttribute('d', 'M24,216 L24,168 L72,168');
    walked.unmount();

    const hidden = render(<GameMap scene={aScene()} state={aState({ visited: [20, 15] })} showPath={false} avatar={AN_AVATAR} title="Карта" />);
    expect(hidden.container.querySelector('[data-path="visited"]')).toBeNull();
    hidden.unmount();

    render(<GameMap scene={{ width: 2 }} avatar={AN_AVATAR} title="Карта" />);
    expect(screen.getByRole('alert')).toHaveTextContent(UI_TEXTS.MAP.MAP_INVALID);
  });

  // Red when the cell ahead is outlined outside the grid or not outlined when asked.
  it('T54b highlightAhead outlines the cell the robot faces and nothing when that cell is outside the grid', () => {
    const rects = (state: ReturnType<typeof aState>, highlightAhead: boolean): number => {
      const { container, unmount } = render(<GameMap scene={aScene()} state={state} avatar={AN_AVATAR} title="Карта" highlightAhead={highlightAhead} />);
      const count = container.querySelectorAll('rect').length;
      unmount();
      return count;
    };
    const facingInside = aState({ x: 2, y: 3, heading: 'N' });
    const facingOutside = aState({ x: 0, y: 0, heading: 'N' });

    expect(rects(facingInside, true)).toBe(rects(facingInside, false) + 1);
    expect(rects(facingOutside, true)).toBe(rects(facingOutside, false));
  });

  // Red when the robot state text of the caption is missing.
  it('T54c the caption names the robot state as text', () => {
    render(<GameMap scene={aScene()} avatar={AN_AVATAR} robotState="MISTAKE" title="Карта" />);

    expect(screen.getByText(ROBOT_STATES.MISTAKE, { selector: 'figcaption' })).toHaveAttribute('data-state', 'MISTAKE');
  });
});
