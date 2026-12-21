import type { NeuroRobotEventType } from '@/types';

/** Event names of events.md section 4, for switches and subscriptions without string literals. */
export const EVENT = {
  SESSION_UPDATED: 'session.updated',
  SESSION_PAUSED: 'session.paused',
  SESSION_RESUMED: 'session.resumed',
  SESSION_FINISHED: 'session.finished',
  PARTICIPANT_STATUS: 'participant.status',
  MODEL_UPDATED: 'model.updated',
  TRAINING_PROGRESS: 'training.progress',
  TRAINING_FINISHED: 'training.finished',
  ATTEMPT_STEP: 'attempt.step',
  ATTEMPT_FINISHED: 'attempt.finished',
  LEADERBOARD_UPDATED: 'leaderboard.updated',
  PRESENTATION_UPDATED: 'presentation.updated',
} as const satisfies Record<string, NeuroRobotEventType>;

/** Every event name once; a missing or extra name fails the type check of `events.test.ts`. */
export const EVENT_TYPES: readonly NeuroRobotEventType[] = Object.values(EVENT);
