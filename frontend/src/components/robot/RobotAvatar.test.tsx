import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { ROBOT_STATES } from '@/constants/uiTexts';
import { AN_AVATAR } from '@/test/uiKitBuilders';
import type { AvatarDto } from '@/types';
import type { RobotState } from '@/types/scene';

import { RobotAvatar } from './RobotAvatar';

const RUSSIAN: Record<RobotState, string> = {
  IDLE: 'Ждёт',
  THINKING: 'Думает',
  MOVING: 'Едет',
  SUCCESS: 'Получилось!',
  MISTAKE: 'Нейросеть попробовала другой маршрут',
  TRAINING: 'Учится',
  PAUSED: 'Пауза',
};

describe('RobotAvatar', () => {
  // Red when the state is told by colour only: the label text must be in the drawing.
  it.each(Object.keys(RUSSIAN) as RobotState[])('T57 RobotAvatar shows the Russian state label and data-state for %s; the body colour comes from AvatarDto', (state) => {
    const { container } = render(<RobotAvatar avatar={AN_AVATAR} state={state} />);

    expect(screen.getByText(RUSSIAN[state], { selector: 'text' })).toBeInTheDocument();
    expect(ROBOT_STATES[state]).toBe(RUSSIAN[state]);
    expect(screen.getByRole('img', { name: RUSSIAN[state] })).toHaveAttribute('data-state', state);
    expect(container.querySelector('svg')).toHaveAttribute('data-body', 'TEAL');
  });

  // Red when an eye style or a detail of the avatar is not drawn, or the title is not put before the state.
  it('T57b every eye style and every detail of AvatarDto draws its parts; a title goes before the state in the name', () => {
    const parts = (avatar: AvatarDto): { eyes: number; strokes: number } => {
      const { container, unmount } = render(<RobotAvatar avatar={avatar} />);
      const counted = {
        eyes: container.querySelectorAll('[class*="eye"]').length,
        strokes: container.querySelectorAll('[class*="stroke"]').length,
      };
      unmount();
      return counted;
    };
    const base: AvatarDto = { bodyColor: 'CORAL', eyeStyle: 'ROUND', detail: 'NONE' };

    expect(['ROUND', 'OVAL', 'VISOR', 'PIXEL'].map((eyeStyle) => parts({ ...base, eyeStyle: eyeStyle as AvatarDto['eyeStyle'] }).eyes)).toEqual([2, 2, 1, 2]);
    expect(parts(base).strokes).toBe(0);
    expect(parts({ ...base, detail: 'ANTENNA' })).toEqual({ eyes: 3, strokes: 1 });
    expect(parts({ ...base, detail: 'STRIPES' })).toEqual({ eyes: 2, strokes: 2 });
    expect(parts({ ...base, detail: 'BOLTS' })).toEqual({ eyes: 4, strokes: 0 });
    render(<RobotAvatar avatar={AN_AVATAR} state="MOVING" title="Бип" heading="S" />);
    expect(screen.getByRole('img', { name: `Бип: ${ROBOT_STATES.MOVING}` })).toBeInTheDocument();
  });
});
