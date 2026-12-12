/**
 * Types of the map and robot kit. `Heading`, `GridCell`, `GridScene` and `GridState` of
 * robotics-world-v1.md section 16 are already committed by the skeleton in `types/gridWorld.ts`
 * (and exported from `@/types`); they are used from there, not copied again.
 */
import type { AttemptStepDto } from '@/types';

/** What the robot is doing; drives the avatar label and animation. */
export type RobotState = 'IDLE' | 'THINKING' | 'MOVING' | 'SUCCESS' | 'MISTAKE' | 'TRAINING' | 'PAUSED';

/** Facts `robotStateFor` decides from. */
export interface RobotStateInput {
  paused: boolean;
  training: boolean;
  thinking: boolean;
  step: AttemptStepDto | null;
}
