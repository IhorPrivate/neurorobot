import type { RobotState, RobotStateInput } from '@/types/scene';

/**
 * Decides the robot state of the screen.
 *
 * @param input - pause, training, thinking flags and the last step
 * @returns paused, training, thinking first; then by the step: no step IDLE, GOAL or BONUS SUCCESS,
 *   mistakes MISTAKE, otherwise MOVING
 */
export function robotStateFor(input: RobotStateInput): RobotState {
  if (input.paused) return 'PAUSED';
  if (input.training) return 'TRAINING';
  if (input.thinking) return 'THINKING';
  const { step } = input;
  if (step === null) return 'IDLE';
  if (step.events.includes('GOAL') || step.events.includes('BONUS')) return 'SUCCESS';
  if (step.mistakesDelta > 0) return 'MISTAKE';
  return 'MOVING';
}
