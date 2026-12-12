import { describe, expect, it } from 'vitest';

import { aStep } from '@/test/uiKitBuilders';
import type { RobotStateInput } from '@/types/scene';

import { robotStateFor } from './robotState';

const input = (patch: Partial<RobotStateInput> = {}): RobotStateInput => ({
  paused: false,
  training: false,
  thinking: false,
  step: null,
  ...patch,
});

describe('robotState', () => {
  // Red when mistakes are checked before success: a step with GOAL and a mistake must still be SUCCESS.
  it('T19 robotStateFor: paused > training > thinking > null step IDLE > GOAL/BONUS SUCCESS > mistakesDelta MISTAKE > MOVING', () => {
    const everything = input({ paused: true, training: true, thinking: true, step: aStep({ events: ['GOAL'] }) });
    expect(robotStateFor(everything)).toBe('PAUSED');
    expect(robotStateFor({ ...everything, paused: false })).toBe('TRAINING');
    expect(robotStateFor({ ...everything, paused: false, training: false })).toBe('THINKING');
    expect(robotStateFor(input())).toBe('IDLE');
    expect(robotStateFor(input({ step: aStep({ events: ['GOAL'], mistakesDelta: 1 }) }))).toBe('SUCCESS');
    expect(robotStateFor(input({ step: aStep({ events: ['BONUS'] }) }))).toBe('SUCCESS');
    expect(robotStateFor(input({ step: aStep({ mistakesDelta: 1 }) }))).toBe('MISTAKE');
    expect(robotStateFor(input({ step: aStep() }))).toBe('MOVING');
  });
});
